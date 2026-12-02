package kr.meeor.nickname.server.profile;

import kr.meeor.nickname.common.sync.NicknameRenderState;
import kr.meeor.nickname.common.sync.NicknameLineMode;
import kr.meeor.nickname.common.text.DuplicateKeyNormalizer;
import kr.meeor.nickname.common.text.NicknameAnimationMode;
import kr.meeor.nickname.common.text.NicknameColorMode;
import kr.meeor.nickname.common.text.NicknameLine;
import kr.meeor.nickname.common.text.NicknameParser;
import kr.meeor.nickname.common.text.NicknameRawText;
import kr.meeor.nickname.common.text.NicknameTextPolicy;
import kr.meeor.nickname.server.config.PluginConfig;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class NicknameProfileRepository {
    private static final long SAVE_INTERVAL_TICKS = 200L;

    private final Plugin plugin;
    private volatile PluginConfig config;
    private final File file;
    private final Map<UUID, NicknameProfile> profiles = new LinkedHashMap<>();
    private BukkitTask saveTask;
    private boolean writable;

    public NicknameProfileRepository(Plugin plugin, PluginConfig config) {
        this.plugin = plugin;
        this.config = config;
        this.file = new File(plugin.getDataFolder(), "players.yml");
    }

    public void updateConfig(PluginConfig config) {
        this.config = java.util.Objects.requireNonNull(config, "config");
    }

    public void reloadFromDisk() {
        writable = false;
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
            replaceProfiles(yaml);
            writable = true;
        } catch (IOException | InvalidConfigurationException exception) {
            throw new IllegalStateException("Failed to load BBNickNames players.yml. Saves are disabled until a valid file is loaded.", exception);
        }
    }

    private void replaceProfiles(YamlConfiguration yaml) throws InvalidConfigurationException {
        ConfigurationSection players = yaml.getConfigurationSection("players");
        if (players == null) {
            throw new InvalidConfigurationException("players.yml must contain a 'players' mapping.");
        }

        Map<UUID, NicknameProfile> loadedProfiles = new LinkedHashMap<>();
        for (String key : players.getKeys(false)) {
            UUID ownerUuid;
            try {
                ownerUuid = UUID.fromString(key);
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Skipping invalid player UUID in players.yml: " + key);
                continue;
            }

            ConfigurationSection section = players.getConfigurationSection(key);
            if (section == null) {
                throw new InvalidConfigurationException("Player profile must be a mapping: " + key);
            }

            String nicknameRaw = section.getString("nickname");
            String prefixRaw = section.getString("prefix");
            String statusRaw = section.getString("status");
            Map<String, String> prefixSlots = loadSlots(section.getConfigurationSection("prefix-sources"));
            Map<String, String> statusSlots = loadSlots(section.getConfigurationSection("status-sources"));
            boolean unicodeMigrated = unicodeEscapeChanged(nicknameRaw)
                    || unicodeEscapeChanged(prefixRaw)
                    || unicodeEscapeChanged(statusRaw)
                    || unicodeEscapeChanged(prefixSlots)
                    || unicodeEscapeChanged(statusSlots);

            NicknameProfile profile = new NicknameProfile(ownerUuid);
            profile.setLastKnownMinecraftName(section.getString("last-known-minecraft-name", ""));
            profile.setNicknameRaw(nicknameRaw);
            profile.setPrefixRaw(prefixRaw);
            profile.setStatusRaw(statusRaw);
            profile.replacePrefixSlots(prefixSlots);
            profile.replaceStatusSlots(statusSlots);
            profile.setNicknameVisible(section.getBoolean("nickname-visible", true));
            profile.setTitleVisible(section.getBoolean("title-visible", true));
            profile.setOverheadEnabled(section.getBoolean("overhead-enabled", true));
            profile.setTabEnabled(section.getBoolean("tab-enabled", true));
            profile.setChatEnabled(section.getBoolean("chat-enabled", true));
            profile.setColorMode(enumValue(NicknameColorMode.class, section.getString("color-mode"), NicknameColorMode.NONE));
            profile.setAnimationMode(enumValue(NicknameAnimationMode.class, section.getString("animation-mode"), NicknameAnimationMode.NONE));
            profile.setNicknameLineSelector(section.getString("nickname-line-selector", section.getString("nickname-line-scope", "all")));
            profile.setNicknameLineModes(loadLineModes(section.getConfigurationSection("nickname-line-modes")));
            if (section.contains("style-color-rgb")) {
                profile.setStyleColorRgb(section.getInt("style-color-rgb") & 0xFFFFFF);
            }
            profile.setStyleGradientRgb(section.getIntegerList("style-gradient-rgb"));
            profile.setPrefixColorMode(enumValue(NicknameColorMode.class, section.getString("prefix-color-mode"), NicknameColorMode.NONE));
            profile.setPrefixAnimationMode(enumValue(NicknameAnimationMode.class, section.getString("prefix-animation-mode"), NicknameAnimationMode.NONE));
            profile.setPrefixLineSelector(section.getString("prefix-line-selector", section.getString("prefix-line-scope", "all")));
            profile.setPrefixLineModes(loadLineModes(section.getConfigurationSection("prefix-line-modes")));
            if (section.contains("prefix-style-color-rgb")) {
                profile.setPrefixStyleColorRgb(section.getInt("prefix-style-color-rgb") & 0xFFFFFF);
            }
            profile.setPrefixStyleGradientRgb(section.getIntegerList("prefix-style-gradient-rgb"));
            profile.setNpcSuccessfulChanges(section.getInt("npc-successful-changes", 0));
            profile.setRevision(section.getLong("revision", profile.revision()));
            if (unicodeMigrated) {
                profile.markDirty();
            } else {
                profile.markClean();
            }
            loadedProfiles.put(ownerUuid, profile);
        }
        profiles.clear();
        profiles.putAll(loadedProfiles);
    }

    public void startAutoSave() {
        if (saveTask != null) {
            saveTask.cancel();
        }
        saveTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::saveDirty, SAVE_INTERVAL_TICKS, SAVE_INTERVAL_TICKS);
    }

    public void shutdown() {
        if (saveTask != null) {
            saveTask.cancel();
            saveTask = null;
        }
        saveDirty();
        writable = false;
    }

    public NicknameProfile profile(UUID ownerUuid) {
        return profiles.computeIfAbsent(ownerUuid, NicknameProfile::new);
    }

    public Optional<NicknameProfile> findProfile(UUID ownerUuid) {
        return Optional.ofNullable(profiles.get(ownerUuid));
    }

    public NicknameProfile touch(Player player) {
        NicknameProfile profile = profile(player.getUniqueId());
        profile.setLastKnownMinecraftName(player.getName());
        return profile;
    }

    public NicknameRenderState renderState(Player player) {
        return buildRenderState(player, true);
    }

    public NicknameRenderState displayState(Player player) {
        return buildRenderState(player, false);
    }

    private NicknameRenderState buildRenderState(Player player, boolean composeOverheadLines) {
        NicknameProfile profile = touch(player);
        boolean customVisible = profile.nicknameVisible();
        List<NicknameLine> nicknameLines = parseOrDefault(customVisible ? profile.nicknameRaw() : null, player.getName(), player.getUniqueId(), "nickname", config.nicknameTextPolicy());
        List<NicknameLine> prefixLines = customVisible && profile.titleVisible()
                ? parseOptional(profile.effectivePrefixRaw(), player.getUniqueId(), "prefix", config.prefixTextPolicy())
                : List.of();
        List<NicknameLine> statusLines = customVisible
                ? parseOptional(profile.effectiveStatusRaw(), player.getUniqueId(), "status", config.statusTextPolicy())
                : List.of();
        return new NicknameRenderState(
                player.getUniqueId(),
                player.getName(),
                profile.overheadEnabled(),
                nicknameLines,
                prefixLines,
                statusLines,
                customVisible ? profile.colorMode() : NicknameColorMode.NONE,
                customVisible ? profile.animationMode() : NicknameAnimationMode.NONE,
                profile.nicknameLineSelector(),
                profile.styleColorRgb(NicknameTextPolicy.WHITE_RGB),
                profile.styleGradientRgb(),
                customVisible
                        ? resolveLineModes(profile.nicknameLineModes(), profile.colorMode(), profile.animationMode(), profile.nicknameLineSelector(), nicknameLines.size())
                        : List.of(),
                customVisible && profile.titleVisible() ? profile.prefixColorMode() : NicknameColorMode.NONE,
                customVisible && profile.titleVisible() ? profile.prefixAnimationMode() : NicknameAnimationMode.NONE,
                profile.prefixLineSelector(),
                profile.prefixStyleColorRgb(NicknameTextPolicy.WHITE_RGB),
                profile.prefixStyleGradientRgb(),
                customVisible && profile.titleVisible()
                        ? resolveLineModes(profile.prefixLineModes(), profile.prefixColorMode(), profile.prefixAnimationMode(), profile.prefixLineSelector(), prefixLines.size())
                        : List.of(),
                composeOverheadLines ? config.overheadPrefixNicknameSeparator() : "\\n",
                profile.revision()
        );
    }

    public Optional<NicknameConflict> findNicknameConflict(UUID ownerUuid, String raw, Iterable<? extends Player> onlinePlayers) {
        String key = DuplicateKeyNormalizer.normalize(raw);
        if (key.isEmpty()) {
            return Optional.empty();
        }

        for (NicknameProfile profile : profiles.values()) {
            if (profile.ownerUuid().equals(ownerUuid) || profile.nicknameRaw() == null) {
                continue;
            }
            if (key.equals(DuplicateKeyNormalizer.normalize(profile.nicknameRaw()))) {
                return Optional.of(new NicknameConflict(
                        NicknameConflict.Type.NICKNAME,
                        profile.ownerUuid(),
                        displayName(profile)
                ));
            }
        }

        for (NicknameProfile profile : profiles.values()) {
            if (profile.ownerUuid().equals(ownerUuid) || profile.lastKnownMinecraftName() == null) {
                continue;
            }
            if (key.equals(DuplicateKeyNormalizer.normalize(profile.lastKnownMinecraftName()))) {
                return Optional.of(new NicknameConflict(
                        NicknameConflict.Type.MINECRAFT_NAME,
                        profile.ownerUuid(),
                        displayName(profile)
                ));
            }
        }

        for (Player player : onlinePlayers) {
            if (player.getUniqueId().equals(ownerUuid)) {
                continue;
            }
            if (key.equals(DuplicateKeyNormalizer.normalize(player.getName()))) {
                return Optional.of(new NicknameConflict(
                        NicknameConflict.Type.MINECRAFT_NAME,
                        player.getUniqueId(),
                        player.getName()
                ));
            }
        }

        return Optional.empty();
    }

    public NicknameResolveResult resolve(String query, Iterable<? extends Player> onlinePlayers) {
        String exact = NicknameRawText.visibleText(query);
        String key = DuplicateKeyNormalizer.normalize(query);
        if (key.isEmpty()) {
            return NicknameResolveResult.notFound();
        }

        for (Player player : onlinePlayers) {
            if (player.getName().equalsIgnoreCase(exact)) {
                return NicknameResolveResult.found(player.getUniqueId());
            }
        }
        for (NicknameProfile profile : profiles.values()) {
            if (profile.lastKnownMinecraftName() != null && profile.lastKnownMinecraftName().equalsIgnoreCase(exact)) {
                return NicknameResolveResult.found(profile.ownerUuid());
            }
        }

        Map<UUID, Boolean> exactNicknameMatches = new LinkedHashMap<>();
        for (NicknameProfile profile : profiles.values()) {
            if (profile.nicknameRaw() != null && NicknameRawText.visibleText(profile.nicknameRaw()).equalsIgnoreCase(exact)) {
                exactNicknameMatches.put(profile.ownerUuid(), true);
            }
        }
        if (exactNicknameMatches.size() == 1) {
            return NicknameResolveResult.found(exactNicknameMatches.keySet().iterator().next());
        }
        if (exactNicknameMatches.size() > 1) {
            return NicknameResolveResult.ambiguous(List.copyOf(exactNicknameMatches.keySet()));
        }

        Map<UUID, Boolean> matches = new LinkedHashMap<>();
        for (NicknameProfile profile : profiles.values()) {
            if (key.equals(DuplicateKeyNormalizer.normalize(profile.nicknameRaw()))) {
                matches.put(profile.ownerUuid(), true);
            }
        }
        for (Player player : onlinePlayers) {
            if (key.equals(DuplicateKeyNormalizer.normalize(player.getName()))) {
                matches.put(player.getUniqueId(), true);
            }
        }

        if (matches.isEmpty()) {
            return NicknameResolveResult.notFound();
        }
        if (matches.size() == 1) {
            return NicknameResolveResult.found(matches.keySet().iterator().next());
        }
        return NicknameResolveResult.ambiguous(List.copyOf(matches.keySet()));
    }

    public List<NicknameSearchResult> search(String query, Iterable<? extends Player> onlinePlayers, int limit) {
        String key = DuplicateKeyNormalizer.normalize(query);
        if (limit <= 0) {
            return List.of();
        }

        Map<UUID, NicknameSearchResult> results = new LinkedHashMap<>();
        for (NicknameProfile profile : profiles.values()) {
            if (key.isEmpty() || matchesSearchKey(key, profile.nicknameRaw()) || matchesSearchKey(key, profile.lastKnownMinecraftName())) {
                results.put(profile.ownerUuid(), new NicknameSearchResult(
                        profile.ownerUuid(),
                        nullToEmpty(profile.lastKnownMinecraftName()),
                        profile.nicknameRaw()
                ));
            }
            if (results.size() >= limit) {
                return List.copyOf(results.values());
            }
        }

        for (Player player : onlinePlayers) {
            if (key.isEmpty() || matchesSearchKey(key, player.getName())) {
                NicknameProfile profile = profiles.get(player.getUniqueId());
                results.putIfAbsent(player.getUniqueId(), new NicknameSearchResult(
                        player.getUniqueId(),
                        player.getName(),
                        profile == null ? null : profile.nicknameRaw()
                ));
            }
            if (results.size() >= limit) {
                break;
            }
        }

        return List.copyOf(results.values());
    }

    public List<UUID> removeExternalSource(String source) {
        Map<NicknameProfile, NicknameProfile.Snapshot> snapshots = new LinkedHashMap<>();
        for (NicknameProfile profile : profiles.values()) {
            NicknameProfile.Snapshot snapshot = profile.snapshot();
            boolean changed = profile.removePrefixSlot(source) | profile.removeStatusSlot(source);
            if (changed) {
                snapshots.put(profile, snapshot);
            }
        }
        if (snapshots.isEmpty()) {
            return List.of();
        }
        if (!saveDirty()) {
            snapshots.forEach(NicknameProfile::restore);
            return List.of();
        }
        return snapshots.keySet().stream()
                .map(NicknameProfile::ownerUuid)
                .toList();
    }

    public boolean saveDirty() {
        if (!writable) {
            return false;
        }
        boolean dirty = profiles.values().stream().anyMatch(NicknameProfile::dirty);
        if (!dirty) {
            return true;
        }

        YamlConfiguration yaml = new YamlConfiguration();
        ConfigurationSection root = yaml.createSection("players");
        for (NicknameProfile profile : profiles.values()) {
            ConfigurationSection section = root.createSection(profile.ownerUuid().toString());
            section.set("last-known-minecraft-name", nullToEmpty(profile.lastKnownMinecraftName()));
            section.set("nickname", nullToEmpty(profile.nicknameRaw()));
            section.set("prefix", nullToEmpty(profile.prefixRaw()));
            section.set("status", nullToEmpty(profile.statusRaw()));
            section.set("prefix-sources", profile.prefixSlots());
            section.set("status-sources", profile.statusSlots());
            section.set("nickname-visible", profile.nicknameVisible());
            section.set("title-visible", profile.titleVisible());
            section.set("overhead-enabled", profile.overheadEnabled());
            section.set("tab-enabled", profile.tabEnabled());
            section.set("chat-enabled", profile.chatEnabled());
            section.set("color-mode", profile.colorMode().name());
            section.set("animation-mode", profile.animationMode().name());
            section.set("nickname-line-selector", profile.nicknameLineSelector());
            section.set("nickname-line-modes", saveLineModes(profile.nicknameLineModes()));
            section.set("style-color-rgb", profile.styleColorRgb());
            section.set("style-gradient-rgb", profile.styleGradientRgb());
            section.set("prefix-color-mode", profile.prefixColorMode().name());
            section.set("prefix-animation-mode", profile.prefixAnimationMode().name());
            section.set("prefix-line-selector", profile.prefixLineSelector());
            section.set("prefix-line-modes", saveLineModes(profile.prefixLineModes()));
            section.set("prefix-style-color-rgb", profile.prefixStyleColorRgb());
            section.set("prefix-style-gradient-rgb", profile.prefixStyleGradientRgb());
            section.set("npc-successful-changes", profile.npcSuccessfulChanges());
            section.set("animation", Map.of());
            section.set("revision", profile.revision());
        }

        File tempFile = new File(file.getParentFile(), file.getName() + ".tmp");
        try {
            yaml.save(tempFile);
            moveIntoPlace(tempFile);
            profiles.values().forEach(NicknameProfile::markClean);
            return true;
        } catch (IOException ex) {
            plugin.getLogger().severe("Failed to save BBNickNames players.yml: " + ex.getMessage());
            return false;
        }
    }

    private void moveIntoPlace(File tempFile) throws IOException {
        try {
            Files.move(tempFile.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException atomicMoveFailure) {
            Files.move(tempFile.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private List<NicknameLine> parseOrDefault(String raw, String fallbackName, UUID ownerUuid, String fieldName, NicknameTextPolicy policy) {
        String value = raw == null ? fallbackName : raw;
        NicknameParser.ParseResult result = NicknameParser.parse(value, policy);
        if (result.valid()) {
            return result.lines();
        }

        plugin.getLogger().warning("Invalid " + fieldName + " raw for " + ownerUuid + ": " + result.validation().errorKey());
        return NicknameParser.parsePlainDefault(fallbackName, policy).lines();
    }

    private List<NicknameLine> parseOptional(String raw, UUID ownerUuid, String fieldName, NicknameTextPolicy policy) {
        if (raw == null) {
            return List.of();
        }

        NicknameParser.ParseResult result = NicknameParser.parse(raw, policy);
        if (result.valid()) {
            return result.lines();
        }

        plugin.getLogger().warning("Invalid " + fieldName + " raw for " + ownerUuid + ": " + result.validation().errorKey());
        return List.of();
    }

    private static String displayName(NicknameProfile profile) {
        if (profile.nicknameRaw() != null) {
            return profile.nicknameRaw();
        }
        return nullToEmpty(profile.lastKnownMinecraftName());
    }

    private static Map<String, String> loadSlots(ConfigurationSection section) {
        Map<String, String> slots = new LinkedHashMap<>();
        if (section == null) {
            return slots;
        }
        for (String key : section.getKeys(false)) {
            String value = section.getString(key);
            if (value != null && !value.isBlank()) {
                slots.put(key, value);
            }
        }
        return slots;
    }

    private static Map<Integer, NicknameLineMode> loadLineModes(ConfigurationSection section) {
        Map<Integer, NicknameLineMode> modes = new LinkedHashMap<>();
        if (section == null) {
            return modes;
        }
        for (String key : section.getKeys(false)) {
            int line;
            try {
                line = Integer.parseInt(key);
            } catch (NumberFormatException ex) {
                continue;
            }
            if (line <= 0) {
                continue;
            }
            ConfigurationSection modeSection = section.getConfigurationSection(key);
            if (modeSection == null) {
                continue;
            }
            modes.put(line, new NicknameLineMode(
                    enumValue(NicknameColorMode.class, modeSection.getString("color-mode"), NicknameColorMode.NONE),
                    enumValue(NicknameAnimationMode.class, modeSection.getString("animation-mode"), NicknameAnimationMode.NONE)
            ));
        }
        return modes;
    }

    private static Map<String, Map<String, String>> saveLineModes(Map<Integer, NicknameLineMode> modes) {
        Map<String, Map<String, String>> saved = new LinkedHashMap<>();
        modes.forEach((line, mode) -> saved.put(String.valueOf(line), Map.of(
                "color-mode", mode.colorMode().name(),
                "animation-mode", mode.animationMode().name()
        )));
        return saved;
    }

    private static List<NicknameLineMode> resolveLineModes(
            Map<Integer, NicknameLineMode> storedModes,
            NicknameColorMode legacyColorMode,
            NicknameAnimationMode legacyAnimationMode,
            String legacySelector,
            int lineCount
    ) {
        List<NicknameLineMode> modes = new java.util.ArrayList<>(lineCount);
        for (int line = 1; line <= lineCount; line++) {
            NicknameLineMode fallback = lineSelected(legacySelector, line)
                    ? new NicknameLineMode(legacyColorMode, legacyAnimationMode)
                    : NicknameLineMode.NONE;
            modes.add(storedModes.getOrDefault(line, fallback));
        }
        return modes;
    }

    private static boolean lineSelected(String selector, int oneBasedLine) {
        if (selector == null || selector.isBlank() || "all".equalsIgnoreCase(selector)) {
            return true;
        }
        for (String part : selector.replace(" ", "").split(",")) {
            int rangeIndex = part.indexOf("..");
            if (rangeIndex > 0) {
                try {
                    int start = Integer.parseInt(part.substring(0, rangeIndex));
                    int end = Integer.parseInt(part.substring(rangeIndex + 2));
                    if (oneBasedLine >= Math.min(start, end) && oneBasedLine <= Math.max(start, end)) {
                        return true;
                    }
                } catch (NumberFormatException ignored) {
                }
            } else {
                try {
                    if (Integer.parseInt(part) == oneBasedLine) {
                        return true;
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return false;
    }

    private static boolean matchesSearchKey(String queryKey, String candidate) {
        return DuplicateKeyNormalizer.normalize(candidate).contains(queryKey);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static boolean unicodeEscapeChanged(String raw) {
        return raw != null && !raw.equals(NicknameRawText.decodeUnicodeEscapes(raw));
    }

    private static boolean unicodeEscapeChanged(Map<String, String> values) {
        return values.values().stream().anyMatch(NicknameProfileRepository::unicodeEscapeChanged);
    }

    private static <T extends Enum<T>> T enumValue(Class<T> type, String value, T fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, value.toUpperCase());
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }
}
