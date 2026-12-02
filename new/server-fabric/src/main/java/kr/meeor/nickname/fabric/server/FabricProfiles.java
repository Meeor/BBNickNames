package kr.meeor.nickname.fabric.server;

import kr.meeor.nickname.common.sync.NicknameLineMode;
import kr.meeor.nickname.common.sync.NicknameRenderState;
import kr.meeor.nickname.common.text.NicknameAnimationMode;
import kr.meeor.nickname.common.text.NicknameColorMode;
import kr.meeor.nickname.common.text.NicknameLine;
import kr.meeor.nickname.common.text.NicknameParser;
import kr.meeor.nickname.common.text.NicknameRawText;
import kr.meeor.nickname.common.text.NicknameTextPolicy;
import kr.meeor.nickname.common.text.TextDecorationState;
import kr.meeor.nickname.common.text.TextSegment;
import kr.meeor.nickname.server.profile.NicknameProfile;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Accessed from the Minecraft server thread. */
public final class FabricProfiles {
    private final Path file;
    private final Map<UUID, NicknameProfile> profiles = new LinkedHashMap<>();
    private Set<UUID> persistedIds = Set.of();
    private boolean loaded;
    private boolean writable;

    public FabricProfiles(Path file) {
        this.file = file.toAbsolutePath();
    }

    public void load() throws IOException {
        writable = false;
        Map<UUID, NicknameProfile> next = new LinkedHashMap<>();
        if (!loaded && Files.notExists(file)) {
            writeProfiles(next);
        } else {
            LoaderOptions options = new LoaderOptions();
            options.setAllowDuplicateKeys(false);
            try (var reader = Files.newBufferedReader(file)) {
                Map<?, ?> root = requireMap(new Yaml(new SafeConstructor(options)).load(reader), "players.yml");
                Map<?, ?> entries = requireMap(root.get("players"), "players");
                for (var entry : entries.entrySet()) {
                    if (!(entry.getKey() instanceof String id)) {
                        throw new IOException("Player UUID must be a string in players.yml");
                    }
                    UUID owner = UUID.fromString(id);
                    Map<?, ?> fields = requireMap(entry.getValue(), "players." + owner);
                    if (next.putIfAbsent(owner, readProfile(owner, fields)) != null) {
                        throw new IOException("Duplicate player UUID in players.yml: " + owner);
                    }
                }
            } catch (YAMLException | IllegalArgumentException exception) {
                throw new IOException("Invalid BBNickNames players.yml", exception);
            }
        }
        profiles.clear();
        profiles.putAll(next);
        persistedIds = Set.copyOf(next.keySet());
        loaded = true;
        writable = true;
    }

    public void save() throws IOException {
        if (!writable) {
            throw new IOException("Profile saving is disabled until a valid players.yml is loaded");
        }
        if (profiles.keySet().equals(persistedIds) && profiles.values().stream().noneMatch(NicknameProfile::dirty)) {
            return;
        }
        writeProfiles(profiles);
        persistedIds = Set.copyOf(profiles.keySet());
        profiles.values().forEach(NicknameProfile::markClean);
    }

    public NicknameProfile find(UUID owner) {
        return profiles.get(owner);
    }

    public Collection<NicknameProfile> all() {
        return List.copyOf(profiles.values());
    }

    public NicknameProfile touch(UUID owner, String minecraftName) {
        NicknameProfile profile = profiles.computeIfAbsent(owner, NicknameProfile::new);
        if (minecraftName != null && !minecraftName.isBlank()) {
            profile.setLastKnownMinecraftName(minecraftName);
        }
        return profile;
    }

    public void remove(UUID owner) {
        profiles.remove(owner);
    }

    public NicknameRenderState state(NicknameProfile profile, boolean overhead, FabricSettings settings) {
        String minecraftName = emptyIfNull(profile.lastKnownMinecraftName());
        boolean nicknameVisible = profile.nicknameVisible();
        boolean titleVisible = nicknameVisible && profile.titleVisible();
        List<NicknameLine> nickname = nicknameVisible ? parse(profile.nicknameRaw(), settings.nicknameTextPolicy()) : List.of();
        if (nickname.isEmpty() && !minecraftName.isEmpty()) {
            nickname = List.of(new NicknameLine(List.of(
                    new TextSegment(minecraftName, settings.nicknameTextPolicy().defaultColorRgb(), TextDecorationState.NONE)
            )));
        }
        List<NicknameLine> prefix = titleVisible ? parse(profile.effectivePrefixRaw(), settings.prefixTextPolicy()) : List.of();
        List<NicknameLine> status = nicknameVisible ? parse(profile.effectiveStatusRaw(), settings.statusTextPolicy()) : List.of();
        return new NicknameRenderState(
                profile.ownerUuid(),
                minecraftName,
                settings.overheadEnabled() && profile.overheadEnabled(),
                nickname,
                prefix,
                status,
                nicknameVisible ? profile.colorMode() : NicknameColorMode.NONE,
                nicknameVisible ? profile.animationMode() : NicknameAnimationMode.NONE,
                wireSelector(profile.nicknameLineSelector()),
                profile.styleColorRgb(NicknameTextPolicy.WHITE_RGB),
                profile.styleGradientRgb(),
                nicknameVisible ? resolveLineModes(profile.nicknameLineModes(), profile.colorMode(), profile.animationMode(),
                        profile.nicknameLineSelector(), nickname.size()) : List.of(),
                titleVisible ? profile.prefixColorMode() : NicknameColorMode.NONE,
                titleVisible ? profile.prefixAnimationMode() : NicknameAnimationMode.NONE,
                wireSelector(profile.prefixLineSelector()),
                profile.prefixStyleColorRgb(NicknameTextPolicy.WHITE_RGB),
                profile.prefixStyleGradientRgb(),
                titleVisible ? resolveLineModes(profile.prefixLineModes(), profile.prefixColorMode(), profile.prefixAnimationMode(),
                        profile.prefixLineSelector(), prefix.size()) : List.of(),
                overhead ? settings.overheadPrefixNicknameSeparator() : "\n",
                profile.revision()
        );
    }

    private void writeProfiles(Map<UUID, NicknameProfile> source) throws IOException {
        Map<String, Map<String, Object>> entries = new LinkedHashMap<>();
        source.forEach((owner, profile) -> entries.put(owner.toString(), writeProfile(profile)));
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        Path directory = Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(directory, "players-", ".tmp");
        try {
            try (var writer = Files.newBufferedWriter(temporary)) {
                new Yaml(options).dump(Map.of("players", entries), writer);
            }
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException exception) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException cleanupFailure) {
                exception.addSuppressed(cleanupFailure);
            }
            if (exception instanceof IOException ioException) {
                throw ioException;
            }
            throw new IOException("Failed to encode BBNickNames players.yml", exception);
        }
    }

    private static NicknameProfile readProfile(UUID owner, Map<?, ?> fields) throws IOException {
        NicknameProfile profile = new NicknameProfile(owner);
        String nickname = text(fields, "nickname", "");
        String prefix = text(fields, "prefix", "");
        String status = text(fields, "status", "");
        Map<String, String> prefixSlots = readSlots(fields, "prefix-sources");
        Map<String, String> statusSlots = readSlots(fields, "status-sources");
        profile.setLastKnownMinecraftName(text(fields, "last-known-minecraft-name", ""));
        profile.setNicknameRaw(nickname);
        profile.setPrefixRaw(prefix);
        profile.setStatusRaw(status);
        profile.replacePrefixSlots(prefixSlots);
        profile.replaceStatusSlots(statusSlots);
        profile.setNicknameVisible(flag(fields, "nickname-visible"));
        profile.setTitleVisible(flag(fields, "title-visible"));
        profile.setOverheadEnabled(flag(fields, "overhead-enabled"));
        profile.setTabEnabled(flag(fields, "tab-enabled"));
        profile.setChatEnabled(flag(fields, "chat-enabled"));
        profile.setColorMode(enumValue(NicknameColorMode.NONE, fields.get("color-mode")));
        profile.setAnimationMode(enumValue(NicknameAnimationMode.NONE, fields.get("animation-mode")));
        profile.setNicknameLineSelector(text(fields, "nickname-line-selector", text(fields, "nickname-line-scope", "all")));
        profile.setNicknameLineModes(readLineModes(fields, "nickname-line-modes"));
        profile.setStyleColorRgb(integer(fields.get("style-color-rgb")));
        profile.setStyleGradientRgb(integers(fields.get("style-gradient-rgb")));
        profile.setPrefixColorMode(enumValue(NicknameColorMode.NONE, fields.get("prefix-color-mode")));
        profile.setPrefixAnimationMode(enumValue(NicknameAnimationMode.NONE, fields.get("prefix-animation-mode")));
        profile.setPrefixLineSelector(text(fields, "prefix-line-selector", text(fields, "prefix-line-scope", "all")));
        profile.setPrefixLineModes(readLineModes(fields, "prefix-line-modes"));
        profile.setPrefixStyleColorRgb(integer(fields.get("prefix-style-color-rgb")));
        profile.setPrefixStyleGradientRgb(integers(fields.get("prefix-style-gradient-rgb")));
        if (fields.get("npc-successful-changes") instanceof Number count) {
            profile.setNpcSuccessfulChanges(count.intValue());
        }
        if (fields.get("revision") instanceof Number revision) {
            profile.setRevision(revision.longValue());
        }
        profile.markClean();
        if (decodedUnicode(nickname) || decodedUnicode(prefix) || decodedUnicode(status)
                || prefixSlots.values().stream().anyMatch(FabricProfiles::decodedUnicode)
                || statusSlots.values().stream().anyMatch(FabricProfiles::decodedUnicode)) {
            profile.markDirty();
        }
        return profile;
    }

    private static Map<String, Object> writeProfile(NicknameProfile profile) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("last-known-minecraft-name", emptyIfNull(profile.lastKnownMinecraftName()));
        fields.put("nickname", emptyIfNull(profile.nicknameRaw()));
        fields.put("prefix", emptyIfNull(profile.prefixRaw()));
        fields.put("status", emptyIfNull(profile.statusRaw()));
        fields.put("prefix-sources", new LinkedHashMap<>(profile.prefixSlots()));
        fields.put("status-sources", new LinkedHashMap<>(profile.statusSlots()));
        fields.put("nickname-visible", profile.nicknameVisible());
        fields.put("title-visible", profile.titleVisible());
        fields.put("overhead-enabled", profile.overheadEnabled());
        fields.put("tab-enabled", profile.tabEnabled());
        fields.put("chat-enabled", profile.chatEnabled());
        fields.put("color-mode", profile.colorMode().name());
        fields.put("animation-mode", profile.animationMode().name());
        fields.put("nickname-line-selector", profile.nicknameLineSelector());
        fields.put("nickname-line-modes", writeLineModes(profile.nicknameLineModes()));
        if (profile.styleColorRgb() != null) {
            fields.put("style-color-rgb", profile.styleColorRgb());
        }
        fields.put("style-gradient-rgb", new ArrayList<>(profile.styleGradientRgb()));
        fields.put("prefix-color-mode", profile.prefixColorMode().name());
        fields.put("prefix-animation-mode", profile.prefixAnimationMode().name());
        fields.put("prefix-line-selector", profile.prefixLineSelector());
        fields.put("prefix-line-modes", writeLineModes(profile.prefixLineModes()));
        if (profile.prefixStyleColorRgb() != null) {
            fields.put("prefix-style-color-rgb", profile.prefixStyleColorRgb());
        }
        fields.put("prefix-style-gradient-rgb", new ArrayList<>(profile.prefixStyleGradientRgb()));
        fields.put("npc-successful-changes", profile.npcSuccessfulChanges());
        fields.put("animation", new LinkedHashMap<>());
        fields.put("revision", profile.revision());
        return fields;
    }

    private static Map<String, String> readSlots(Map<?, ?> fields, String name) throws IOException {
        Map<String, String> slots = new LinkedHashMap<>();
        for (var entry : optionalMap(fields, name).entrySet()) {
            if (entry.getKey() instanceof String key && entry.getValue() instanceof String value && !value.isBlank()) {
                slots.put(key, value);
            }
        }
        return slots;
    }

    private static Map<Integer, NicknameLineMode> readLineModes(Map<?, ?> fields, String name) throws IOException {
        Map<Integer, NicknameLineMode> modes = new LinkedHashMap<>();
        for (var entry : optionalMap(fields, name).entrySet()) {
            Integer line = integer(entry.getKey());
            if (line != null && line > 0 && entry.getValue() instanceof Map<?, ?> mode) {
                modes.put(line, new NicknameLineMode(
                        enumValue(NicknameColorMode.NONE, mode.get("color-mode")),
                        enumValue(NicknameAnimationMode.NONE, mode.get("animation-mode"))
                ));
            }
        }
        return modes;
    }

    private static Map<String, Map<String, String>> writeLineModes(Map<Integer, NicknameLineMode> modes) {
        Map<String, Map<String, String>> fields = new LinkedHashMap<>();
        modes.forEach((line, mode) -> fields.put(line.toString(), Map.of(
                "color-mode", mode.colorMode().name(),
                "animation-mode", mode.animationMode().name()
        )));
        return fields;
    }

    private static List<NicknameLineMode> resolveLineModes(
            Map<Integer, NicknameLineMode> modes, NicknameColorMode color, NicknameAnimationMode animation,
            String selector, int count
    ) {
        List<NicknameLineMode> resolved = new ArrayList<>(count);
        NicknameLineMode legacyMode = new NicknameLineMode(color, animation);
        for (int line = 1; line <= count; line++) {
            resolved.add(modes.getOrDefault(line, lineSelected(selector, line) ? legacyMode : NicknameLineMode.NONE));
        }
        return resolved;
    }

    private static String wireSelector(String selector) {
        // Every visible line already carries its resolved mode.
        return selector.getBytes(StandardCharsets.UTF_8).length <= 256 ? selector : "all";
    }

    private static boolean lineSelected(String selector, int line) {
        if ("all".equalsIgnoreCase(selector)) {
            return true;
        }
        for (String part : selector.replace(" ", "").split(",")) {
            int separator = part.indexOf("..");
            if (separator < 0) {
                if (Objects.equals(integer(part), line)) {
                    return true;
                }
            } else {
                Integer start = integer(part.substring(0, separator));
                Integer end = integer(part.substring(separator + 2));
                if (start != null && end != null && line >= Math.min(start, end) && line <= Math.max(start, end)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<NicknameLine> parse(String raw, NicknameTextPolicy policy) {
        return raw == null ? List.of() : NicknameParser.parse(raw, policy).lines();
    }

    private static Map<?, ?> optionalMap(Map<?, ?> parent, String key) throws IOException {
        Object value = parent.get(key);
        return value == null ? Map.of() : requireMap(value, key);
    }

    private static Map<?, ?> requireMap(Object value, String name) throws IOException {
        if (value instanceof Map<?, ?> map) {
            return map;
        }
        throw new IOException("BBNickNames section must be a mapping: " + name);
    }

    private static String text(Map<?, ?> fields, String key, String fallback) throws IOException {
        Object value = fields.get(key);
        if (value == null) {
            return fallback;
        }
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        throw new IOException("Expected a scalar in players.yml: " + key);
    }

    private static boolean flag(Map<?, ?> fields, String key) {
        return !(fields.get(key) instanceof Boolean enabled) || enabled;
    }

    private static String emptyIfNull(String text) {
        return text == null ? "" : text;
    }

    private static Integer integer(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text) {
            try {
                return Integer.valueOf(text);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static List<Integer> integers(Object value) {
        return value instanceof List<?> list
                ? list.stream().map(FabricProfiles::integer).filter(Objects::nonNull).toList()
                : List.of();
    }

    private static boolean decodedUnicode(String raw) {
        return !raw.equals(NicknameRawText.decodeUnicodeEscapes(raw));
    }

    private static <T extends Enum<T>> T enumValue(T fallback, Object value) {
        if (value instanceof String name) {
            try {
                return Enum.valueOf(fallback.getDeclaringClass(), name.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return fallback;
            }
        }
        return fallback;
    }
}
