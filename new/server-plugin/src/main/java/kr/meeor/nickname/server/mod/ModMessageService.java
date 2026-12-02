package kr.meeor.nickname.server.mod;

import kr.meeor.nickname.common.protocol.HelloPayloadCodec;
import kr.meeor.nickname.common.protocol.ModMessageCodec;
import kr.meeor.nickname.common.protocol.ModMessageType;
import kr.meeor.nickname.common.protocol.ModProtocol;
import kr.meeor.nickname.common.protocol.NicknameSyncCodec;
import kr.meeor.nickname.common.protocol.NicknameSyncPayload;
import kr.meeor.nickname.common.protocol.ProtocolException;
import kr.meeor.nickname.common.sync.NicknameRenderState;
import kr.meeor.nickname.server.config.PluginConfig;
import kr.meeor.nickname.server.profile.NicknameProfileRepository;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.player.PlayerHideEntityEvent;
import org.bukkit.event.player.PlayerShowEntityEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.messaging.Messenger;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ModMessageService implements PluginMessageListener, Listener {
    private static final int SYNC_PAYLOAD_LIMIT = Math.min(
            ModProtocol.MAX_PAYLOAD_BYTES, Messenger.MAX_MESSAGE_SIZE - ModProtocol.HEADER_BYTES);

    private final Plugin plugin;
    private volatile PluginConfig config;
    private final NicknameProfileRepository profiles;
    private final ModSessionRegistry sessions = new ModSessionRegistry();
    private final Map<UUID, Runnable> handshakeCallbacks = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> postHandshakeTasks = new ConcurrentHashMap<>();
    private GuiMessageHandler guiMessageHandler;

    public ModMessageService(Plugin plugin, PluginConfig config, NicknameProfileRepository profiles) {
        this.plugin = plugin;
        this.config = config;
        this.profiles = profiles;
    }

    public void updateConfig(PluginConfig config) {
        this.config = java.util.Objects.requireNonNull(config, "config");
    }

    public ModSessionRegistry sessions() {
        return sessions;
    }

    public void sendHelloRequest(Player player) {
        debug("HELLO_REQUEST player=" + player.getName());
        send(player, ModMessageType.HELLO_REQUEST, 0L, new byte[0]);
    }

    public void sendHelloAck(Player player, long requestId) {
        debug("HELLO_ACK player=" + player.getName());
        send(player, ModMessageType.HELLO_ACK, requestId, new byte[0]);
    }

    public void setGuiMessageHandler(GuiMessageHandler guiMessageHandler) {
        this.guiMessageHandler = guiMessageHandler;
    }

    public void sendOpenNicknameGui(Player player, long requestId) {
        send(player, ModMessageType.OPEN_NICKNAME_GUI, requestId, new byte[0]);
    }

    public void sendCloseNicknameGui(Player player, long requestId) {
        send(player, ModMessageType.CLOSE_NICKNAME_GUI, requestId, new byte[0]);
    }

    public void sendFullSync(Player viewer) {
        if (!sessions.isModCapable(viewer.getUniqueId())) {
            return;
        }

        List<NicknameRenderState> states = Bukkit.getOnlinePlayers().stream()
                .filter(owner -> shouldSendNameplate(viewer, owner))
                .map(profiles::renderState)
                .toList();
        List<byte[]> payloads = NicknameSyncCodec.encodeFullSyncPayloads(new NicknameSyncPayload(states), SYNC_PAYLOAD_LIMIT);
        send(viewer, ModMessageType.SYNC_FULL, 0L, payloads.get(0));
        for (int index = 1; index < payloads.size(); index++) {
            send(viewer, ModMessageType.SYNC_PLAYER, 0L, payloads.get(index));
        }
    }

    public void broadcastPlayer(Player owner) {
        NicknameRenderState state = profiles.renderState(owner);
        byte[] payload = NicknameSyncCodec.encodeState(state);
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (sessions.isModCapable(viewer.getUniqueId())) {
                if (shouldSendNameplate(viewer, owner)) {
                    send(viewer, ModMessageType.SYNC_PLAYER, 0L, payload);
                } else if (!viewer.getUniqueId().equals(owner.getUniqueId())) {
                    send(viewer, ModMessageType.REMOVE_PLAYER, 0L, NicknameSyncCodec.encodeUuid(owner.getUniqueId()));
                }
            }
        }
    }

    @EventHandler
    public void onPlayerHidden(PlayerHideEntityEvent event) {
        if (event.getEntity() instanceof Player owner && sessions.isModCapable(event.getPlayer().getUniqueId())) {
            send(event.getPlayer(), ModMessageType.REMOVE_PLAYER, 0L, NicknameSyncCodec.encodeUuid(owner.getUniqueId()));
        }
    }

    @EventHandler
    public void onPlayerShown(PlayerShowEntityEvent event) {
        if (!(event.getEntity() instanceof Player owner)) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> sendPlayerToViewer(event.getPlayer(), owner));
    }

    @EventHandler
    public void onPotionEffectChanged(EntityPotionEffectEvent event) {
        if (event.getEntity() instanceof Player owner) {
            Bukkit.getScheduler().runTask(plugin, () -> broadcastPlayer(owner));
        }
    }

    private void sendPlayerToViewer(Player viewer, Player owner) {
        if (!viewer.isOnline() || !owner.isOnline() || !sessions.isModCapable(viewer.getUniqueId())) {
            return;
        }
        if (!shouldSendNameplate(viewer, owner)) {
            send(viewer, ModMessageType.REMOVE_PLAYER, 0L, NicknameSyncCodec.encodeUuid(owner.getUniqueId()));
            return;
        }
        byte[] payload = NicknameSyncCodec.encodeState(profiles.renderState(owner));
        send(viewer, ModMessageType.SYNC_PLAYER, 0L, payload);
    }

    public void broadcastRemove(UUID ownerId) {
        byte[] payload = NicknameSyncCodec.encodeUuid(ownerId);
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (sessions.isModCapable(viewer.getUniqueId()) && !viewer.getUniqueId().equals(ownerId)) {
                send(viewer, ModMessageType.REMOVE_PLAYER, 0L, payload);
            }
        }
    }

    public void onHandshake(UUID playerId, Runnable callback) {
        handshakeCallbacks.put(playerId, callback);
    }

    public void clearHandshake(UUID playerId) {
        handshakeCallbacks.remove(playerId);
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!ModProtocol.CHANNEL.equals(channel)) {
            return;
        }

        ModMessageCodec.DecodedMessage decoded;
        try {
            decoded = ModMessageCodec.decode(message);
        } catch (ProtocolException ex) {
            plugin.getLogger().warning("Invalid BBNickNames mod message from " + player.getName() + ": " + ex.getMessage());
            return;
        }

        if (decoded.header().protocolVersion() != config.expectedProtocolVersion()) {
            plugin.getLogger().warning("Protocol mismatch from " + player.getName() + ": " + decoded.header().protocolVersion());
            failHandshake(player, config.protocolMismatchMessage());
            return;
        }

        if (decoded.header().messageType() == ModMessageType.HELLO) {
            debug("HELLO_RESPONSE player=" + player.getName());
            HelloPayloadCodec.HelloPayload hello;
            try {
                hello = HelloPayloadCodec.decode(decoded.payload());
            } catch (ProtocolException ex) {
                plugin.getLogger().warning("Invalid BBNickNames HELLO payload from " + player.getName() + ": " + ex.getMessage());
                failHandshake(player, config.modVersionMismatchMessage());
                return;
            }
            if (!modVersionMatches(hello.modVersion())) {
                plugin.getLogger().warning("Mod version mismatch from " + player.getName() + ": " + hello.modVersion());
                failHandshake(player, config.modVersionMismatchMessage());
                return;
            }

            sessions.markModCapable(player.getUniqueId());
            debug("HANDSHAKE_SUCCESS player=" + player.getName());
            sendHelloAck(player, decoded.header().requestId());
            sendFullSync(player);
            broadcastPlayer(player);
            schedulePostHandshakeSync(player.getUniqueId());
            Runnable callback = handshakeCallbacks.remove(player.getUniqueId());
            if (callback != null) {
                callback.run();
            }
            return;
        }

        if (decoded.header().messageType() == ModMessageType.NICKNAME_SUBMIT) {
            if (guiMessageHandler != null) {
                guiMessageHandler.onNicknameSubmit(player, decoded.header().requestId(), new String(decoded.payload(), java.nio.charset.StandardCharsets.UTF_8));
            }
            return;
        }

        if (decoded.header().messageType() == ModMessageType.GUI_CLOSED) {
            if (guiMessageHandler != null) {
                guiMessageHandler.onGuiClosed(player, decoded.header().requestId());
            }
        }
    }

    private void send(Player player, ModMessageType type, long requestId, byte[] payload) {
        byte[] encoded = ModMessageCodec.encode(type, requestId, payload);
        debug("SEND type=" + type
                + " requestId=" + requestId
                + " payloadBytes=" + (payload == null ? 0 : payload.length)
                + " encodedBytes=" + encoded.length
                + " player=" + player.getName());
        player.sendPluginMessage(plugin, ModProtocol.CHANNEL, encoded);
    }

    private boolean modVersionMatches(String clientModVersion) {
        String expected = config.expectedModVersion();
        if (expected == null || expected.isBlank() || "*".equals(expected.trim())) {
            return true;
        }
        return expected.trim().equals(clientModVersion == null ? "" : clientModVersion.trim());
    }

    private static boolean shouldSendNameplate(Player viewer, Player owner) {
        if (viewer.getUniqueId().equals(owner.getUniqueId())) {
            return true;
        }
        return viewer.canSee(owner);
    }

    private void schedulePostHandshakeSync(UUID playerId) {
        BukkitTask previous = postHandshakeTasks.remove(playerId);
        if (previous != null) {
            previous.cancel();
        }
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            postHandshakeTasks.remove(playerId);
            Player online = Bukkit.getPlayer(playerId);
            if (online == null || !sessions.isModCapable(playerId)) {
                return;
            }
            sendFullSync(online);
            broadcastPlayer(online);
        }, 20L);
        postHandshakeTasks.put(playerId, task);
    }

    private void failHandshake(Player player, String message) {
        sessions.remove(player.getUniqueId());
        Runnable callback = handshakeCallbacks.remove(player.getUniqueId());
        if (callback != null) {
            callback.run();
        }
        if (config.shouldKickForMissingMod()) {
            player.kick(Component.text(message));
        }
    }

    public void shutdown() {
        handshakeCallbacks.clear();
        postHandshakeTasks.values().forEach(BukkitTask::cancel);
        postHandshakeTasks.clear();
        sessions.clear();
    }

    private void debug(String message) {
        if (config.debug()) {
            plugin.getLogger().info("[BBNickNames-Debug] " + message);
        }
    }

    public interface GuiMessageHandler {
        void onNicknameSubmit(Player player, long requestId, String raw);

        void onGuiClosed(Player player, long requestId);
    }
}
