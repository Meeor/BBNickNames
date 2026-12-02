package kr.meeor.nickname.fabric.server;

import kr.meeor.nickname.common.protocol.ModMessageType;
import kr.meeor.nickname.common.sync.NicknameRenderState;
import kr.meeor.nickname.common.text.DuplicateKeyNormalizer;
import kr.meeor.nickname.common.text.NicknameParser;
import kr.meeor.nickname.common.text.NicknameRawText;
import kr.meeor.nickname.common.text.NicknameTextPolicy;
import kr.meeor.nickname.server.profile.NicknameProfile;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Pattern;

public final class FabricNickServer implements DedicatedServerModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("BBNickNames");
    private static final Pattern NPC_FORMAT = Pattern.compile("§|&[0-9a-fk-or]|(?:&)?#[0-9a-f]{6}", Pattern.CASE_INSENSITIVE);
    private static FabricNickServer instance;

    private FabricProfiles profiles;
    private FabricSettings settings = FabricSettings.defaults();
    private FabricNicknameNpc npc;
    private FabricNickNetwork network;
    private Path settingsPath;
    private MinecraftServer server;
    private boolean active;
    private boolean profilesLoaded;

    @Override
    public void onInitializeServer() {
        instance = this;
        Path folder = FabricLoader.getInstance().getConfigDir().resolve("bbnicknames");
        settingsPath = folder.resolve("config.json");
        profiles = new FabricProfiles(folder.resolve("players.yml"));
        npc = new FabricNicknameNpc(this, folder.resolve("npc.json"));
        network = new FabricNickNetwork(this);
        network.register();
        npc.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> FabricNickCommands.register(dispatcher, this));
        ServerLifecycleEvents.SERVER_STARTED.register(this::start);
        ServerLifecycleEvents.SERVER_STOPPING.register(this::stop);
        ServerTickEvents.END_SERVER_TICK.register(minecraftServer -> {
            if (minecraftServer.getTickCount() % 200 == 0) {
                saveProfiles();
            }
        });
    }

    private void start(MinecraftServer minecraftServer) {
        server = minecraftServer;
        network.reset();
        try {
            FabricSettings next = FabricSettings.load(settingsPath);
            loadProfiles();
            settings = next;
            active = true;
            npc.restore(server);
            LOGGER.info("BBNickNames Fabric server initialized");
        } catch (IOException exception) {
            LOGGER.error("BBNickNames initialization failed. Fix the configuration or players.yml and run /nick reload.", exception);
        }
    }

    private void stop(MinecraftServer minecraftServer) {
        saveProfiles();
        network.reset();
        active = false;
        profilesLoaded = false;
        server = null;
    }

    private void loadProfiles() throws IOException {
        profilesLoaded = false;
        profiles.load();
        profilesLoaded = true;
    }

    private void saveProfiles() {
        if (!active || !profilesLoaded) {
            return;
        }
        try {
            profiles.save();
        } catch (IOException exception) {
            LOGGER.error("Could not save BBNickNames profiles", exception);
        }
    }

    public String reload(MinecraftServer minecraftServer) {
        boolean wasActive = active;
        try {
            FabricSettings next = FabricSettings.load(settingsPath);
            loadProfiles();
            settings = next;
            active = true;
        } catch (IOException exception) {
            LOGGER.error("Could not reload BBNickNames settings or profiles", exception);
            return "닉네임 설정 또는 플레이어 데이터를 불러오지 못했습니다. 서버 로그를 확인해주세요.";
        }
        if (wasActive) {
            npc.refreshDisplayName(minecraftServer);
        } else {
            npc.restore(minecraftServer);
        }
        for (ServerPlayer player : minecraftServer.getPlayerList().getPlayers()) {
            touchOnline(player);
            FabricDisplayNames.refreshTab(minecraftServer, player);
        }
        network.reload(minecraftServer);
        return null;
    }

    boolean active() {
        return active;
    }

    public FabricProfiles profiles() {
        return profiles;
    }

    public FabricSettings settings() {
        return settings;
    }

    public FabricNicknameNpc npc() {
        return npc;
    }

    boolean isVerified(ServerPlayer player) {
        return network.isVerified(player);
    }

    void send(ServerPlayer player, ModMessageType type, long requestId, byte[] payload) {
        network.send(player, type, requestId, payload);
    }

    void touchOnline(ServerPlayer player) {
        profiles.touch(player.getUUID(), FabricServerPlatform.profileName(player.getGameProfile()));
    }

    NicknameRenderState renderState(ServerPlayer player) {
        NicknameProfile profile = profiles.touch(player.getUUID(), FabricServerPlatform.profileName(player.getGameProfile()));
        return profiles.state(profile, true, settings);
    }

    public String change(UUID playerId, String minecraftName, Consumer<NicknameProfile> mutation) {
        if (!active || !profilesLoaded) {
            return "닉네임 데이터를 사용할 수 없습니다. 서버 로그를 확인해주세요.";
        }
        NicknameProfile previous = profiles.find(playerId);
        String previousName = previous == null ? null : previous.lastKnownMinecraftName();
        NicknameProfile.Snapshot snapshot = previous == null ? null : previous.snapshot();
        NicknameProfile profile = profiles.touch(playerId, minecraftName);
        try {
            mutation.accept(profile);
            profiles.save();
        } catch (IOException | RuntimeException exception) {
            if (snapshot == null) {
                profiles.remove(playerId);
            } else {
                profile.setLastKnownMinecraftName(previousName);
                profile.restore(snapshot);
            }
            LOGGER.error("Could not save BBNickNames profile {}", playerId, exception);
            return "저장에 실패해 닉네임 변경을 적용하지 않았습니다.";
        }

        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        if (player != null) {
            FabricDisplayNames.refreshTab(server, player);
            network.broadcast(player);
        }
        return null;
    }

    public String setText(UUID playerId, String minecraftName, TextField field, String raw) {
        String failure = validateText(playerId, field, raw);
        if (failure != null) {
            return failure;
        }
        return change(playerId, minecraftName, profile -> {
            switch (field) {
                case NICKNAME -> profile.setNicknameRaw(raw);
                case PREFIX -> profile.setPrefixRaw(raw);
                case STATUS -> profile.setStatusRaw(raw);
            }
        });
    }

    String setNicknameFromNpc(ServerPlayer player, String raw) {
        String input = NicknameRawText.decodeUnicodeEscapes(raw);
        if (input == null || input.contains("\n") || input.contains("\r") || input.contains("\\n")) {
            return "NPC를 통한 닉네임 설정에서는 줄바꿈을 사용할 수 없습니다.";
        }
        if (NPC_FORMAT.matcher(input).find()) {
            return "NPC를 통한 닉네임 설정에서는 색상과 서식 코드를 사용할 수 없습니다.";
        }
        UUID id = player.getUUID();
        NicknameProfile current = profiles.find(id);
        if ((current == null ? 0 : current.npcSuccessfulChanges()) >= settings.npcMaxSuccessfulChanges()) {
            return "NPC를 통한 닉네임 변경 가능 횟수를 모두 사용했습니다.";
        }
        String failure = validateText(id, TextField.NICKNAME, input);
        if (failure != null) {
            return failure;
        }
        return change(id, FabricServerPlatform.profileName(player.getGameProfile()), profile -> {
            profile.setNicknameRaw(input);
            profile.incrementNpcSuccessfulChanges();
        });
    }

    private String validateText(UUID owner, TextField field, String raw) {
        if (raw == null) {
            return null;
        }
        NicknameTextPolicy policy = switch (field) {
            case NICKNAME -> settings.nicknameTextPolicy();
            case PREFIX -> settings.prefixTextPolicy();
            case STATUS -> settings.statusTextPolicy();
        };
        NicknameParser.ParseResult parsed = NicknameParser.parse(raw, policy);
        if (!parsed.valid()) {
            return switch (parsed.validation().errorKey()) {
                case "nickname.empty", "nickname.too_short" -> "내용을 더 입력해주세요.";
                case "nickname.too_long" -> "입력값이 너무 깁니다.";
                case "nickname.too_many_lines" -> "입력한 줄 수가 제한을 초과했습니다.";
                case "nickname.physical_newline_disallowed" -> "실제 줄바꿈은 사용할 수 없습니다.";
                case "nickname.invalid_hex" -> "올바른 HEX 색상 코드를 입력해주세요.";
                case "nickname.section_sign_disallowed" -> "§ 서식 문자는 사용할 수 없습니다.";
                default -> "입력값을 사용할 수 없습니다.";
            };
        }
        if (field != TextField.NICKNAME) {
            return null;
        }
        String candidate = DuplicateKeyNormalizer.normalize(raw);
        if (candidate.isEmpty()) {
            return "표시할 수 있는 문자를 입력해주세요.";
        }
        for (NicknameProfile profile : profiles.all()) {
            if (!profile.ownerUuid().equals(owner)) {
                if (candidate.equals(DuplicateKeyNormalizer.normalize(profile.lastKnownMinecraftName()))) {
                    return "다른 플레이어의 실제 Minecraft 이름과 충돌합니다.";
                }
                if (candidate.equals(DuplicateKeyNormalizer.normalize(profile.nicknameRaw()))) {
                    return "이미 사용 중인 닉네임입니다.";
                }
            }
        }
        if (server != null) {
            for (ServerPlayer other : server.getPlayerList().getPlayers()) {
                if (!other.getUUID().equals(owner) && candidate.equals(DuplicateKeyNormalizer.normalize(FabricServerPlatform.profileName(other.getGameProfile())))) {
                    return "다른 플레이어의 실제 Minecraft 이름과 충돌합니다.";
                }
            }
        }
        return null;
    }

    public static Component displayName(ServerPlayer player, boolean tab) {
        FabricNickServer backend = instance;
        if (backend == null || !backend.active) {
            return null;
        }
        return FabricDisplayNames.displayName(player, backend, tab);
    }

    public enum TextField { NICKNAME, PREFIX, STATUS }
}
