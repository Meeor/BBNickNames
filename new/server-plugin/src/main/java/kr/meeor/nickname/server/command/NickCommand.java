package kr.meeor.nickname.server.command;

import kr.meeor.nickname.common.permission.PermissionKeys;
import kr.meeor.nickname.common.text.NicknameAnimationMode;
import kr.meeor.nickname.common.text.NicknameColorMode;
import kr.meeor.nickname.common.text.NicknameRawText;
import kr.meeor.nickname.common.text.CommandLineTokenizer;
import kr.meeor.nickname.server.config.MessageConfig;
import kr.meeor.nickname.server.extension.npc.NicknameNpcService;
import kr.meeor.nickname.server.profile.NicknameResolveResult;
import kr.meeor.nickname.server.service.MojangProfileResolver;
import kr.meeor.nickname.server.service.NicknameApplicationService;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

public final class NickCommand implements CommandExecutor, TabCompleter {
    private static final List<String> ENGLISH_COLOR_ACTIONS = List.of("none", "static", "gradient");
    private static final List<String> KOREAN_COLOR_ACTIONS = List.of("없음", "정적", "그라데이션");
    private static final List<String> ENGLISH_COLOR_VALUES = List.of("white", "black", "gray", "red", "green", "blue", "yellow", "aqua", "purple", "pink", "#FFFFFF");
    private static final List<String> KOREAN_COLOR_VALUES = List.of("흰색", "검정", "회색", "빨강", "초록", "파랑", "노랑", "하늘색", "보라", "분홍", "#FFFFFF");
    private static final List<String> ENGLISH_MODE_VALUES = List.of("none", "static", "gradient", "rainbow", "animated_gradient");
    private static final List<String> KOREAN_MODE_VALUES = List.of("없음", "정적", "그라데이션", "무지개", "움직이는그라데이션");
    private static final List<String> LINE_SELECTOR_VALUES = List.of("all", "1", "2", "1,2", "1..2", "1..3");
    private static final Map<String, Integer> COLOR_VALUES = Map.ofEntries(
            Map.entry("white", 0xFFFFFF),
            Map.entry("흰색", 0xFFFFFF),
            Map.entry("black", 0x000000),
            Map.entry("검정", 0x000000),
            Map.entry("gray", 0xAAAAAA),
            Map.entry("grey", 0xAAAAAA),
            Map.entry("회색", 0xAAAAAA),
            Map.entry("red", 0xFF5555),
            Map.entry("빨강", 0xFF5555),
            Map.entry("green", 0x55FF55),
            Map.entry("초록", 0x55FF55),
            Map.entry("blue", 0x5555FF),
            Map.entry("파랑", 0x5555FF),
            Map.entry("yellow", 0xFFFF55),
            Map.entry("노랑", 0xFFFF55),
            Map.entry("aqua", 0x55FFFF),
            Map.entry("cyan", 0x55FFFF),
            Map.entry("하늘색", 0x55FFFF),
            Map.entry("purple", 0xAA55FF),
            Map.entry("보라", 0xAA55FF),
            Map.entry("pink", 0xFF55FF),
            Map.entry("분홍", 0xFF55FF)
    );
    private volatile MessageConfig messages;
    private final NicknameApplicationService nicknames;
    private final NicknameNpcService npcService;
    private final MojangProfileResolver mojangProfiles;
    private final ReloadHandler reloadHandler;
    private final LegacyComponentSerializer legacy = LegacyComponentSerializer.legacyAmpersand();

    public NickCommand(MessageConfig messages, NicknameApplicationService nicknames, NicknameNpcService npcService, MojangProfileResolver mojangProfiles, ReloadHandler reloadHandler) {
        this.messages = messages;
        this.nicknames = nicknames;
        this.npcService = npcService;
        this.mojangProfiles = mojangProfiles;
        this.reloadHandler = reloadHandler;
    }

    @Override
    public boolean onCommand(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        boolean korean = isKoreanLabel(label);
        CommandLineTokenizer.Result parsed = CommandLineTokenizer.tokenize(args);
        if (!parsed.valid()) {
            send(sender, korean
                    ? "큰따옴표가 닫히지 않았습니다. 공백이 포함된 값은 큰따옴표로 감싸주세요. 예: /닉 설정 \"미오르 공주\""
                    : "The closing quote is missing. Wrap values containing spaces in quotes. Example: /nick set \"Meeor Princess\"");
            return true;
        }
        args = parsed.tokens().toArray(String[]::new);
        if (!(sender instanceof Player player)) {
            handleConsole(sender, args, korean);
            return true;
        }

        if (korean) {
            handleKorean(player, args);
        } else {
            handleEnglish(player, args);
        }
        return true;
    }

    private void handleConsole(CommandSender sender, String[] args, boolean korean) {
        if (args.length < 1) {
            send(sender, consoleUsage(korean));
            return;
        }

        String command = args[0].toLowerCase(Locale.ROOT);
        if ((korean && "리로드".equals(args[0])) || (!korean && "reload".equals(command))) {
            reload(sender, args, korean);
            return;
        }
        if (handleModernConsole(sender, args, korean)) {
            return;
        }
        if ((korean && "리셋".equals(args[0])) || (!korean && "reset".equals(command))) {
            if (!require(sender, PermissionKeys.ADMIN) || args.length != 2) {
                send(sender, usageFor(korean, args[0]));
                return;
            }
            resolveCommandTarget(sender, args[1], target ->
                    apply(sender, nicknames.resetNickname(target.ownerUuid(), target.name()), success(sender, target, messages.nicknameReset())));
            return;
        }
        if ((korean && "확인".equals(args[0])) || (!korean && ("lookup".equals(command) || "check".equals(command)))) {
            if (!require(sender, PermissionKeys.ADMIN) || args.length < 2 || joinArgs(args, 1).isBlank()) {
                send(sender, usageFor(korean, args[0]));
                return;
            }
            lookup(sender, joinArgs(args, 1));
            return;
        }
        if ((korean && ("NPC".equals(args[0]) || "npc".equals(args[0]))) || (!korean && "npc".equals(command))) {
            boolean remove = args.length == 2 && (korean ? "제거".equals(args[1]) : "remove".equalsIgnoreCase(args[1]));
            if (!require(sender, PermissionKeys.ADMIN) || !remove) {
                send(sender, consoleUsage(korean));
                return;
            }
            npcService.remove(sender);
            return;
        }
        send(sender, consoleUsage(korean));
    }

    private boolean handleModernConsole(CommandSender sender, String[] args, boolean korean) {
        String root = args[0].toLowerCase(Locale.ROOT);
        if ((korean && "설정".equals(args[0])) || (!korean && "set".equals(root))) {
            if (!require(sender, PermissionKeys.ADMIN) || args.length < 3) {
                send(sender, usageFor(korean, args[0]));
                return true;
            }
            resolveCommandTarget(sender, args[1], target -> {
                String value = joinArgs(args, 2);
                apply(sender, nicknames.setNickname(target.ownerUuid(), target.name(), value), success(sender, target, messages.nicknameSet(), "{value}", value));
            });
            return true;
        }
        if ((korean && "칭호".equals(args[0])) || (!korean && "prefix".equals(root))) {
            handleStructuredText(sender, args, korean, true);
            return true;
        }
        if ((korean && "상태".equals(args[0])) || (!korean && "status".equals(root))) {
            handleStructuredText(sender, args, korean, false);
            return true;
        }
        if ((korean && ("표시".equals(args[0]) || "visible".equalsIgnoreCase(args[0]))) || (!korean && "visible".equals(root))) {
            handleVisibility(sender, args, korean, false);
            return true;
        }
        if ((korean && ("칭호표시".equals(args[0]) || "title-visible".equalsIgnoreCase(args[0]))) || (!korean && "title-visible".equals(root))) {
            handleVisibility(sender, args, korean, true);
            return true;
        }
        if (isColorCommand(korean, args[0])) {
            handleColorCommand(sender, args, korean);
            return true;
        }
        if ("nickmode".equals(root) || "닉모드".equals(args[0])) {
            handleModeCommand(sender, args, korean, false);
            return true;
        }
        if ("prefixmode".equals(root) || "칭호모드".equals(args[0])) {
            handleModeCommand(sender, args, korean, true);
            return true;
        }
        return false;
    }

    private void handleKorean(Player player, String[] args) {
        if (args.length < 1) {
            send(player, messages.usageKorean());
            return;
        }

        switch (args[0]) {
            case "설정" -> {
                if (!require(player, PermissionKeys.ADMIN) || args.length < 2) {
                    send(player, usageFor(true, args[0]));
                    return;
                }
                if (args.length == 2) {
                    String value = args[1];
                    apply(player, nicknames.setNickname(player, value), success(player, selfTarget(player), messages.nicknameSet(), "{value}", value));
                    return;
                }
                resolveCommandTarget(player, args[1], target -> {
                    String value = joinArgs(args, 2);
                    apply(player, nicknames.setNickname(target.ownerUuid(), target.name(), value), success(player, target, messages.nicknameSet(), "{value}", value));
                });
            }
            case "리셋" -> {
                if (!require(player, PermissionKeys.ADMIN)) {
                    return;
                }
                if (args.length == 1) {
                    apply(player, nicknames.resetNickname(player), success(player, selfTarget(player), messages.nicknameReset()));
                    return;
                }
                if (args.length == 2) {
                    resolveCommandTarget(player, args[1], target ->
                            apply(player, nicknames.resetNickname(target.ownerUuid(), target.name()), success(player, target, messages.nicknameReset())));
                    return;
                }
                if (args.length != 1) {
                    send(player, usageFor(true, args[0]));
                    return;
                }
            }
            case "칭호" -> {
                if (!require(player, PermissionKeys.ADMIN)) {
                    return;
                }
                if (args.length >= 2 && ("설정".equals(args[1]) || "set".equalsIgnoreCase(args[1]))) {
                    handleStructuredText(player, args, true, true);
                    return;
                }
                if (args.length >= 2 && ("리셋".equals(args[1]) || "reset".equalsIgnoreCase(args[1]))) {
                    if (args.length == 2) {
                        apply(player, nicknames.resetPrefix(player), success(player, selfTarget(player), messages.prefixReset()));
                    } else if (args.length == 3) {
                        resolveCommandTarget(player, args[2], target ->
                                apply(player, nicknames.resetPrefix(target.ownerUuid(), target.name()), success(player, target, messages.prefixReset())));
                    } else {
                        send(player, usageFor(true, args[0]));
                    }
                    return;
                }
                if (!requireValue(player, args, usageFor(true, args[0]))) {
                    return;
                }
                String value = joinArgs(args, 1);
                apply(player, nicknames.setPrefix(player, value), success(player, selfTarget(player), messages.prefixSet(), "{value}", value));
            }
            case "상태" -> {
                if (!require(player, PermissionKeys.ADMIN)) {
                    return;
                }
                if (args.length >= 2 && ("설정".equals(args[1]) || "set".equalsIgnoreCase(args[1]))) {
                    handleStructuredText(player, args, true, false);
                    return;
                }
                if (args.length >= 2 && ("리셋".equals(args[1]) || "reset".equalsIgnoreCase(args[1]))) {
                    if (args.length == 2) {
                        apply(player, nicknames.resetStatus(player), success(player, selfTarget(player), messages.statusReset()));
                    } else if (args.length == 3) {
                        resolveCommandTarget(player, args[2], target ->
                                apply(player, nicknames.resetStatus(target.ownerUuid(), target.name()), success(player, target, messages.statusReset())));
                    } else {
                        send(player, usageFor(true, args[0]));
                    }
                    return;
                }
                if (!requireValue(player, args, usageFor(true, args[0]))) {
                    return;
                }
                String value = joinArgs(args, 1);
                apply(player, nicknames.setStatus(player, value), success(player, selfTarget(player), messages.statusSet(), "{value}", value));
            }
            case "색상" -> handleColorKorean(player, args);
            case "닉모드", "nickmode" -> handleModeCommand(player, args, true, false);
            case "칭호모드", "prefixmode" -> handleModeCommand(player, args, true, true);
            case "표시", "visible" -> handleVisibility(player, args, true, false);
            case "칭호표시", "title-visible" -> handleVisibility(player, args, true, true);
            case "확인" -> {
                if (!require(player, PermissionKeys.ADMIN) || !requireValue(player, args, usageFor(true, args[0]))) {
                    return;
                }
                lookup(player, joinArgs(args, 1));
            }
            case "NPC", "npc" -> handleNpcKorean(player, args);
            case "리로드" -> reload(player, args, true);
            default -> send(player, messages.usageKorean());
        }
    }

    private void handleEnglish(Player player, String[] args) {
        if (args.length < 1) {
            send(player, messages.usageEnglish());
            return;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "set" -> {
                if (!require(player, PermissionKeys.ADMIN) || args.length < 2) {
                    send(player, usageFor(false, args[0]));
                    return;
                }
                if (args.length == 2) {
                    String value = args[1];
                    apply(player, nicknames.setNickname(player, value), success(player, selfTarget(player), messages.nicknameSet(), "{value}", value));
                    return;
                }
                resolveCommandTarget(player, args[1], target -> {
                    String value = joinArgs(args, 2);
                    apply(player, nicknames.setNickname(target.ownerUuid(), target.name(), value), success(player, target, messages.nicknameSet(), "{value}", value));
                });
            }
            case "reset" -> {
                if (!require(player, PermissionKeys.ADMIN)) {
                    return;
                }
                if (args.length == 1) {
                    apply(player, nicknames.resetNickname(player), success(player, selfTarget(player), messages.nicknameReset()));
                    return;
                }
                if (args.length == 2) {
                    resolveCommandTarget(player, args[1], target ->
                            apply(player, nicknames.resetNickname(target.ownerUuid(), target.name()), success(player, target, messages.nicknameReset())));
                    return;
                }
                if (args.length != 1) {
                    send(player, usageFor(false, args[0]));
                    return;
                }
            }
            case "prefix" -> {
                if (!require(player, PermissionKeys.ADMIN)) {
                    return;
                }
                if (args.length >= 2 && "set".equalsIgnoreCase(args[1])) {
                    handleStructuredText(player, args, false, true);
                    return;
                }
                if (args.length >= 2 && "reset".equalsIgnoreCase(args[1])) {
                    if (args.length == 2) {
                        apply(player, nicknames.resetPrefix(player), success(player, selfTarget(player), messages.prefixReset()));
                    } else if (args.length == 3) {
                        resolveCommandTarget(player, args[2], target ->
                                apply(player, nicknames.resetPrefix(target.ownerUuid(), target.name()), success(player, target, messages.prefixReset())));
                    } else {
                        send(player, usageFor(false, args[0]));
                    }
                    return;
                }
                if (!requireValue(player, args, usageFor(false, args[0]))) {
                    return;
                }
                String value = joinArgs(args, 1);
                apply(player, nicknames.setPrefix(player, value), success(player, selfTarget(player), messages.prefixSet(), "{value}", value));
            }
            case "status" -> {
                if (!require(player, PermissionKeys.ADMIN)) {
                    return;
                }
                if (args.length >= 2 && "set".equalsIgnoreCase(args[1])) {
                    handleStructuredText(player, args, false, false);
                    return;
                }
                if (args.length >= 2 && "reset".equalsIgnoreCase(args[1])) {
                    if (args.length == 2) {
                        apply(player, nicknames.resetStatus(player), success(player, selfTarget(player), messages.statusReset()));
                    } else if (args.length == 3) {
                        resolveCommandTarget(player, args[2], target ->
                                apply(player, nicknames.resetStatus(target.ownerUuid(), target.name()), success(player, target, messages.statusReset())));
                    } else {
                        send(player, usageFor(false, args[0]));
                    }
                    return;
                }
                if (!requireValue(player, args, usageFor(false, args[0]))) {
                    return;
                }
                String value = joinArgs(args, 1);
                apply(player, nicknames.setStatus(player, value), success(player, selfTarget(player), messages.statusSet(), "{value}", value));
            }
            case "color" -> handleColorEnglish(player, args);
            case "nickmode" -> handleModeCommand(player, args, false, false);
            case "prefixmode" -> handleModeCommand(player, args, false, true);
            case "visible" -> handleVisibility(player, args, false, false);
            case "title-visible" -> handleVisibility(player, args, false, true);
            case "lookup", "check" -> {
                if (!require(player, PermissionKeys.ADMIN) || !requireValue(player, args, usageFor(false, args[0]))) {
                    return;
                }
                lookup(player, joinArgs(args, 1));
            }
            case "npc" -> handleNpcEnglish(player, args);
            case "reload" -> reload(player, args, false);
            default -> send(player, messages.usageEnglish());
        }
    }

    private void handleNpcKorean(Player player, String[] args) {
        if (!require(player, PermissionKeys.ADMIN) || args.length < 2 || args.length > 3) {
            send(player, usageFor(true, "NPC"));
            return;
        }
        switch (args[1]) {
            case "소환" -> npcService.spawnAt(player, args.length == 3 ? args[2] : null);
            case "제거" -> {
                if (args.length != 2) {
                    send(player, usageFor(true, "NPC"));
                    return;
                }
                npcService.remove(player);
            }
            default -> send(player, usageFor(true, "NPC"));
        }
    }

    private void handleColorKorean(Player player, String[] args) {
        handleColorCommand(player, args, true);
    }

    private void handleModeCommand(CommandSender player, String[] args, boolean korean, boolean prefixMode) {
        String commandName = args.length == 0 ? (prefixMode ? "prefixmode" : "nickmode") : args[0];
        if (!require(player, PermissionKeys.ADMIN) || args.length < 2) {
            send(player, usageFor(korean, commandName));
            return;
        }
        if (parseMode(args[1]) != null) {
            if (!(player instanceof Player self)) {
                send(player, consoleUsage(korean));
                return;
            }
            applyMode(player, selfTarget(self), args, korean, prefixMode, 1, usageFor(korean, commandName));
            return;
        }
        resolveCommandTarget(player, args[1], target ->
                applyMode(player, target, args, korean, prefixMode, 2, usageFor(korean, commandName)));
    }

    private void applyMode(CommandSender player, CommandTarget target, String[] args, boolean korean, boolean prefixMode, int modeIndex, String usage) {
        if (args.length < modeIndex + 1 || args.length > modeIndex + 2) {
            send(player, usage);
            return;
        }
        ModeSelection mode = parseMode(args[modeIndex]);
        if (mode == null) {
            send(player, messages.validationFailed().replace("{reason}", "nickname.invalid_mode"));
            return;
        }
        String selector = args.length == modeIndex + 2 ? args[modeIndex + 1] : "all";
        if (!validLineSelector(selector)) {
            send(player, messages.validationFailed().replace("{reason}", "nickname.invalid_line_selector"));
            return;
        }
        NicknameApplicationService.Result result = prefixMode
                ? nicknames.setPrefixMode(target.ownerUuid(), target.name(), mode.colorMode(), mode.animationMode(), selector)
                : nicknames.setNicknameMode(target.ownerUuid(), target.name(), mode.colorMode(), mode.animationMode(), selector);
        String message = success(player, target, messages.displayModeSet())
                .replace("{segment}", prefixMode ? "칭호" : "닉네임")
                .replace("{mode}", args[modeIndex])
                .replace("{lines}", selector);
        apply(player, result, message);
    }

    private void handleNpcEnglish(Player player, String[] args) {
        if (!require(player, PermissionKeys.ADMIN) || args.length < 2 || args.length > 3) {
            send(player, usageFor(false, "npc"));
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "spawn" -> npcService.spawnAt(player, args.length == 3 ? args[2] : null);
            case "remove" -> {
                if (args.length != 2) {
                    send(player, usageFor(false, "npc"));
                    return;
                }
                npcService.remove(player);
            }
            default -> send(player, usageFor(false, "npc"));
        }
    }

    private void handleColorEnglish(Player player, String[] args) {
        handleColorCommand(player, args, false);
    }

    private void handleColorCommand(CommandSender sender, String[] args, boolean korean) {
        if (!require(sender, PermissionKeys.ADMIN) || args.length < 2) {
            send(sender, usageFor(korean, korean ? "색상" : "color"));
            return;
        }
        if (parseColorTarget(args[1]) != null) {
            if (!(sender instanceof Player self)) {
                send(sender, consoleUsage(korean));
                return;
            }
            handleColor(sender, selfTarget(self), args, korean, 1);
            return;
        }
        resolveCommandTarget(sender, args[1], target -> handleColor(sender, target, args, korean, 2));
    }

    private void handleColor(CommandSender player, CommandTarget target, String[] args, boolean korean, int actionIndex) {
        String usage = usageFor(korean, korean ? "색상" : "color");
        if (!require(player, PermissionKeys.ADMIN) || args.length <= actionIndex) {
            send(player, usage);
            return;
        }

        ColorTarget colorTarget = parseColorTarget(args[actionIndex]);
        if (colorTarget == null) {
            send(player, usage);
            return;
        }
        actionIndex++;
        if (args.length <= actionIndex) {
            send(player, usage);
            return;
        }

        String action = args[actionIndex].toLowerCase(Locale.ROOT);
        if ("static".equals(action) || "정적".equals(action) || "set".equals(action) || "설정".equals(action)) {
            actionIndex++;
            if (args.length != actionIndex + 1) {
                send(player, usage);
                return;
            }
            Integer rgb = parseColorValue(args[actionIndex]);
            if (rgb == null) {
                send(player, messages.validationFailed().replace("{reason}", "nickname.invalid_color"));
                return;
            }
            String message = colorMessage(player, target, colorTarget, messages.colorStaticSet(), args[actionIndex]);
            apply(player, nicknames.setStaticColor(target.ownerUuid(), target.name(), rgb, colorTarget == ColorTarget.PREFIX), message);
            return;
        } else if ("gradient".equals(action) || "그라데이션".equals(action)) {
            handleGradientColor(player, target, colorTarget, args, usage, actionIndex + 1);
            return;
        }
        if (args.length != actionIndex + 1) {
            send(player, usage);
            return;
        }
        if ("none".equals(action) || "off".equals(action) || "없음".equals(action)) {
            apply(player, nicknames.clearColorMode(target.ownerUuid(), target.name(), colorTarget == ColorTarget.PREFIX), colorMessage(player, target, colorTarget, messages.colorReset(), ""));
            return;
        }
        send(player, usage);
    }

    private void handleGradientColor(CommandSender player, CommandTarget target, ColorTarget colorTarget, String[] args, String usage, int colorStartIndex) {
        if (args.length - colorStartIndex < 2 || args.length - colorStartIndex > 8) {
            send(player, usage);
            return;
        }
        List<Integer> colors = new ArrayList<>();
        for (int i = colorStartIndex; i < args.length; i++) {
            Integer rgb = parseColorValue(args[i]);
            if (rgb == null) {
                send(player, messages.validationFailed().replace("{reason}", "nickname.invalid_color"));
                return;
            }
            colors.add(rgb);
        }
        String values = String.join(", ", java.util.Arrays.copyOfRange(args, colorStartIndex, args.length));
        apply(player, nicknames.setGradientColors(target.ownerUuid(), target.name(), colors, colorTarget == ColorTarget.PREFIX), colorMessage(player, target, colorTarget, messages.colorGradientSet(), values));
    }

    private void handleStructuredText(CommandSender sender, String[] args, boolean korean, boolean prefix) {
        String usage = usageFor(korean, args[0]);
        if (!require(sender, PermissionKeys.ADMIN) || args.length < 2) {
            send(sender, usage);
            return;
        }
        boolean set = "set".equalsIgnoreCase(args[1]) || "설정".equals(args[1]);
        boolean reset = "reset".equalsIgnoreCase(args[1]) || "리셋".equals(args[1]);
        if (!set && !reset) {
            send(sender, usage);
            return;
        }

        if (set) {
            if (args.length == 3 && sender instanceof Player self) {
                String value = args[2];
                NicknameApplicationService.Result result = prefix ? nicknames.setPrefix(self, value) : nicknames.setStatus(self, value);
                apply(sender, result, success(sender, selfTarget(self), prefix ? messages.prefixSet() : messages.statusSet(), "{value}", value));
                return;
            }
            if (args.length >= 4) {
                resolveCommandTarget(sender, args[2], target -> {
                    String value = joinArgs(args, 3);
                    NicknameApplicationService.Result result = prefix
                            ? nicknames.setPrefix(target.ownerUuid(), target.name(), value)
                            : nicknames.setStatus(target.ownerUuid(), target.name(), value);
                    apply(sender, result, success(sender, target, prefix ? messages.prefixSet() : messages.statusSet(), "{value}", value));
                });
                return;
            }
            send(sender, sender instanceof Player ? usage : consoleUsage(korean));
            return;
        }

        if (args.length == 2 && sender instanceof Player self) {
            NicknameApplicationService.Result result = prefix ? nicknames.resetPrefix(self) : nicknames.resetStatus(self);
            apply(sender, result, success(sender, selfTarget(self), prefix ? messages.prefixReset() : messages.statusReset()));
            return;
        }
        if (args.length == 3) {
            resolveCommandTarget(sender, args[2], target -> {
                NicknameApplicationService.Result result = prefix
                        ? nicknames.resetPrefix(target.ownerUuid(), target.name())
                        : nicknames.resetStatus(target.ownerUuid(), target.name());
                apply(sender, result, success(sender, target, prefix ? messages.prefixReset() : messages.statusReset()));
            });
            return;
        }
        send(sender, sender instanceof Player ? usage : consoleUsage(korean));
    }

    private void handleVisibility(CommandSender sender, String[] args, boolean korean, boolean title) {
        String usage = usageFor(korean, title ? (korean ? "칭호표시" : "title-visible") : (korean ? "표시" : "visible"));
        if (!require(sender, PermissionKeys.ADMIN) || args.length < 2 || args.length > 3) {
            send(sender, usage);
            return;
        }

        String targetInput;
        String actionInput;
        if (args.length == 2) {
            if (!(sender instanceof Player self)) {
                send(sender, consoleUsage(korean));
                return;
            }
            targetInput = self.getName();
            actionInput = args[1];
        } else {
            targetInput = args[1];
            actionInput = args[2];
        }
        NicknameApplicationService.VisibilityAction action = parseVisibilityAction(actionInput);
        if (action == null) {
            send(sender, usage);
            return;
        }

        if (isAllSelector(targetInput)) {
            int changed = 0;
            boolean lastState = action != NicknameApplicationService.VisibilityAction.OFF;
            for (Player targetPlayer : Bukkit.getOnlinePlayers()) {
                NicknameApplicationService.VisibilityResult result = title
                        ? nicknames.setTitleVisible(targetPlayer.getUniqueId(), targetPlayer.getName(), action)
                        : nicknames.setNicknameVisible(targetPlayer.getUniqueId(), targetPlayer.getName(), action);
                if (result.success()) {
                    changed++;
                    lastState = result.enabled();
                }
            }
            send(sender, (title ? "칭호 표시 " : "닉네임 표시 ") + (action == NicknameApplicationService.VisibilityAction.TOGGLE ? "TOGGLE" : (lastState ? "ON" : "OFF")) + "를 " + changed + "명에게 적용했습니다.");
            return;
        }

        resolveCommandTarget(sender, targetInput, target -> {
            NicknameApplicationService.VisibilityResult result = title
                    ? nicknames.setTitleVisible(target.ownerUuid(), target.name(), action)
                    : nicknames.setNicknameVisible(target.ownerUuid(), target.name(), action);
            if (!result.success()) {
                apply(sender, NicknameApplicationService.Result.failure(result.key()), "");
                return;
            }
            send(sender, success(sender, target, "{subject}" + (title ? "칭호 표시" : "닉네임 표시") + "를 " + (result.enabled() ? "ON" : "OFF") + "으로 변경했습니다."));
        });
    }

    private static NicknameApplicationService.VisibilityAction parseVisibilityAction(String raw) {
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "on", "켜기", "표시" -> NicknameApplicationService.VisibilityAction.ON;
            case "off", "끄기", "숨김" -> NicknameApplicationService.VisibilityAction.OFF;
            case "toggle", "전환" -> NicknameApplicationService.VisibilityAction.TOGGLE;
            default -> null;
        };
    }

    private static boolean isAllSelector(String raw) {
        return "*".equals(raw) || "@a".equalsIgnoreCase(raw) || "all".equalsIgnoreCase(raw) || "전체".equals(raw);
    }

    private void lookup(CommandSender player, String query) {
        NicknameApplicationService.LookupResult result = nicknames.lookup(query);
        if (result.status() == NicknameResolveResult.Status.NOT_FOUND) {
            send(player, "해당 닉네임 또는 원래 닉을 찾지 못했습니다.");
            return;
        }
        if (result.status() == NicknameResolveResult.Status.AMBIGUOUS) {
            send(player, "여러 플레이어가 매칭됩니다. 더 정확히 입력해주세요.");
            return;
        }

        NicknameApplicationService.LookupPlayer target = result.matches().get(0);
        String nickname = target.nicknameRaw() == null || target.nicknameRaw().isBlank()
                ? "(설정 없음)"
                : NicknameRawText.visibleText(target.nicknameRaw());
        send(player, target.minecraftName() + "님의 원래 닉네임은 " + target.minecraftName() + ", 현재 닉네임은 " + nickname + "입니다.");
    }

    private void reload(CommandSender sender, String[] args, boolean korean) {
        if (!require(sender, PermissionKeys.RELOAD) || args.length != 1) {
            send(sender, usageFor(korean, korean ? "리로드" : "reload"));
            return;
        }
        try {
            this.messages = reloadHandler.reload();
            send(sender, "설정, 메시지, 플레이어 데이터를 다시 불러오고 온라인 플레이어 표시를 갱신했습니다.");
        } catch (RuntimeException exception) {
            send(sender, "설정을 다시 불러오지 못했습니다. 서버 로그를 확인해주세요.");
        }
    }

    private boolean require(CommandSender player, String permission) {
        if (player.hasPermission(permission)) {
            return true;
        }
        send(player, messages.noPermission());
        return false;
    }

    private boolean requireValue(Player player, String[] args, String usage) {
        if (args.length >= 2 && !joinArgs(args, 1).isBlank()) {
            return true;
        }
        send(player, usage);
        return false;
    }

    private boolean requireExactArgs(Player player, String[] args, int expectedLength, String usage) {
        if (args.length == expectedLength && !args[expectedLength - 1].isBlank()) {
            return true;
        }
        send(player, usage);
        return false;
    }

    private void apply(CommandSender player, NicknameApplicationService.Result result, String successMessage) {
        if (result.success()) {
            send(player, successMessage);
            return;
        }
        if ("nickname.save_failed".equals(result.key())) {
            send(player, messages.saveFailed());
            return;
        }
        if ("nickname.duplicate_nickname".equals(result.key())) {
            send(player, messages.duplicateNickname());
            return;
        }
        if ("nickname.duplicate_minecraft_name".equals(result.key())) {
            send(player, messages.duplicateMinecraftName());
            return;
        }
        if (result.key() != null && result.key().startsWith("nickname.line_missing.")) {
            send(player, result.key().substring("nickname.line_missing.".length()) + "번라인이 없습니다.");
            return;
        }
        send(player, messages.validationFailed().replace("{reason}", result.key()));
    }

    private static CommandTarget selfTarget(Player player) {
        return new CommandTarget(player.getUniqueId(), player.getName());
    }

    private static String success(CommandSender actor, CommandTarget target, String template) {
        boolean self = actor instanceof Player player && player.getUniqueId().equals(target.ownerUuid());
        String subject = self ? "" : target.name() + "님의 ";
        return template.replace("{subject}", subject);
    }

    private static String success(CommandSender actor, CommandTarget target, String template, String placeholder, String value) {
        return success(actor, target, template).replace(placeholder, NicknameRawText.flattenNewlines(value));
    }

    private static String colorMessage(CommandSender actor, CommandTarget target, ColorTarget colorTarget, String template, String value) {
        return success(actor, target, template)
                .replace("{segment}", colorTarget == ColorTarget.PREFIX ? "칭호" : "닉네임")
                .replace("{value}", value);
    }

    private static boolean isKoreanLabel(String label) {
        return "닉".equals(label);
    }

    private static String consoleUsage(boolean korean) {
        return korean
                ? "콘솔 사용법:\n/닉 설정 <플레이어> <닉네임>\n/닉 리셋 <플레이어>\n/닉 칭호 <설정|리셋> <플레이어> [값]\n/닉 상태 <설정|리셋> <플레이어> [값]\n/닉 표시 <플레이어|전체> <on|off|toggle>\n/닉 칭호표시 <플레이어|전체> <on|off|toggle>\n/닉 확인 <닉네임>\n/닉 NPC 제거\n/닉 리로드"
                : "Console usage:\n/nick set <player> <nickname>\n/nick reset <player>\n/nick prefix <set|reset> <player> [value]\n/nick status <set|reset> <player> [value]\n/nick visible <player|all> <on|off|toggle>\n/nick title-visible <player|all> <on|off|toggle>\n/nick lookup <nickname>\n/nick npc remove\n/nick reload";
    }

    private static String joinArgs(String[] args, int startIndex) {
        StringBuilder joined = new StringBuilder();
        for (int i = startIndex; i < args.length; i++) {
            if (joined.length() > 0) {
                joined.append(' ');
            }
            joined.append(args[i]);
        }
        return joined.toString();
    }

    private String usageFor(boolean korean, String commandName) {
        if (commandName == null) {
            return korean ? messages.usageKorean() : messages.usageEnglish();
        }
        if (korean) {
            return switch (commandName) {
                case "설정" -> "사용법:\n/닉 설정 <닉네임>\n/닉 설정 <플레이어> <닉네임>\n공백 포함 값은 큰따옴표로 감싸세요.";
                case "리셋" -> "사용법:\n/닉 리셋\n/닉 리셋 <플레이어>";
                case "칭호" -> "사용법:\n/닉 칭호 설정 <칭호>\n/닉 칭호 설정 <플레이어> <칭호>\n/닉 칭호 리셋 [플레이어]";
                case "상태" -> "사용법:\n/닉 상태 설정 <상태>\n/닉 상태 설정 <플레이어> <상태>\n/닉 상태 리셋 [플레이어]";
                case "표시", "visible" -> "사용법:\n/닉 표시 [플레이어|*|all|전체|@a] <on|off|toggle>";
                case "칭호표시", "title-visible" -> "사용법:\n/닉 칭호표시 [플레이어|*|all|전체|@a] <on|off|toggle>";
                case "색상" -> "사용법:\n/닉 색상 <닉|칭호> 없음\n/닉 색상 <닉|칭호> 정적 <색상>\n/닉 색상 <닉|칭호> 그라데이션 <색1> <색2> [...]";
                case "닉모드", "nickmode" -> "사용법:\n/닉 닉모드 없음 [라인]\n/닉 닉모드 정적 [라인]\n/닉 닉모드 그라데이션 [라인]\n/닉 닉모드 무지개 [라인]\n/닉 닉모드 움직이는그라데이션 [라인]\n라인 예: all, 1, 1,3, 1..3";
                case "칭호모드", "prefixmode" -> "사용법:\n/닉 칭호모드 없음 [라인]\n/닉 칭호모드 정적 [라인]\n/닉 칭호모드 그라데이션 [라인]\n/닉 칭호모드 무지개 [라인]\n/닉 칭호모드 움직이는그라데이션 [라인]\n라인 예: all, 1, 1,3, 1..3";
                case "확인" -> "사용법:\n/닉 확인 <닉네임>";
                case "NPC", "npc" -> "사용법:\n/닉 NPC 소환 [플레이어]\n/닉 NPC 제거";
                case "리로드" -> "사용법:\n/닉 리로드";
                default -> messages.usageKorean();
            };
        }
        return switch (commandName.toLowerCase(Locale.ROOT)) {
            case "set" -> "Usage:\n/nick set <nickname>\n/nick set <player> <nickname>\nWrap values containing spaces in quotes.";
            case "reset" -> "Usage:\n/nick reset\n/nick reset <player>";
            case "prefix" -> "Usage:\n/nick prefix set <prefix>\n/nick prefix set <player> <prefix>\n/nick prefix reset [player]";
            case "status" -> "Usage:\n/nick status set <status>\n/nick status set <player> <status>\n/nick status reset [player]";
            case "visible" -> "Usage:\n/nick visible [player|*|all|전체|@a] <on|off|toggle>";
            case "title-visible" -> "Usage:\n/nick title-visible [player|*|all|전체|@a] <on|off|toggle>";
            case "color" -> "Usage:\n/nick color <nick|prefix> none\n/nick color <nick|prefix> static <color>\n/nick color <nick|prefix> gradient <color1> <color2> [...]";
            case "nickmode" -> "Usage:\n/nick nickmode none [lines]\n/nick nickmode static [lines]\n/nick nickmode gradient [lines]\n/nick nickmode rainbow [lines]\n/nick nickmode animated_gradient [lines]\nlines: all, 1, 1,3, 1..3";
            case "prefixmode" -> "Usage:\n/nick prefixmode none [lines]\n/nick prefixmode static [lines]\n/nick prefixmode gradient [lines]\n/nick prefixmode rainbow [lines]\n/nick prefixmode animated_gradient [lines]\nlines: all, 1, 1,3, 1..3";
            case "lookup", "check" -> "Usage:\n/nick lookup <nickname>";
            case "npc" -> "Usage:\n/nick npc spawn [player]\n/nick npc remove";
            case "reload" -> "Usage:\n/nick reload";
            default -> messages.usageEnglish();
        };
    }

    private void resolveCommandTarget(CommandSender sender, String raw, Consumer<CommandTarget> resolvedTarget) {
        Player online = Bukkit.getPlayerExact(raw);
        if (online != null) {
            resolvedTarget.accept(selfTarget(online));
            return;
        }

        NicknameApplicationService.LookupResult resolved = nicknames.lookup(raw);
        if (resolved.status() == NicknameResolveResult.Status.AMBIGUOUS) {
            send(sender, "동일한 닉네임으로 식별되는 플레이어가 여러 명입니다. Minecraft 계정명으로 대상을 지정해주세요.");
            return;
        }
        if (resolved.status() == NicknameResolveResult.Status.FOUND && !resolved.matches().isEmpty()) {
            NicknameApplicationService.LookupPlayer player = resolved.matches().get(0);
            if (player.minecraftName() != null && player.minecraftName().equalsIgnoreCase(NicknameRawText.visibleText(raw))) {
                resolveMojangTarget(sender, raw, resolvedTarget);
                return;
            }
            String name = player.minecraftName() == null || player.minecraftName().isBlank() ? raw : player.minecraftName();
            resolvedTarget.accept(new CommandTarget(player.ownerUuid(), name));
            return;
        }
        resolveMojangTarget(sender, raw, resolvedTarget);
    }

    private void resolveMojangTarget(CommandSender sender, String raw, Consumer<CommandTarget> resolvedTarget) {
        send(sender, "Mojang에 등록된 Minecraft Java Edition 계정인지 확인하고 있습니다...");
        mojangProfiles.resolve(sender, raw, result -> {
            if (result.status() == MojangProfileResolver.Status.FOUND) {
                resolvedTarget.accept(new CommandTarget(result.uniqueId(), result.name()));
                return;
            }
            if (result.status() == MojangProfileResolver.Status.UNAVAILABLE) {
                send(sender, "Mojang 계정 확인에 실패했습니다. 잠시 후 다시 시도해주세요.");
                return;
            }
            send(sender, "Mojang에 등록된 Minecraft Java Edition 플레이어를 찾지 못했습니다.");
        });
    }

    private static Integer parseColorValue(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        Integer named = COLOR_VALUES.get(normalized);
        if (named != null) {
            return named;
        }
        String hex = normalized.startsWith("#") ? normalized.substring(1) : normalized;
        if (hex.length() != 6) {
            return null;
        }
        for (int i = 0; i < hex.length(); i++) {
            if (!isHexChar(hex.charAt(i))) {
                return null;
            }
        }
        return Integer.parseInt(hex, 16);
    }

    private static ModeSelection parseMode(String raw) {
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "none", "off", "없음", "끄기" -> new ModeSelection(NicknameColorMode.NONE, NicknameAnimationMode.NONE);
            case "static", "정적", "고정" -> new ModeSelection(NicknameColorMode.STATIC, NicknameAnimationMode.NONE);
            case "gradient", "그라데이션" -> new ModeSelection(NicknameColorMode.GRADIENT, NicknameAnimationMode.NONE);
            case "rainbow", "무지개" -> new ModeSelection(NicknameColorMode.RAINBOW, NicknameAnimationMode.NONE);
            case "animated_gradient", "animated-gradient", "움직이는그라데이션" -> new ModeSelection(NicknameColorMode.GRADIENT, NicknameAnimationMode.GRADIENT_SCROLL);
            default -> null;
        };
    }

    private static ColorTarget parseColorTarget(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "nick", "nickname", "닉", "닉네임" -> ColorTarget.NICKNAME;
            case "prefix", "칭호" -> ColorTarget.PREFIX;
            default -> null;
        };
    }

    private static boolean isColorCommand(boolean korean, String command) {
        return korean ? "색상".equals(command) || "color".equalsIgnoreCase(command) : "color".equalsIgnoreCase(command);
    }

    private static boolean isModeCommand(String command) {
        return "nickmode".equalsIgnoreCase(command)
                || "prefixmode".equalsIgnoreCase(command)
                || "닉모드".equals(command)
                || "칭호모드".equals(command);
    }

    private static boolean validLineSelector(String raw) {
        if (raw == null || raw.isBlank() || "all".equalsIgnoreCase(raw)) {
            return true;
        }
        String normalized = raw.replace(" ", "");
        for (String part : normalized.split(",")) {
            if (part.isBlank()) {
                return false;
            }
            int rangeIndex = part.indexOf("..");
            if (rangeIndex > 0) {
                if (!positiveInteger(part.substring(0, rangeIndex)) || !positiveInteger(part.substring(rangeIndex + 2))) {
                    return false;
                }
                continue;
            }
            if (!positiveInteger(part)) {
                return false;
            }
        }
        return true;
    }

    private static boolean positiveInteger(String raw) {
        try {
            return Integer.parseInt(raw) > 0;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private void send(CommandSender sender, String message) {
        sender.sendMessage(legacy.deserialize(messages.prefix() + message));
    }

    @Override
    public @Nullable List<String> onTabComplete(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        boolean korean = isKoreanLabel(label);
        if (args.length == 0) {
            return rootCompletions(korean);
        }
        if (args.length == 1) {
            return filter(args[0], rootCompletions(korean));
        }
        if (((korean && "설정".equals(args[0])) || (!korean && "set".equalsIgnoreCase(args[0])))
                && args.length >= 2
                && args[1].startsWith("\"")
                && !joinArgs(args, 1).endsWith("\"")) {
            return filter(joinArgs(args, 1), onlineTargetSuggestions());
        }
        return completeSelf(korean, args);
    }

    private List<String> completeSelf(boolean korean, String[] args) {
        if (args.length == 2) {
            if ((korean && "설정".equals(args[0])) || (!korean && "set".equalsIgnoreCase(args[0]))) {
                return filter(args[1], onlineTargetSuggestions());
            }
            if (korean && "확인".equals(args[0])) {
                return nicknames.completeLookupCandidates(args[1], 20);
            }
            if (!korean && ("lookup".equalsIgnoreCase(args[0]) || "check".equalsIgnoreCase(args[0]))) {
                return nicknames.completeLookupCandidates(args[1], 20);
            }
            if ((korean && "리셋".equals(args[0])) || (!korean && "reset".equalsIgnoreCase(args[0]))) {
                return filter(args[1], onlineTargetSuggestions());
            }
            if ((korean && ("NPC".equals(args[0]) || "npc".equals(args[0]))) || (!korean && "npc".equalsIgnoreCase(args[0]))) {
                return filter(args[1], korean ? List.of("소환", "제거") : List.of("spawn", "remove"));
            }
            if ((korean && ("칭호".equals(args[0]) || "상태".equals(args[0]))) || (!korean && ("prefix".equalsIgnoreCase(args[0]) || "status".equalsIgnoreCase(args[0])))) {
                return filter(args[1], korean ? List.of("설정", "리셋") : List.of("set", "reset"));
            }
            if (isVisibilityCommand(args[0])) {
                List<String> values = new ArrayList<>(korean ? List.of("on", "off", "toggle") : List.of("on", "off", "toggle"));
                values.addAll(List.of("*", "all", "전체", "@a"));
                values.addAll(onlineTargetSuggestions());
                return filter(args[1], values.stream().distinct().toList());
            }
            if (isColorCommand(korean, args[0])) {
                List<String> values = new ArrayList<>(korean ? List.of("닉", "칭호") : List.of("nick", "prefix"));
                values.addAll(onlineTargetSuggestions());
                return filter(args[1], values.stream().distinct().toList());
            }
            if (isModeCommand(args[0])) {
                List<String> values = new ArrayList<>(korean ? KOREAN_MODE_VALUES : ENGLISH_MODE_VALUES);
                values.addAll(onlineTargetSuggestions());
                return filter(args[1], values.stream().distinct().toList());
            }
        }
        if (args.length == 3 && isVisibilityCommand(args[0])) {
            return filter(args[2], List.of("on", "off", "toggle"));
        }
        if (args.length == 3 && isStructuredTextCommand(args[0]) && isSetOrReset(args[1])) {
            List<String> values = new ArrayList<>(onlineTargetSuggestions());
            if ("reset".equalsIgnoreCase(args[1]) || "리셋".equals(args[1])) {
                return filter(args[2], values);
            }
            return filter(args[2], values);
        }
        if (args.length == 3 && isModeCommand(args[0])) {
            if (parseMode(args[1]) == null) {
                return filter(args[2], korean ? KOREAN_MODE_VALUES : ENGLISH_MODE_VALUES);
            }
            return filter(args[2], LINE_SELECTOR_VALUES);
        }
        if (args.length == 4 && isModeCommand(args[0]) && parseMode(args[1]) == null) {
            return filter(args[3], LINE_SELECTOR_VALUES);
        }
        if (args.length == 3 && isNpcSpawnCommand(korean, args)) {
            return filter(args[2], onlinePlayerNames());
        }
        if (args.length >= 3 && isColorCommand(korean, args[0])) {
            if (parseColorTarget(args[1]) == null) {
                if (args.length == 3) {
                    return filter(args[2], korean ? List.of("닉", "칭호") : List.of("nick", "prefix"));
                }
                if (parseColorTarget(args[2]) == null) {
                    return List.of();
                }
                int targetActionIndex = 3;
                if (args.length == targetActionIndex + 1) {
                    return filter(args[targetActionIndex], korean ? KOREAN_COLOR_ACTIONS : ENGLISH_COLOR_ACTIONS);
                }
                String targetAction = args[targetActionIndex].toLowerCase(Locale.ROOT);
                if ("static".equals(targetAction) || "정적".equals(targetAction) || "set".equals(targetAction) || "설정".equals(targetAction)
                        || "gradient".equals(targetAction) || "그라데이션".equals(targetAction)) {
                    return colorValueSuggestions(args[args.length - 1], korean ? KOREAN_COLOR_VALUES : ENGLISH_COLOR_VALUES);
                }
                return List.of();
            }
            int actionIndex = 2;
            if (args.length == actionIndex + 1) {
                return filter(args[actionIndex], korean ? KOREAN_COLOR_ACTIONS : ENGLISH_COLOR_ACTIONS);
            }
            String action = args[actionIndex].toLowerCase(Locale.ROOT);
            if ("static".equals(action) || "정적".equals(action) || "set".equals(action) || "설정".equals(action)) {
                return colorValueSuggestions(args[args.length - 1], korean ? KOREAN_COLOR_VALUES : ENGLISH_COLOR_VALUES);
            }
            if ("gradient".equals(action) || "그라데이션".equals(action)) {
                return colorValueSuggestions(args[args.length - 1], korean ? KOREAN_COLOR_VALUES : ENGLISH_COLOR_VALUES);
            }
        }
        return List.of();
    }

    private static List<String> colorValueSuggestions(String prefix, List<String> namedValues) {
        List<String> suggestions = new ArrayList<>(filter(prefix, namedValues));
        suggestions.addAll(hexSuggestions(prefix));
        return suggestions.stream().distinct().toList();
    }

    private static List<String> hexSuggestions(String prefix) {
        String value = prefix == null ? "" : prefix.trim();
        if (value.isEmpty()) {
            List<String> suggestions = new ArrayList<>();
            suggestions.add("#");
            suggestions.add("#FFFFFF");
            for (char c : "0123456789ABCDEF".toCharArray()) {
                suggestions.add("#" + c);
            }
            return suggestions;
        }
        String hex = value.startsWith("#") ? value.substring(1) : value;
        if (hex.length() >= 6) {
            return List.of();
        }
        for (int i = 0; i < hex.length(); i++) {
            if (!isHexChar(hex.charAt(i))) {
                return List.of();
            }
        }
        List<String> suggestions = new ArrayList<>(16);
        for (char c : "0123456789ABCDEF".toCharArray()) {
            suggestions.add("#" + hex.toUpperCase(Locale.ROOT) + c);
        }
        return suggestions;
    }

    private static List<String> fallbackCompletions(boolean korean, String[] args) {
        if (args.length == 0) {
            return rootCompletions(korean);
        }
        if (args.length == 1) {
            return filter(args[0], rootCompletions(korean));
        }
        if (args.length == 2) {
            if (args[0].isBlank()) {
                return rootCompletions(korean);
            }
            if (korean) {
                return switch (args[0]) {
                    case "NPC", "npc" -> filter(args[1], List.of("소환", "제거"));
                    case "색상" -> colorValueSuggestions(args[1], KOREAN_COLOR_ACTIONS);
                    case "닉모드", "칭호모드", "nickmode", "prefixmode" -> filter(args[1], KOREAN_MODE_VALUES);
                    case "칭호", "상태" -> filter(args[1], List.of("리셋"));
                    default -> List.of();
                };
            }
            return switch (args[0].toLowerCase(Locale.ROOT)) {
                case "npc" -> filter(args[1], List.of("spawn", "remove"));
                case "color" -> colorValueSuggestions(args[1], ENGLISH_COLOR_ACTIONS);
                case "nickmode", "prefixmode" -> filter(args[1], ENGLISH_MODE_VALUES);
                case "prefix", "status" -> filter(args[1], List.of("reset"));
                default -> List.of();
            };
        }
        if (args.length == 3) {
            if (korean && ("닉모드".equals(args[0]) || "칭호모드".equals(args[0]) || "nickmode".equalsIgnoreCase(args[0]) || "prefixmode".equalsIgnoreCase(args[0]))) {
                return filter(args[2], LINE_SELECTOR_VALUES);
            }
            if (!korean && ("nickmode".equalsIgnoreCase(args[0]) || "prefixmode".equalsIgnoreCase(args[0]))) {
                return filter(args[2], LINE_SELECTOR_VALUES);
            }
            if (korean && "색상".equals(args[0]) && "설정".equals(args[1])) {
                return colorValueSuggestions(args[2], KOREAN_COLOR_VALUES);
            }
            if (korean && "색상".equals(args[0]) && ("그라데이션".equals(args[1]) || "gradient".equalsIgnoreCase(args[1]))) {
                return colorValueSuggestions(args[2], KOREAN_COLOR_VALUES);
            }
            if (!korean && "color".equalsIgnoreCase(args[0]) && "set".equalsIgnoreCase(args[1])) {
                return colorValueSuggestions(args[2], ENGLISH_COLOR_VALUES);
            }
            if (!korean && "color".equalsIgnoreCase(args[0]) && "gradient".equalsIgnoreCase(args[1])) {
                return colorValueSuggestions(args[2], ENGLISH_COLOR_VALUES);
            }
        }
        if (args.length > 3) {
            if (korean && "색상".equals(args[0]) && ("그라데이션".equals(args[1]) || "gradient".equalsIgnoreCase(args[1]))) {
                return colorValueSuggestions(args[args.length - 1], KOREAN_COLOR_VALUES);
            }
            if (!korean && "color".equalsIgnoreCase(args[0]) && "gradient".equalsIgnoreCase(args[1])) {
                return colorValueSuggestions(args[args.length - 1], ENGLISH_COLOR_VALUES);
            }
        }
        return List.of();
    }

    private static List<String> rootCompletions(boolean korean) {
        return korean
                ? List.of("설정", "리셋", "칭호", "상태", "표시", "칭호표시", "색상", "닉모드", "칭호모드", "확인", "NPC", "리로드")
                : List.of("set", "reset", "prefix", "status", "visible", "title-visible", "color", "nickmode", "prefixmode", "lookup", "check", "npc", "reload");
    }

    private static List<String> onlinePlayerNames() {
        return Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    private List<String> onlineTargetSuggestions() {
        return nicknames.completeOnlineTargets();
    }

    private static boolean isVisibilityCommand(String command) {
        return "visible".equalsIgnoreCase(command)
                || "title-visible".equalsIgnoreCase(command)
                || "표시".equals(command)
                || "칭호표시".equals(command);
    }

    private static boolean isStructuredTextCommand(String command) {
        return "prefix".equalsIgnoreCase(command)
                || "status".equalsIgnoreCase(command)
                || "칭호".equals(command)
                || "상태".equals(command);
    }

    private static boolean isSetOrReset(String value) {
        return "set".equalsIgnoreCase(value) || "reset".equalsIgnoreCase(value) || "설정".equals(value) || "리셋".equals(value);
    }

    private static boolean isNpcSpawnCommand(boolean korean, String[] args) {
        if (args.length < 2) {
            return false;
        }
        if (korean) {
            return ("NPC".equals(args[0]) || "npc".equals(args[0])) && "소환".equals(args[1]);
        }
        return "npc".equalsIgnoreCase(args[0]) && "spawn".equalsIgnoreCase(args[1]);
    }

    private static List<String> filter(String prefix, List<String> values) {
        if (prefix == null || prefix.isBlank()) {
            return values;
        }
        String lowerPrefix = prefix.toLowerCase(Locale.ROOT);
        String consonantPrefix = koreanInitials(lowerPrefix);
        List<String> matches = new ArrayList<>();
        for (String value : values) {
            String lowerValue = value.toLowerCase(Locale.ROOT);
            if (lowerValue.startsWith(lowerPrefix)
                    || lowerValue.contains(lowerPrefix)
                    || koreanInitials(lowerValue).startsWith(consonantPrefix)) {
                matches.add(value);
            }
        }
        return matches;
    }

    private static String koreanInitials(String value) {
        StringBuilder builder = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            builder.append(koreanInitial(value.charAt(i)));
        }
        return builder.toString();
    }

    private static char koreanInitial(char value) {
        if (value < '가' || value > '힣') {
            return value;
        }
        char[] initials = {
                'ㄱ', 'ㄲ', 'ㄴ', 'ㄷ', 'ㄸ', 'ㄹ', 'ㅁ', 'ㅂ', 'ㅃ', 'ㅅ',
                'ㅆ', 'ㅇ', 'ㅈ', 'ㅉ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ'
        };
        return initials[(value - '가') / 588];
    }

    private static boolean isHexChar(char value) {
        return (value >= '0' && value <= '9') || (value >= 'a' && value <= 'f') || (value >= 'A' && value <= 'F');
    }

    private record CommandTarget(java.util.UUID ownerUuid, String name) {
    }

    @FunctionalInterface
    public interface ReloadHandler {
        MessageConfig reload();
    }

    private record ModeSelection(NicknameColorMode colorMode, NicknameAnimationMode animationMode) {
    }

    private enum ColorTarget {
        NICKNAME,
        PREFIX
    }
}
