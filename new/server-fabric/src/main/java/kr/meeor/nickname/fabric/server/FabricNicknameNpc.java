package kr.meeor.nickname.fabric.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import kr.meeor.nickname.common.protocol.ModMessageType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

public final class FabricNicknameNpc {
    private static final Logger LOGGER = LoggerFactory.getLogger(FabricNicknameNpc.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern PLAYER_NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final String ENTITY_TAG = "bbnicknames.nickname_npc";
    private static final String COLLISION_TEAM = "bbnicknames_npc";
    private static final long OPEN_DEBOUNCE_NANOS = TimeUnit.MILLISECONDS.toNanos(200);
    private static final byte[] EMPTY_PAYLOAD = new byte[0];

    private final FabricNickServer backend;
    private final Path file;
    private final Map<UUID, PendingRequest> requests = new HashMap<>();
    private final Set<Entity> loadedNpcs = new HashSet<>();
    private Placement active;
    private boolean readable;
    private int restoreTicks;

    public FabricNicknameNpc(FabricNickServer backend, Path configPath) {
        this.backend = backend;
        this.file = configPath.toAbsolutePath();
    }

    public void register() {
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!(player instanceof ServerPlayer serverPlayer) || !isNicknameNpc(entity)) {
                return InteractionResult.PASS;
            }
            if (hand != InteractionHand.MAIN_HAND || serverPlayer.isSpectator() || !isActive(entity)) {
                return InteractionResult.FAIL;
            }
            if (!backend.isVerified(serverPlayer)) {
                serverPlayer.sendSystemMessage(message("전용 모드가 설치되어 있어야 닉네임을 변경할 수 있습니다."));
                return InteractionResult.FAIL;
            }

            UUID playerId = serverPlayer.getUUID();
            PendingRequest pending = requests.get(playerId);
            long now = System.nanoTime();
            if (pending == null || now - pending.openedAt() >= OPEN_DEBOUNCE_NANOS) {
                long requestId = ThreadLocalRandom.current().nextLong(1L, Long.MAX_VALUE);
                requests.put(playerId, new PendingRequest(requestId, now));
                backend.send(serverPlayer, ModMessageType.OPEN_NICKNAME_GUI, requestId, EMPTY_PAYLOAD);
            }
            return FabricServerPlatform.interactionSuccess();
        });
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                player instanceof ServerPlayer && isNicknameNpc(entity) ? InteractionResult.FAIL : InteractionResult.PASS);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !isNicknameNpc(entity));
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (isNicknameNpc(entity)) {
                loadedNpcs.add(entity);
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
    }

    public void restore(MinecraftServer server) {
        requests.clear();
        loadedNpcs.clear();
        restoreTicks = 0;
        try {
            active = read().placement();
            readable = true;
            for (ServerLevel level : server.getAllLevels()) {
                for (Entity entity : level.getAllEntities()) {
                    if (isNicknameNpc(entity)) {
                        loadedNpcs.add(entity);
                    }
                }
            }
        } catch (IOException exception) {
            readable = false;
            LOGGER.error("Could not read BBNickNames NPC data {}", file, exception);
        }
    }

    public void refreshDisplayName(MinecraftServer server) {
        if (!readable) {
            restore(server);
        }
        Entity entity = findActive(server);
        if (entity != null) {
            applyName(entity);
        }
    }

    public int spawn(CommandSourceStack source, String profileName) {
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            source.sendFailure(message("NPC는 게임에 접속한 플레이어만 소환할 수 있습니다."));
            return 0;
        }
        if (profileName != null && !PLAYER_NAME.matcher(profileName).matches()) {
            source.sendFailure(message("마네킹 스킨에 사용할 플레이어 이름이 올바르지 않습니다."));
            return 0;
        }
        if (profileName != null && !FabricServerPlatform.supportsMannequin()) {
            source.sendFailure(message("이 Minecraft 버전에서는 주민 닉네임 변경 NPC만 소환할 수 있습니다."));
            return 0;
        }
        if (!readable) {
            source.sendFailure(message("NPC 설정을 읽을 수 없습니다. 파일을 확인한 뒤 리로드해주세요."));
            return 0;
        }

        ServerLevel level = FabricPlayerLevel.get(player);
        Placement replacement = new Placement(
                UUID.randomUUID(), FabricIdentifiers.dimension(level),
                player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot(), profileName
        );
        Entity previous = findActive(source.getServer());
        Entity entity = null;
        try {
            read();
            entity = spawnEntity(level, replacement);
            write(new StoredNpc(true, replacement));
        } catch (IOException | RuntimeException exception) {
            if (entity != null) {
                entity.discard();
            }
            LOGGER.error("Could not replace BBNickNames NPC", exception);
            source.sendFailure(message("닉네임 변경 NPC를 소환하지 못했습니다. 서버 로그를 확인해주세요."));
            return 0;
        }

        commit(source.getServer(), replacement, previous);
        protectCollision(source.getServer().getScoreboard(), entity);
        String success = profileName == null ? "주민 닉네임 변경 NPC를 소환했습니다."
                : profileName + " 스킨의 마네킹 닉네임 변경 NPC를 소환했습니다.";
        source.sendSuccess(() -> message(success), false);
        return 1;
    }

    public int remove(CommandSourceStack source) {
        if (!readable) {
            source.sendFailure(message("NPC 설정을 읽을 수 없습니다. 파일을 확인한 뒤 리로드해주세요."));
            return 0;
        }
        Entity previous = findActive(source.getServer());
        try {
            read();
            write(new StoredNpc(false, null));
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("Could not remove BBNickNames NPC", exception);
            source.sendFailure(message("닉네임 변경 NPC를 제거하지 못했습니다. 서버 로그를 확인해주세요."));
            return 0;
        }

        commit(source.getServer(), null, previous);
        source.sendSuccess(() -> message("닉네임 변경 NPC를 제거했습니다."), false);
        return 1;
    }

    public void submit(ServerPlayer player, long requestId, String raw) {
        if (!backend.isVerified(player)) {
            return;
        }
        if (!consumeRequest(player.getUUID(), requestId)) {
            backend.send(player, ModMessageType.CLOSE_NICKNAME_GUI, requestId, EMPTY_PAYLOAD);
            player.sendSystemMessage(message("만료된 닉네임 변경 요청입니다. NPC를 다시 우클릭해주세요."));
            return;
        }

        String failure = backend.setNicknameFromNpc(player, raw);
        backend.send(player, ModMessageType.CLOSE_NICKNAME_GUI, requestId, EMPTY_PAYLOAD);
        player.sendSystemMessage(message(failure == null ? "닉네임을 " + raw + "로 변경했습니다." : failure));
    }

    public void closed(ServerPlayer player, long requestId) {
        consumeRequest(player.getUUID(), requestId);
    }

    public void disconnected(ServerPlayer player) {
        requests.remove(player.getUUID());
    }

    private boolean consumeRequest(UUID playerId, long requestId) {
        PendingRequest pending = requests.get(playerId);
        if (pending == null || pending.id() != requestId) {
            return false;
        }
        requests.remove(playerId);
        return true;
    }

    private void tick(MinecraftServer server) {
        for (Entity entity : loadedNpcs) {
            if (!entity.isRemoved()) {
                if (isActive(entity)) {
                    applyName(entity);
                    protectCollision(server.getScoreboard(), entity);
                } else if (readable) {
                    clearCollision(server.getScoreboard(), entity.getScoreboardName());
                    entity.discard();
                }
            }
        }
        loadedNpcs.clear();

        if (++restoreTicks < 20) {
            return;
        }
        restoreTicks = 0;
        if (!readable || active == null || findActive(server) != null
                || active.profileName() != null && !FabricServerPlatform.supportsMannequin()) {
            return;
        }
        ServerLevel level = level(server, active);
        BlockPos position = BlockPos.containing(active.x(), active.y(), active.z());
        if (level == null || !level.isPositionEntityTicking(position)) {
            return;
        }
        try {
            protectCollision(server.getScoreboard(), spawnEntity(level, active));
        } catch (RuntimeException exception) {
            LOGGER.error("Could not restore BBNickNames NPC at {}", active, exception);
        }
    }

    private Entity spawnEntity(ServerLevel level, Placement placement) {
        Entity entity = FabricServerPlatform.createNpc(level, placement.profileName());
        entity.setUUID(placement.id());
        entity.setPos(placement.x(), placement.y(), placement.z());
        entity.setYRot(placement.yaw());
        entity.setXRot(placement.pitch());
        entity.setYHeadRot(placement.yaw());
        entity.addTag(ENTITY_TAG);
        FabricEntityState.makeInvulnerable(entity);
        entity.setSilent(true);
        entity.setNoGravity(true);
        applyName(entity);
        if (!level.addFreshEntity(entity)) {
            throw new IllegalStateException("The server rejected the NPC entity.");
        }
        return entity;
    }

    private void commit(MinecraftServer server, Placement replacement, Entity previous) {
        if (active != null) {
            clearCollision(server.getScoreboard(), active.id().toString());
        }
        active = replacement;
        requests.clear();
        if (previous != null) {
            previous.discard();
        }
    }

    private Entity findActive(MinecraftServer server) {
        if (active == null) {
            return null;
        }
        ServerLevel level = level(server, active);
        Entity entity = level == null ? null : FabricServerPlatform.findEntity(level, active.id());
        return entity != null && !entity.isRemoved() && isActive(entity) ? entity : null;
    }

    private static ServerLevel level(MinecraftServer server, Placement placement) {
        for (ServerLevel level : server.getAllLevels()) {
            if (FabricIdentifiers.dimension(level).equals(placement.dimension())) {
                return level;
            }
        }
        return null;
    }

    private boolean isActive(Entity entity) {
        return readable && active != null && active.id().equals(entity.getUUID()) && isNicknameNpc(entity)
                && active.dimension().equals(FabricIdentifiers.dimension(entity.level()));
    }

    private static boolean isNicknameNpc(Entity entity) {
        return FabricEntityState.hasTag(entity, ENTITY_TAG);
    }

    private void applyName(Entity entity) {
        entity.setCustomName(Component.literal(backend.settings().npcDisplayName()));
        entity.setCustomNameVisible(true);
    }

    private static void protectCollision(Scoreboard scoreboard, Entity entity) {
        PlayerTeam team = scoreboard.getPlayerTeam(COLLISION_TEAM);
        if (team == null) {
            team = scoreboard.addPlayerTeam(COLLISION_TEAM);
        }
        team.setCollisionRule(Team.CollisionRule.NEVER);
        String member = entity.getScoreboardName();
        if (scoreboard.getPlayersTeam(member) != team) {
            scoreboard.addPlayerToTeam(member, team);
        }
    }

    private static void clearCollision(Scoreboard scoreboard, String member) {
        PlayerTeam team = scoreboard.getPlayersTeam(member);
        if (team != null && COLLISION_TEAM.equals(team.getName())) {
            scoreboard.removePlayerFromTeam(member, team);
        }
    }

    private StoredNpc read() throws IOException {
        if (Files.notExists(file)) {
            return new StoredNpc(false, null);
        }
        try (Reader reader = Files.newBufferedReader(file); JsonReader json = FabricServerPlatform.strictJsonReader(reader)) {
            StoredNpc state = GSON.getAdapter(StoredNpc.class).read(json);
            if (state == null || state.enabled() == null || state.enabled() != (state.placement() != null)
                    || state.placement() != null && !state.placement().valid() || json.peek() != JsonToken.END_DOCUMENT) {
                throw new IOException("Invalid NPC state in " + file);
            }
            return state;
        } catch (JsonParseException exception) {
            throw new IOException("Invalid NPC JSON in " + file, exception);
        }
    }

    private void write(StoredNpc state) throws IOException {
        Path directory = Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(directory, "bbnicknames-npc-", ".tmp");
        try {
            Files.writeString(temporary, GSON.toJson(state));
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException exception) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException cleanupFailure) {
                exception.addSuppressed(cleanupFailure);
            }
            throw exception;
        }
    }

    private static Component message(String text) {
        return Component.literal("[닉네임] " + text);
    }

    private record PendingRequest(long id, long openedAt) {}

    private record StoredNpc(Boolean enabled, Placement placement) {}

    private record Placement(UUID id, String dimension, Double x, Double y, Double z, Float yaw, Float pitch, String profileName) {
        private boolean valid() {
            return id != null && dimension != null && FabricIdentifiers.valid(dimension)
                    && x != null && Double.isFinite(x) && y != null && Double.isFinite(y) && z != null && Double.isFinite(z)
                    && yaw != null && Float.isFinite(yaw) && pitch != null && Float.isFinite(pitch)
                    && (profileName == null || PLAYER_NAME.matcher(profileName).matches());
        }
    }
}
