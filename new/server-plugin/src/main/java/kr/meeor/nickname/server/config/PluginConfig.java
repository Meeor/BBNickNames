package kr.meeor.nickname.server.config;

import kr.meeor.nickname.common.config.ConfigKeys;
import kr.meeor.nickname.common.protocol.ModProtocol;
import kr.meeor.nickname.common.text.NicknameTextPolicy;
import org.bukkit.plugin.java.JavaPlugin;

public record PluginConfig(
        boolean debug,
        boolean clientRenderRequired,
        boolean modCheckEnabled,
        String modCheckAction,
        int modCheckTimeoutTicks,
        int modCheckProbeIntervalTicks,
        String expectedModVersion,
        String modCheckKickMessage,
        String protocolMismatchMessage,
        String modVersionMismatchMessage,
        int expectedProtocolVersion,
        NicknameTextPolicy nicknameTextPolicy,
        NicknameTextPolicy prefixTextPolicy,
        NicknameTextPolicy statusTextPolicy,
        String overheadPrefixNicknameSeparator,
        boolean tabEnabled,
        String tabLineSeparator,
        boolean chatEnabled,
        String chatLineSeparator,
        int npcMaxSuccessfulChanges,
        String npcDisplayName,
        boolean removeExternalSourcesOnPluginDisable
) {
    public static PluginConfig load(JavaPlugin plugin) {
        return new PluginConfig(
                plugin.getConfig().getBoolean(ConfigKeys.DEBUG, false),
                plugin.getConfig().getBoolean(ConfigKeys.CLIENT_RENDER_REQUIRED, true),
                plugin.getConfig().getBoolean(ConfigKeys.MOD_CHECK_ENABLED, true),
                plugin.getConfig().getString(ConfigKeys.MOD_CHECK_ACTION, "kick"),
                Math.max(20, plugin.getConfig().getInt(ConfigKeys.MOD_CHECK_TIMEOUT_TICKS, 600)),
                Math.max(1, plugin.getConfig().getInt(ConfigKeys.MOD_CHECK_PROBE_INTERVAL_TICKS, 20)),
                plugin.getConfig().getString(ConfigKeys.MOD_CHECK_EXPECTED_MOD_VERSION, "1.0.0"),
                plugin.getConfig().getString(
                        ConfigKeys.MOD_CHECK_KICK_MESSAGE,
                        "전용 클라이언트 모드가 필요합니다. 런처에서 최신 모드 구성을 적용한 뒤 다시 접속해주세요."
                ),
                plugin.getConfig().getString(
                        ConfigKeys.MOD_CHECK_PROTOCOL_MISMATCH_MESSAGE,
                        "전용 클라이언트 모드의 프로토콜 버전이 서버와 맞지 않습니다. 런처에서 최신 모드 구성을 적용한 뒤 다시 접속해주세요."
                ),
                plugin.getConfig().getString(
                        ConfigKeys.MOD_CHECK_MOD_VERSION_MISMATCH_MESSAGE,
                        "전용 클라이언트 모드 버전이 서버와 맞지 않습니다. 런처에서 최신 모드 구성을 적용한 뒤 다시 접속해주세요."
                ),
                ModProtocol.VERSION,
                textPolicy(plugin, ConfigKeys.TEXT_NICKNAME_MAX_LINES, 3),
                textPolicy(plugin, ConfigKeys.TEXT_PREFIX_MAX_LINES, 2),
                textPolicy(plugin, ConfigKeys.TEXT_STATUS_MAX_LINES, 2),
                plugin.getConfig().getString(ConfigKeys.OVERHEAD_PREFIX_NICKNAME_SEPARATOR, " "),
                plugin.getConfig().getBoolean(ConfigKeys.TAB_ENABLED, true),
                plugin.getConfig().getString(ConfigKeys.TAB_LINE_SEPARATOR, " "),
                plugin.getConfig().getBoolean(ConfigKeys.CHAT_ENABLED, true),
                plugin.getConfig().getString(ConfigKeys.CHAT_LINE_SEPARATOR, " "),
                Math.max(0, plugin.getConfig().getInt("npc-change.max-successful-changes", 1)),
                plugin.getConfig().getString("npc.display-name", "닉네임 변경"),
                plugin.getConfig().getBoolean(ConfigKeys.EXTERNAL_SOURCES_REMOVE_ON_PLUGIN_DISABLE, true)
        );
    }

    public boolean shouldKickForMissingMod() {
        return clientRenderRequired && modCheckEnabled && "kick".equalsIgnoreCase(modCheckAction);
    }

    private static NicknameTextPolicy textPolicy(JavaPlugin plugin, String maxLinesKey, int fallbackMaxLines) {
        int legacyMaxLines = plugin.getConfig().getInt(ConfigKeys.TEXT_MAX_LINES, fallbackMaxLines);
        return new NicknameTextPolicy(
                Math.max(0, plugin.getConfig().getInt(ConfigKeys.TEXT_MIN_VISIBLE_LENGTH, 1)),
                Math.max(1, plugin.getConfig().getInt(ConfigKeys.TEXT_MAX_VISIBLE_LENGTH, 32)),
                Math.max(1, plugin.getConfig().getInt(maxLinesKey, legacyMaxLines)),
                plugin.getConfig().getBoolean(ConfigKeys.TEXT_ALLOW_SECTION_SIGN, false),
                NicknameTextPolicy.WHITE_RGB
        );
    }
}
