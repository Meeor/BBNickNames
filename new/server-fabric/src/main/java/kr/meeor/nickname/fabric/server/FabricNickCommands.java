package kr.meeor.nickname.fabric.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import kr.meeor.nickname.common.sync.NicknameLineMode;
import kr.meeor.nickname.common.text.CommandLineTokenizer;
import kr.meeor.nickname.common.text.DuplicateKeyNormalizer;
import kr.meeor.nickname.common.text.NicknameAnimationMode;
import kr.meeor.nickname.common.text.NicknameColorMode;
import kr.meeor.nickname.common.text.NicknameParser;
import kr.meeor.nickname.common.text.NicknameRawText;
import kr.meeor.nickname.common.text.NicknameTextPolicy;
import kr.meeor.nickname.fabric.server.FabricNickServer.TextField;
import kr.meeor.nickname.server.profile.NicknameProfile;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

final class FabricNickCommands {
    private static final List<String> VISIBILITY = List.of("on", "off", "toggle");
    private static final List<String> COLOR_TARGETS = List.of("nick", "prefix");
    private static final List<String> COLOR_ACTIONS = List.of("none", "static", "gradient");
    private static final List<String> MODE_VALUES = List.of("none", "static", "gradient", "rainbow", "animated_gradient");
    private static final List<String> LINE_VALUES = List.of("all", "1", "2", "1,2", "1..2", "1..3");
    private static final Set<String> ALL_TARGETS = Set.of("*", "@a", "all", "전체");
    private static final Map<String, Integer> COLORS = Map.ofEntries(
            Map.entry("white", 0xFFFFFF), Map.entry("흰색", 0xFFFFFF),
            Map.entry("black", 0x000000), Map.entry("검정", 0x000000),
            Map.entry("gray", 0xAAAAAA), Map.entry("grey", 0xAAAAAA), Map.entry("회색", 0xAAAAAA),
            Map.entry("red", 0xFF5555), Map.entry("빨강", 0xFF5555),
            Map.entry("green", 0x55FF55), Map.entry("초록", 0x55FF55),
            Map.entry("blue", 0x5555FF), Map.entry("파랑", 0x5555FF),
            Map.entry("yellow", 0xFFFF55), Map.entry("노랑", 0xFFFF55),
            Map.entry("aqua", 0x55FFFF), Map.entry("cyan", 0x55FFFF), Map.entry("하늘색", 0x55FFFF),
            Map.entry("purple", 0xAA55FF), Map.entry("보라", 0xAA55FF),
            Map.entry("pink", 0xFF55FF), Map.entry("분홍", 0xFF55FF)
    );
    private final FabricNickServer server;

    private FabricNickCommands(FabricNickServer server) {
        this.server = server;
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher, FabricNickServer server) {
        FabricNickCommands commands = new FabricNickCommands(server);
        dispatcher.register(commands.root("nick", false));
        dispatcher.register(commands.root("닉", true));
    }

    private LiteralArgumentBuilder<CommandSourceStack> root(String name, boolean korean) {
        var root = Commands.literal(name).requires(FabricCommandEnvironment::canManageNicknames);
        List<String> help = new ArrayList<>();
        for (Action action : Action.values()) {
            String label = korean ? action.korean : action.english;
            help.add("/" + name + " " + label + usage(action));
            root.then(subcommand(name, label, action));
        }
        root.executes(context -> feedback(context.getSource(), String.join("\n", help)));
        root.then(subcommand(name, korean ? "npc" : "check", korean ? Action.NPC : Action.LOOKUP));
        return root;
    }

    private LiteralArgumentBuilder<CommandSourceStack> subcommand(String root, String label, Action action) {
        String help = "사용법 /" + root + " " + label + usage(action);
        return Commands.literal(label)
                .executes(context -> execute(context.getSource(), action, List.of(), help))
                .then(Commands.argument("arguments", StringArgumentType.greedyString())
                        .suggests((context, builder) -> suggest(context.getSource(), action, builder))
                        .executes(context -> {
                            var parsed = CommandLineTokenizer.tokenize(new String[]{StringArgumentType.getString(context, "arguments")});
                            if (!parsed.valid()) {
                                return failure(context.getSource(), "큰따옴표를 닫아주세요.");
                            }
                            return execute(context.getSource(), action, parsed.tokens(), help);
                        }));
    }

    private int execute(CommandSourceStack source, Action action, List<String> args, String help) {
        return switch (action) {
            case SET -> setOrReset(source, TextField.NICKNAME, false, args, help);
            case RESET -> setOrReset(source, TextField.NICKNAME, true, args, help);
            case PREFIX -> structuredText(source, TextField.PREFIX, args, help);
            case STATUS -> structuredText(source, TextField.STATUS, args, help);
            case VISIBLE -> visibility(source, false, args, help);
            case TITLE_VISIBLE -> visibility(source, true, args, help);
            case COLOR -> color(source, args, help);
            case NICK_MODE -> mode(source, false, args, help);
            case PREFIX_MODE -> mode(source, true, args, help);
            case LOOKUP -> lookup(source, args, help);
            case NPC -> npc(source, args, help);
            case RELOAD -> args.isEmpty()
                    ? report(source, server.reload(source.getServer()), "닉네임 설정을 다시 불러왔습니다.")
                    : failure(source, help);
        };
    }

    private int structuredText(CommandSourceStack source, TextField field, List<String> args, String help) {
        if (args.isEmpty()) {
            return failure(source, help);
        }
        return switch (key(args.get(0))) {
            case "set", "설정" -> setOrReset(source, field, false, args.subList(1, args.size()), help);
            case "reset", "리셋" -> setOrReset(source, field, true, args.subList(1, args.size()), help);
            default -> failure(source, help);
        };
    }

    private int setOrReset(CommandSourceStack source, TextField field, boolean reset, List<String> args, String help) {
        int selfCount = reset ? 0 : 1;
        if (args.size() < selfCount || (reset && args.size() > 1)) {
            return failure(source, help);
        }
        boolean self = args.size() == selfCount;
        String raw = reset ? null : String.join(" ", args.subList(self ? 0 : 1, args.size()));
        String fieldLabel = switch (field) {
            case NICKNAME -> "닉네임";
            case PREFIX -> "칭호";
            case STATUS -> "상태";
        };
        return withTarget(source, self ? null : args.get(0), target -> report(
                source,
                server.setText(target.id(), target.name(), field, raw),
                target.name() + "님의 " + fieldLabel + (reset ? " 설정을 초기화했습니다."
                        : " 변경값을 저장했습니다. " + NicknameRawText.visibleText(raw))
        ));
    }

    private int visibility(CommandSourceStack source, boolean title, List<String> args, String help) {
        if (args.isEmpty() || args.size() > 2) {
            return failure(source, help);
        }
        Function<Boolean, Boolean> operation = switch (key(args.get(args.size() - 1))) {
            case "on", "켜기", "표시" -> old -> true;
            case "off", "끄기", "숨김" -> old -> false;
            case "toggle", "전환" -> old -> !old;
            default -> null;
        };
        if (operation == null) {
            return failure(source, help);
        }
        String input = args.size() == 2 ? args.get(0) : null;
        String label = title ? "칭호 표시" : "닉네임 표시";
        if (input != null && ALL_TARGETS.contains(key(input))) {
            var players = List.copyOf(source.getServer().getPlayerList().getPlayers());
            int completed = 0;
            for (ServerPlayer player : players) {
                Target target = Target.of(player);
                String error = updateVisibility(target, title, operation);
                if (error != null) {
                    source.sendFailure(Component.literal(target.name() + " " + error));
                } else {
                    completed++;
                }
            }
            feedback(source, label + " 설정을 " + completed + "/" + players.size() + "명에게 적용했습니다.");
            return completed;
        }
        return withTarget(source, input, target -> {
            String error = updateVisibility(target, title, operation);
            if (error != null) {
                return failure(source, error);
            }
            NicknameProfile profile = server.profiles().find(target.id());
            boolean visible = title ? profile.titleVisible() : profile.nicknameVisible();
            return feedback(source, target.name() + "님의 " + label + " 상태를 " + (visible ? "ON" : "OFF") + "으로 변경했습니다.");
        });
    }

    private String updateVisibility(Target target, boolean title, Function<Boolean, Boolean> operation) {
        return server.change(target.id(), target.name(), profile -> {
            if (title) {
                profile.setTitleVisible(operation.apply(profile.titleVisible()));
            } else {
                profile.setNicknameVisible(operation.apply(profile.nicknameVisible()));
            }
        });
    }

    private int color(CommandSourceStack source, List<String> args, String help) {
        if (args.size() < 2) {
            return failure(source, help);
        }
        int index = colorTarget(args.get(0)) == null ? 1 : 0;
        if (args.size() < index + 2) {
            return failure(source, help);
        }
        Boolean prefix = colorTarget(args.get(index));
        NicknameLineMode style = parseColorAction(args.get(index + 1));
        if (prefix == null || style == null) {
            return failure(source, help);
        }
        List<String> values = args.subList(index + 2, args.size());
        boolean countValid = switch (style.colorMode()) {
            case NONE -> values.isEmpty();
            case STATIC -> values.size() == 1;
            case GRADIENT -> values.size() >= 2 && values.size() <= 8;
            default -> false;
        };
        if (!countValid) {
            return failure(source, help);
        }
        List<Integer> palette = values.stream().map(FabricNickCommands::parseColor).toList();
        if (palette.contains(null)) {
            return failure(source, "색상 이름이나 #RRGGBB 색상을 입력해주세요.");
        }
        return withTarget(source, index == 0 ? null : args.get(0), target -> report(source,
                server.change(target.id(), target.name(), profile -> {
                    int count = lineCount(target, profile, prefix);
                    Map<Integer, NicknameLineMode> modes = new LinkedHashMap<>();
                    if (style.colorMode() != NicknameColorMode.NONE) {
                        for (int line = 1; line <= count; line++) {
                            modes.put(line, style);
                        }
                    }
                    if (prefix) {
                        profile.setPrefixColorMode(style.colorMode());
                        if (style.colorMode() == NicknameColorMode.NONE) {
                            profile.setPrefixAnimationMode(NicknameAnimationMode.NONE);
                        }
                        profile.setPrefixStyleColorRgb(style.colorMode() == NicknameColorMode.STATIC ? palette.get(0) : null);
                        profile.setPrefixStyleGradientRgb(style.colorMode() == NicknameColorMode.GRADIENT ? palette : List.of());
                        profile.setPrefixLineModes(modes);
                    } else {
                        profile.setColorMode(style.colorMode());
                        if (style.colorMode() == NicknameColorMode.NONE) {
                            profile.setAnimationMode(NicknameAnimationMode.NONE);
                        }
                        profile.setStyleColorRgb(style.colorMode() == NicknameColorMode.STATIC ? palette.get(0) : null);
                        profile.setStyleGradientRgb(style.colorMode() == NicknameColorMode.GRADIENT ? palette : List.of());
                        profile.setNicknameLineModes(modes);
                    }
                }), target.name() + "님의 " + (prefix ? "칭호" : "닉네임") + " 색상을 변경했습니다."));
    }

    private int mode(CommandSourceStack source, boolean prefix, List<String> args, String help) {
        if (args.isEmpty()) {
            return failure(source, help);
        }
        int index = parseMode(args.get(0)) == null ? 1 : 0;
        if (args.size() <= index || args.size() > index + 2) {
            return failure(source, help);
        }
        NicknameLineMode style = parseMode(args.get(index));
        if (style == null) {
            return failure(source, help);
        }
        String selector = args.size() == index + 2 ? args.get(args.size() - 1) : "all";
        return withTarget(source, index == 0 ? null : args.get(0), target -> {
            NicknameProfile previous = server.profiles().find(target.id());
            int count = lineCount(target, previous, prefix);
            Set<Integer> selected;
            try {
                selected = selectedLines(selector, count, true);
            } catch (IllegalArgumentException exception) {
                return failure(source, exception.getMessage());
            }
            return report(source,
                    server.change(target.id(), target.name(), profile -> updateMode(profile, prefix, style, selector, count, selected)),
                    target.name() + "님의 " + (prefix ? "칭호" : "닉네임") + " 표시 모드를 변경했습니다.");
        });
    }

    private int lineCount(Target target, NicknameProfile profile, boolean prefix) {
        NicknameTextPolicy policy = prefix ? server.settings().prefixTextPolicy() : server.settings().nicknameTextPolicy();
        String raw = profile == null ? null : (prefix ? profile.effectivePrefixRaw() : profile.nicknameRaw());
        if (raw == null && !prefix) {
            raw = target.name();
        }
        var parsed = NicknameParser.parse(raw, policy);
        return parsed.valid() ? parsed.lines().size() : 0;
    }

    private static void updateMode(NicknameProfile profile, boolean prefix, NicknameLineMode style, String selector,
                                   int count, Set<Integer> selected) {
        Map<Integer, NicknameLineMode> modes = prefix ? profile.prefixLineModes() : profile.nicknameLineModes();
        String oldSelector = prefix ? profile.prefixLineSelector() : profile.nicknameLineSelector();
        Set<Integer> oldSelection = selectedLines(oldSelector, count, false);
        NicknameLineMode oldMode = prefix
                ? new NicknameLineMode(profile.prefixColorMode(), profile.prefixAnimationMode())
                : new NicknameLineMode(profile.colorMode(), profile.animationMode());
        Map<Integer, NicknameLineMode> next = new LinkedHashMap<>();
        for (int line = 1; line <= count; line++) {
            NicknameLineMode fallback = oldSelection.contains(line) ? oldMode : NicknameLineMode.NONE;
            next.put(line, selected.contains(line) ? style : modes.getOrDefault(line, fallback));
        }
        if (prefix) {
            profile.setPrefixLineModes(next);
            profile.setPrefixColorMode(style.colorMode());
            profile.setPrefixAnimationMode(style.animationMode());
            profile.setPrefixLineSelector(selector);
        } else {
            profile.setNicknameLineModes(next);
            profile.setColorMode(style.colorMode());
            profile.setAnimationMode(style.animationMode());
            profile.setNicknameLineSelector(selector);
        }
    }

    static Set<Integer> selectedLines(String selector, int lineCount, boolean strict) {
        Set<Integer> lines = new TreeSet<>();
        if ("all".equalsIgnoreCase(selector)) {
            for (int line = 1; line <= lineCount; line++) {
                lines.add(line);
            }
            return lines;
        }
        for (String part : selector.replace(" ", "").split(",", -1)) {
            String[] range = part.split("\\.\\.", -1);
            try {
                if (range.length > 2) {
                    throw new NumberFormatException(part);
                }
                int start = Integer.parseInt(range[0]);
                int end = Integer.parseInt(range[range.length - 1]);
                if (start <= 0 || end <= 0) {
                    throw new NumberFormatException(part);
                }
                if (strict && Math.max(start, end) > lineCount) {
                    throw new IllegalArgumentException("설정할 수 없는 줄 번호입니다. " + Math.max(start, end));
                }
                for (int line = Math.min(start, end); line <= Math.min(Math.max(start, end), lineCount); line++) {
                    lines.add(line);
                }
            } catch (NumberFormatException exception) {
                if (strict) {
                    throw new IllegalArgumentException("줄 번호는 all, 1, 1,3 또는 1..3 형태로 입력해주세요.");
                }
            }
        }
        return lines;
    }

    private int lookup(CommandSourceStack source, List<String> args, String help) {
        if (args.isEmpty()) {
            return failure(source, help);
        }
        return withTarget(source, String.join(" ", args), target -> {
            NicknameProfile profile = server.profiles().find(target.id());
            String nickname = profile == null ? "" : NicknameRawText.visibleText(profile.nicknameRaw());
            return feedback(source, nickname.isBlank()
                    ? "Minecraft 이름은 " + target.name() + "입니다."
                    : nickname + "의 Minecraft 이름은 " + target.name() + "입니다.");
        }, false);
    }

    private int npc(CommandSourceStack source, List<String> args, String help) {
        if (args.isEmpty() || args.size() > 2) {
            return failure(source, help);
        }
        return switch (key(args.get(0))) {
            case "spawn", "소환" -> {
                if (source.getPlayer() == null) {
                    yield failure(source, "NPC를 소환하려면 플레이어로 명령어를 실행해주세요.");
                }
                yield server.npc().spawn(source, args.size() == 2 ? args.get(args.size() - 1) : null);
            }
            case "remove", "제거" -> {
                if (args.size() != 1) {
                    yield failure(source, help);
                }
                yield server.npc().remove(source);
            }
            default -> failure(source, help);
        };
    }

    private int withTarget(CommandSourceStack source, String input, Function<Target, Integer> operation) {
        return withTarget(source, input, operation, true);
    }

    private int withTarget(CommandSourceStack source, String input, Function<Target, Integer> operation, boolean allowRemote) {
        if (input == null) {
            ServerPlayer player = source.getPlayer();
            return player == null ? failure(source, "플레이어 이름을 지정해주세요.") : operation.apply(Target.of(player));
        }
        MinecraftServer minecraft = source.getServer();
        ServerPlayer player = minecraft.getPlayerList().getPlayerByName(input);
        if (player != null) {
            return operation.apply(Target.of(player));
        }

        List<NicknameProfile> profiles = List.copyOf(server.profiles().all());
        List<NicknameProfile> matches = profiles.stream()
                .filter(profile -> input.equalsIgnoreCase(profile.lastKnownMinecraftName()))
                .toList();
        if (matches.isEmpty()) {
            matches = profiles.stream().filter(profile -> profile.nicknameRaw() != null)
                    .filter(profile -> input.equalsIgnoreCase(NicknameRawText.visibleText(profile.nicknameRaw())))
                    .toList();
        }
        if (matches.isEmpty()) {
            String normal = DuplicateKeyNormalizer.normalize(input);
            if (!normal.isEmpty()) {
                matches = profiles.stream().filter(profile -> normal.equals(DuplicateKeyNormalizer.normalize(profile.nicknameRaw()))).toList();
            }
        }
        if (matches.size() == 1) {
            NicknameProfile profile = matches.get(0);
            return operation.apply(new Target(profile.ownerUuid(), profile.lastKnownMinecraftName()));
        }
        if (matches.size() > 1) {
            return failure(source, "같은 이름을 가진 플레이어가 여러 명입니다. 정확한 Minecraft 이름을 입력해주세요.");
        }
        if (!allowRemote || !input.matches("[A-Za-z0-9_]{1,16}")) {
            return failure(source, "해당 플레이어를 찾지 못했습니다.");
        }
        CompletableFuture.supplyAsync(() -> FabricServerPlatform.fetchProfile(minecraft, input), FabricCommandEnvironment.profileExecutor())
                .whenComplete((resolved, error) -> minecraft.execute(() -> {
                    if (error != null) {
                        failure(source, "Minecraft 프로필을 조회하지 못했습니다.");
                    } else if (resolved.isEmpty()) {
                        failure(source, "해당 플레이어를 찾지 못했습니다.");
                    } else {
                        var profile = resolved.get();
                        operation.apply(new Target(FabricServerPlatform.profileId(profile), FabricServerPlatform.profileName(profile)));
                    }
                }));
        return 1;
    }

    private CompletableFuture<Suggestions> suggest(CommandSourceStack source, Action action, SuggestionsBuilder original) {
        SuggestionInput input = SuggestionInput.parse(original.getRemaining());
        SuggestionsBuilder builder = original.createOffset(original.getStart() + input.start());
        List<String> targets = onlineTargets(source);
        List<String> completed = input.completed();
        List<String> candidates = switch (action) {
            case SET, RESET, LOOKUP -> completed.isEmpty() ? targets : List.of();
            case PREFIX, STATUS -> completed.isEmpty() ? List.of("set", "reset", "설정", "리셋")
                    : completed.size() == 1 ? targets : List.of();
            case VISIBLE, TITLE_VISIBLE -> completed.isEmpty()
                    ? combined(targets, List.of("@a", "all", "전체", "on", "off", "toggle"))
                    : completed.size() == 1 ? VISIBILITY : List.of();
            case COLOR -> colorSuggestions(targets, completed);
            case NICK_MODE, PREFIX_MODE -> modeSuggestions(targets, completed);
            case NPC -> completed.isEmpty() ? List.of("spawn", "remove", "소환", "제거")
                    : completed.size() == 1 && List.of("spawn", "소환").contains(key(completed.get(0)))
                    ? List.of(source.getServer().getPlayerList().getPlayerNamesArray()) : List.of();
            case RELOAD -> List.of();
        };
        String query = key(input.partial().replaceFirst("^\"", ""));
        for (String candidate : candidates) {
            String normal = key(candidate.replaceFirst("^\"", ""));
            if (normal.contains(query) || koreanInitials(normal).contains(query)) {
                builder.suggest(candidate);
            }
        }
        return builder.buildFuture();
    }

    private List<String> onlineTargets(CommandSourceStack source) {
        return source.getServer().getPlayerList().getPlayers().stream().map(player -> {
            NicknameProfile profile = server.profiles().find(player.getUUID());
            String visible = profile == null ? "" : NicknameRawText.visibleText(profile.nicknameRaw());
            return visible.isBlank() ? FabricServerPlatform.profileName(player.getGameProfile()) : quote(visible);
        }).distinct().toList();
    }

    private static String quote(String visible) {
        if (visible.chars().noneMatch(value -> Character.isWhitespace(value) || value == '"' || value == '\\')) {
            return visible;
        }
        return "\"" + visible.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static List<String> colorSuggestions(List<String> targets, List<String> completed) {
        if (completed.isEmpty()) {
            return combined(targets, COLOR_TARGETS);
        }
        int index = colorTarget(completed.get(0)) == null ? 1 : 0;
        if (completed.size() == index) {
            return COLOR_TARGETS;
        }
        if (completed.size() == index + 1) {
            return COLOR_ACTIONS;
        }
        NicknameLineMode action = parseColorAction(completed.get(index + 1));
        if (action != null && (action.colorMode() == NicknameColorMode.GRADIENT && completed.size() < index + 10
                || action.colorMode() == NicknameColorMode.STATIC && completed.size() == index + 2)) {
            return combined(COLORS.keySet().stream().sorted().toList(), List.of("#FFFFFF"));
        }
        return List.of();
    }

    private static List<String> modeSuggestions(List<String> targets, List<String> completed) {
        if (completed.isEmpty()) {
            return combined(targets, MODE_VALUES);
        }
        int index = parseMode(completed.get(0)) == null ? 1 : 0;
        if (completed.size() == index) {
            return MODE_VALUES;
        }
        return completed.size() == index + 1 ? LINE_VALUES : List.of();
    }

    private static List<String> combined(List<String> first, List<String> second) {
        List<String> values = new ArrayList<>(first);
        values.addAll(second);
        return values.stream().distinct().toList();
    }

    private static String koreanInitials(String value) {
        String initials = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ";
        StringBuilder result = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char current = value.charAt(i);
            result.append(current >= '가' && current <= '힣' ? initials.charAt((current - '가') / 588) : current);
        }
        return result.toString();
    }

    private static Boolean colorTarget(String raw) {
        return switch (key(raw)) {
            case "nick", "nickname", "닉", "닉네임" -> false;
            case "prefix", "칭호" -> true;
            default -> null;
        };
    }

    private static NicknameLineMode parseColorAction(String raw) {
        return switch (key(raw)) {
            case "none", "off", "없음" -> NicknameLineMode.NONE;
            case "static", "set", "정적", "설정" -> new NicknameLineMode(NicknameColorMode.STATIC, NicknameAnimationMode.NONE);
            case "gradient", "그라데이션" -> new NicknameLineMode(NicknameColorMode.GRADIENT, NicknameAnimationMode.NONE);
            default -> null;
        };
    }

    private static NicknameLineMode parseMode(String raw) {
        return switch (key(raw)) {
            case "끄기" -> NicknameLineMode.NONE;
            case "고정" -> new NicknameLineMode(NicknameColorMode.STATIC, NicknameAnimationMode.NONE);
            case "rainbow", "무지개" -> new NicknameLineMode(NicknameColorMode.RAINBOW, NicknameAnimationMode.NONE);
            case "animated_gradient", "animated-gradient", "움직이는그라데이션" ->
                    new NicknameLineMode(NicknameColorMode.GRADIENT, NicknameAnimationMode.GRADIENT_SCROLL);
            case "set", "설정" -> null;
            default -> parseColorAction(raw);
        };
    }

    private static Integer parseColor(String raw) {
        String normalized = key(raw);
        Integer named = COLORS.get(normalized);
        if (named != null) {
            return named;
        }
        return normalized.matches("#?[0-9a-f]{6}") ? Integer.parseInt(normalized.replace("#", ""), 16) : null;
    }

    private static String key(String value) {
        return value.toLowerCase(Locale.ROOT);
    }

    private static int report(CommandSourceStack source, String error, String success) {
        return error == null ? feedback(source, success) : failure(source, error);
    }

    private static int feedback(CommandSourceStack source, String message) {
        source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }

    private static int failure(CommandSourceStack source, String message) {
        source.sendFailure(Component.literal(message));
        return 0;
    }

    private static String usage(Action action) {
        return switch (action) {
            case SET -> " [플레이어] <닉네임>";
            case RESET -> " [플레이어]";
            case PREFIX, STATUS -> " <set|reset> [플레이어] [값]";
            case VISIBLE, TITLE_VISIBLE -> " [플레이어|@a] <on|off|toggle>";
            case COLOR -> " [플레이어] <nick|prefix> <none|static|gradient> [색상...]";
            case NICK_MODE, PREFIX_MODE -> " [플레이어] <none|static|gradient|rainbow|animated_gradient> [줄]";
            case LOOKUP -> " <닉네임>";
            case NPC -> " <spawn|remove> [스킨에 사용할 Minecraft 이름]";
            case RELOAD -> "";
        };
    }

    private enum Action {
        SET("set", "설정"),
        RESET("reset", "리셋"),
        PREFIX("prefix", "칭호"),
        STATUS("status", "상태"),
        VISIBLE("visible", "표시"),
        TITLE_VISIBLE("title-visible", "칭호표시"),
        COLOR("color", "색상"),
        NICK_MODE("nickmode", "닉모드"),
        PREFIX_MODE("prefixmode", "칭호모드"),
        LOOKUP("lookup", "확인"),
        NPC("npc", "NPC"),
        RELOAD("reload", "리로드");

        private final String english;
        private final String korean;

        Action(String english, String korean) {
            this.english = english;
            this.korean = korean;
        }
    }

    private record Target(UUID id, String name) {
        static Target of(ServerPlayer player) {
            return new Target(player.getUUID(), FabricServerPlatform.profileName(player.getGameProfile()));
        }
    }

    private record SuggestionInput(int start, List<String> completed, String partial) {
        static SuggestionInput parse(String input) {
            boolean quoted = false;
            boolean escaping = false;
            int start = 0;
            for (int index = 0; index < input.length(); index++) {
                char character = input.charAt(index);
                if (escaping) {
                    escaping = false;
                } else if (quoted && character == '\\') {
                    escaping = true;
                } else if (character == '"') {
                    quoted = !quoted;
                } else if (!quoted && Character.isWhitespace(character)) {
                    start = index + 1;
                }
            }
            var completed = CommandLineTokenizer.tokenize(new String[]{input.substring(0, start)});
            return new SuggestionInput(start, completed.tokens(), input.substring(start));
        }
    }
}
