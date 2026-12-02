package kr.meeor.nickname.fabric.server;

import kr.meeor.nickname.common.protocol.HelloPayloadCodec;
import kr.meeor.nickname.common.protocol.ModMessageCodec;
import kr.meeor.nickname.common.protocol.ModMessageType;
import kr.meeor.nickname.common.protocol.ModProtocol;
import kr.meeor.nickname.common.protocol.NicknameSyncCodec;
import kr.meeor.nickname.common.protocol.NicknameSyncPayload;
import kr.meeor.nickname.common.protocol.ProtocolException;
import kr.meeor.nickname.common.sync.NicknameRenderState;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class FabricNickNetwork {
    private static final byte[] EMPTY = new byte[0];
    private static final byte[] EMPTY_SYNC = NicknameSyncCodec.encodeSyncPayload(new NicknameSyncPayload(List.of()));
    private final FabricNickServer backend;
    private final Map<UUID, String> verified = new HashMap<>();
    private final Map<UUID, Probe> pending = new HashMap<>();

    FabricNickNetwork(FabricNickServer backend) {
        this.backend = backend;
    }

    void register() {
        FabricPacketTransport.registerReceiver(this::receive);
        ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> {
            if (backend.active()) {
                backend.touchOnline(listener.player);
                beginProbe(listener.player, server.getTickCount());
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> disconnect(listener.player));
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
        EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
            if (entity instanceof ServerPlayer owner && isVerified(viewer)) {
                send(viewer, ModMessageType.SYNC_PLAYER, 0, NicknameSyncCodec.encodeState(backend.renderState(owner)));
            }
        });
        EntityTrackingEvents.STOP_TRACKING.register((entity, viewer) -> {
            if (entity instanceof ServerPlayer owner && isVerified(viewer) && owner != viewer) {
                send(viewer, ModMessageType.REMOVE_PLAYER, 0, NicknameSyncCodec.encodeUuid(owner.getUUID()));
            }
        });
    }

    boolean isVerified(ServerPlayer player) {
        return backend.active() && verified.containsKey(player.getUUID());
    }

    void reset() {
        verified.clear();
        pending.clear();
    }

    void reload(MinecraftServer server) {
        var players = PlayerLookup.all(server);
        Map<ServerPlayer, List<NicknameRenderState>> snapshots = new HashMap<>();
        for (ServerPlayer player : players) {
            String version = verified.get(player.getUUID());
            if (version != null && versionMatches(version)) {
                snapshots.put(player, new ArrayList<>());
            } else {
                if (verified.remove(player.getUUID()) != null) {
                    send(player, ModMessageType.SYNC_FULL, 0, EMPTY_SYNC);
                    backend.npc().disconnected(player);
                }
                beginProbe(player, server.getTickCount());
            }
        }
        if (snapshots.isEmpty()) {
            return;
        }
        for (ServerPlayer owner : players) {
            NicknameRenderState state = backend.renderState(owner);
            addToSnapshot(snapshots, owner, state);
            for (ServerPlayer viewer : PlayerLookup.tracking(owner)) {
                if (viewer != owner) {
                    addToSnapshot(snapshots, viewer, state);
                }
            }
        }
        snapshots.forEach(this::sendSnapshot);
    }

    private static void addToSnapshot(Map<ServerPlayer, List<NicknameRenderState>> snapshots,
                                      ServerPlayer viewer, NicknameRenderState state) {
        List<NicknameRenderState> snapshot = snapshots.get(viewer);
        if (snapshot != null) {
            snapshot.add(state);
        }
    }

    void broadcast(ServerPlayer owner) {
        byte[] payload = NicknameSyncCodec.encodeState(backend.renderState(owner));
        if (isVerified(owner)) {
            send(owner, ModMessageType.SYNC_PLAYER, 0, payload);
        }
        for (ServerPlayer viewer : PlayerLookup.tracking(owner)) {
            if (viewer != owner && isVerified(viewer)) {
                send(viewer, ModMessageType.SYNC_PLAYER, 0, payload);
            }
        }
    }

    void send(ServerPlayer player, ModMessageType type, long requestId, byte[] payload) {
        if (FabricPacketTransport.canSend(player)) {
            FabricPacketTransport.send(player, ModMessageCodec.encode(type, requestId, payload));
        }
    }

    private void receive(ServerPlayer player, byte[] payload) {
        if (!backend.active()) {
            return;
        }
        try {
            ModMessageCodec.DecodedMessage message = ModMessageCodec.decode(payload);
            if (!message.header().isCurrentVersion()) {
                reject(player, "전용 클라이언트 모드의 프로토콜 버전이 서버와 맞지 않습니다.");
                return;
            }
            long requestId = message.header().requestId();
            switch (message.header().messageType()) {
                case HELLO -> acceptHello(player, requestId, HelloPayloadCodec.decode(message.payload()).modVersion());
                case NICKNAME_SUBMIT -> {
                    if (isVerified(player)) {
                        backend.npc().submit(player, requestId, new String(message.payload(), StandardCharsets.UTF_8));
                    }
                }
                case GUI_CLOSED -> {
                    if (isVerified(player)) {
                        backend.npc().closed(player, requestId);
                    }
                }
                default -> { }
            }
        } catch (ProtocolException exception) {
            if (pending.containsKey(player.getUUID())) {
                reject(player, "전용 클라이언트 모드의 확인 메시지가 올바르지 않습니다.");
            }
        }
    }

    private void acceptHello(ServerPlayer player, long requestId, String version) {
        if (!versionMatches(version) || !FabricPacketTransport.canSend(player)) {
            reject(player, "전용 클라이언트 모드 버전이 서버와 맞지 않습니다.");
            return;
        }
        String previous = verified.put(player.getUUID(), version);
        pending.remove(player.getUUID());
        send(player, ModMessageType.HELLO_ACK, requestId, EMPTY);
        if (previous == null) {
            sendFullSync(player, FabricPlayerLevel.get(player).getServer());
        }
    }

    private void sendFullSync(ServerPlayer viewer, MinecraftServer server) {
        List<NicknameRenderState> states = PlayerLookup.all(server).stream()
                .filter(owner -> owner == viewer || PlayerLookup.tracking(owner).contains(viewer))
                .map(backend::renderState)
                .toList();
        sendSnapshot(viewer, states);
    }

    private void sendSnapshot(ServerPlayer viewer, List<NicknameRenderState> states) {
        List<byte[]> messages = NicknameSyncCodec.encodeFullSyncPayloads(new NicknameSyncPayload(states));
        send(viewer, ModMessageType.SYNC_FULL, 0, messages.get(0));
        for (int index = 1; index < messages.size(); index++) {
            send(viewer, ModMessageType.SYNC_PLAYER, 0, messages.get(index));
        }
    }

    private void beginProbe(ServerPlayer player, int tick) {
        int interval = backend.settings().probeIntervalTicks();
        pending.put(player.getUUID(), new Probe(tick, tick + interval));
        send(player, ModMessageType.HELLO_REQUEST, 0, EMPTY);
    }

    private void tick(MinecraftServer server) {
        int tick = server.getTickCount();
        Iterator<Map.Entry<UUID, Probe>> iterator = pending.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Probe> entry = iterator.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            Probe probe = entry.getValue();
            if (player == null) {
                iterator.remove();
            } else if (tick - probe.started() >= backend.settings().handshakeTimeoutTicks()) {
                iterator.remove();
                if (backend.settings().requireClientMod()) {
                    player.connection.disconnect(Component.literal("전용 클라이언트 모드가 필요합니다. 런처에서 최신 모드를 적용한 뒤 다시 접속해주세요."));
                }
            } else if (tick - probe.next() >= 0) {
                entry.setValue(new Probe(probe.started(), tick + backend.settings().probeIntervalTicks()));
                send(player, ModMessageType.HELLO_REQUEST, 0, EMPTY);
            }
        }
    }

    private boolean versionMatches(String version) {
        String expected = backend.settings().expectedModVersion().trim();
        return expected.isEmpty() || expected.equals("*") || expected.equals(version.trim());
    }

    private void reject(ServerPlayer player, String reason) {
        if (verified.remove(player.getUUID()) != null) {
            send(player, ModMessageType.SYNC_FULL, 0, EMPTY_SYNC);
            backend.npc().disconnected(player);
        }
        pending.remove(player.getUUID());
        if (backend.settings().requireClientMod()) {
            player.connection.disconnect(Component.literal(reason));
        }
    }

    private void disconnect(ServerPlayer player) {
        pending.remove(player.getUUID());
        verified.remove(player.getUUID());
        backend.npc().disconnected(player);
    }

    private record Probe(int started, int next) { }
}
