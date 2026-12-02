package kr.meeor.nickname.server.config;

import org.bukkit.configuration.file.FileConfiguration;

public record MessageConfig(
        String prefix,
        String modRequired,
        String playerOnly,
        String noPermission,
        String usageKorean,
        String usageEnglish,
        String nicknameSet,
        String nicknameReset,
        String prefixSet,
        String prefixReset,
        String statusSet,
        String statusReset,
        String colorStaticSet,
        String colorGradientSet,
        String colorReset,
        String displayModeSet,
        String validationFailed,
        String saveFailed,
        String duplicateNickname,
        String duplicateMinecraftName
) {
    public static MessageConfig load(ConfigLoader loader) {
        FileConfiguration messages = loader.loadBundledYaml("messages.yml");
        return new MessageConfig(
                messages.getString("prefix", "&8[&b닉네임&8]&r "),
                messages.getString(
                        "mod-required",
                        "전용 클라이언트 모드가 필요합니다. 런처에서 최신 모드 구성을 적용한 뒤 다시 접속해주세요."
                ),
                messages.getString("player-only", "이 명령어는 플레이어만 사용할 수 있습니다."),
                messages.getString("no-permission", "권한이 없습니다."),
                withRequiredLines(messages.getString("usage-korean", "사용법:\n/닉 설정 <닉네임>\n/닉 설정 <플레이어> <닉네임>\n/닉 리셋 [플레이어]\n/닉 칭호 설정 [플레이어] <칭호>\n/닉 칭호 리셋 [플레이어]\n/닉 상태 설정 [플레이어] <상태>\n/닉 상태 리셋 [플레이어]\n/닉 표시 [플레이어|*|all|전체|@a] <on|off|toggle>\n/닉 칭호표시 [플레이어|*|all|전체|@a] <on|off|toggle>\n/닉 확인 <닉네임>\n/닉 NPC <소환|제거>\n/닉 리로드"), "/닉 설정 <플레이어> <닉네임>", "/닉 표시 [플레이어|*|all|전체|@a] <on|off|toggle>", "/닉 칭호표시 [플레이어|*|all|전체|@a] <on|off|toggle>", "/닉 리로드"),
                withRequiredLines(messages.getString("usage-english", "Usage:\n/nick set <nickname>\n/nick set <player> <nickname>\n/nick reset [player]\n/nick prefix set [player] <prefix>\n/nick prefix reset [player]\n/nick status set [player] <status>\n/nick status reset [player]\n/nick visible [player|*|all|전체|@a] <on|off|toggle>\n/nick title-visible [player|*|all|전체|@a] <on|off|toggle>\n/nick lookup <nickname>\n/nick npc <spawn|remove>\n/nick reload"), "/nick set <player> <nickname>", "/nick visible [player|*|all|전체|@a] <on|off|toggle>", "/nick title-visible [player|*|all|전체|@a] <on|off|toggle>", "/nick reload"),
                detailed(messages, "nickname-set", "{subject}닉네임을 {value}&r로 변경했습니다.", "{subject}", "{value}"),
                detailed(messages, "nickname-reset", "{subject}닉네임을 초기화했습니다.", "{subject}"),
                detailed(messages, "prefix-set", "{subject}칭호를 {value}&r로 변경했습니다.", "{subject}", "{value}"),
                detailed(messages, "prefix-reset", "{subject}칭호를 초기화했습니다.", "{subject}"),
                detailed(messages, "status-set", "{subject}상태 문구를 {value}&r로 변경했습니다.", "{subject}", "{value}"),
                detailed(messages, "status-reset", "{subject}상태 문구를 초기화했습니다.", "{subject}"),
                detailed(messages, "color-static-set", "{subject}{segment} 정적 색상을 {value}로 변경했습니다.", "{subject}", "{segment}", "{value}"),
                detailed(messages, "color-gradient-set", "{subject}{segment} 그라데이션 색상을 {value}로 변경했습니다.", "{subject}", "{segment}", "{value}"),
                detailed(messages, "color-reset", "{subject}{segment} 색상 설정을 초기화했습니다.", "{subject}", "{segment}"),
                detailed(messages, "display-mode-set", "{subject}{segment} 표시 모드를 {mode}로 변경했습니다. (라인: {lines})", "{subject}", "{segment}", "{mode}", "{lines}"),
                messages.getString("validation-failed", "입력값을 사용할 수 없습니다: {reason}"),
                messages.getString("save-failed", "저장에 실패해 변경을 적용하지 않았습니다."),
                messages.getString("duplicate-nickname", "이미 사용 중인 닉네임입니다."),
                messages.getString("duplicate-minecraft-name", "다른 플레이어의 실제 Minecraft 이름과 충돌합니다.")
        );
    }

    private static String detailed(FileConfiguration messages, String key, String fallback, String... placeholders) {
        String configured = messages.getString(key, fallback);
        if (configured == null) {
            return fallback;
        }
        for (String placeholder : placeholders) {
            if (!configured.contains(placeholder)) {
                return fallback;
            }
        }
        return configured;
    }

    private static String withRequiredLines(String configured, String... requiredLines) {
        String result = configured == null ? "" : configured.lines()
                .filter(line -> !line.trim().startsWith("/nick other ") && !line.trim().startsWith("/닉 대상 "))
                .collect(java.util.stream.Collectors.joining("\n"));
        for (String requiredLine : requiredLines) {
            if (!result.contains(requiredLine)) {
                result = result.isBlank() ? requiredLine : result + "\n" + requiredLine;
            }
        }
        return result;
    }
}
