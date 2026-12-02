package kr.meeor.nickname.server.service;

import kr.meeor.nickname.common.text.NicknameParser;
import kr.meeor.nickname.common.text.NicknameRawText;
import kr.meeor.nickname.common.text.NicknameAnimationMode;
import kr.meeor.nickname.common.text.NicknameColorMode;
import kr.meeor.nickname.common.text.NicknameTextPolicy;
import kr.meeor.nickname.common.text.CompletionNormalizer;
import kr.meeor.nickname.common.sync.NicknameLineMode;
import kr.meeor.nickname.server.config.PluginConfig;
import kr.meeor.nickname.server.display.DisplayNameService;
import kr.meeor.nickname.server.mod.ModMessageService;
import kr.meeor.nickname.server.profile.NicknameConflict;
import kr.meeor.nickname.server.profile.NicknameProfile;
import kr.meeor.nickname.server.profile.NicknameProfileRepository;
import kr.meeor.nickname.server.profile.NicknameResolveResult;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.BiConsumer;

public final class NicknameApplicationService {
    private final NicknameProfileRepository profiles;
    private final ModMessageService modMessages;
    private final DisplayNameService displayNames;
    private volatile PluginConfig config;

    public NicknameApplicationService(NicknameProfileRepository profiles, ModMessageService modMessages, DisplayNameService displayNames, PluginConfig config) {
        this.profiles = profiles;
        this.modMessages = modMessages;
        this.displayNames = displayNames;
        this.config = config;
    }

    public void updateConfig(PluginConfig config) {
        this.config = java.util.Objects.requireNonNull(config, "config");
    }

    public Result setNickname(Player player, String raw) {
        NicknameParser.ParseResult parsed = NicknameParser.parse(raw, config.nicknameTextPolicy());
        if (!parsed.valid()) {
            return Result.failure(parsed.validation().errorKey());
        }

        Optional<NicknameConflict> conflict = profiles.findNicknameConflict(player.getUniqueId(), raw, Bukkit.getOnlinePlayers());
        if (conflict.isPresent()) {
            return Result.failure(conflict.get().type() == NicknameConflict.Type.MINECRAFT_NAME
                    ? "nickname.duplicate_minecraft_name"
                    : "nickname.duplicate_nickname");
        }

        NicknameProfile profile = profiles.touch(player);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        profile.setNicknameRaw(raw);
        return saveAndSync(player, profile, snapshot, "nickname");
    }

    public Result setNickname(UUID ownerUuid, String lastKnownMinecraftName, String raw) {
        NicknameParser.ParseResult parsed = NicknameParser.parse(raw, config.nicknameTextPolicy());
        if (!parsed.valid()) {
            return Result.failure(parsed.validation().errorKey());
        }
        if (ownerUuid == null) {
            return Result.failure("nickname.invalid_player");
        }

        Optional<NicknameConflict> conflict = profiles.findNicknameConflict(ownerUuid, raw, Bukkit.getOnlinePlayers());
        if (conflict.isPresent()) {
            return Result.failure(conflict.get().type() == NicknameConflict.Type.MINECRAFT_NAME
                    ? "nickname.duplicate_minecraft_name"
                    : "nickname.duplicate_nickname");
        }

        NicknameProfile profile = profileForWrite(ownerUuid);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        if (lastKnownMinecraftName != null && !lastKnownMinecraftName.isBlank()) {
            profile.setLastKnownMinecraftName(lastKnownMinecraftName);
        }
        profile.setNicknameRaw(raw);
        return saveAndSyncIfOnline(ownerUuid, profile, snapshot, "nickname");
    }

    public Result setNicknameFromNpc(Player player, String raw, int maxSuccessfulChanges) {
        raw = NicknameRawText.decodeUnicodeEscapes(raw);
        if (raw == null || raw.contains("\n") || raw.contains("\r") || raw.contains("\\n")) {
            return Result.failure("nickname.npc_newline_forbidden");
        }
        if (raw.contains("§") || containsLegacyColorCode(raw) || containsHexColorCode(raw)) {
            return Result.failure("nickname.npc_color_forbidden");
        }

        NicknameProfile profile = profiles.touch(player);
        if (profile.npcSuccessfulChanges() >= maxSuccessfulChanges) {
            return Result.failure("nickname.npc_change_limit");
        }

        NicknameParser.ParseResult parsed = NicknameParser.parsePlainDefault(raw, config.nicknameTextPolicy());
        if (!parsed.valid()) {
            return Result.failure(parsed.validation().errorKey());
        }

        Optional<NicknameConflict> conflict = profiles.findNicknameConflict(player.getUniqueId(), raw, Bukkit.getOnlinePlayers());
        if (conflict.isPresent()) {
            return Result.failure(conflict.get().type() == NicknameConflict.Type.MINECRAFT_NAME
                    ? "nickname.duplicate_minecraft_name"
                    : "nickname.duplicate_nickname");
        }

        NicknameProfile.Snapshot snapshot = profile.snapshot();
        profile.setNicknameRaw(raw);
        profile.incrementNpcSuccessfulChanges();
        return saveAndSync(player, profile, snapshot, "nickname");
    }

    public LookupResult lookup(String query) {
        NicknameResolveResult result = profiles.resolve(query, Bukkit.getOnlinePlayers());
        List<LookupPlayer> matches = result.matches().stream()
                .map(this::toLookupPlayer)
                .flatMap(Optional::stream)
                .toList();
        return new LookupResult(result.status(), matches);
    }

    public List<String> completeLookupCandidates(String query, int limit) {
        return profiles.search(query, Bukkit.getOnlinePlayers(), limit).stream()
                .map(result -> result.nicknameRaw() == null || result.nicknameRaw().isBlank()
                        ? result.minecraftName()
                        : CompletionNormalizer.quoteForCommand(result.nicknameRaw()))
                .filter(value -> value != null && !value.isBlank())
                .distinct()
                .toList();
    }

    public List<String> completeOnlineTargets() {
        java.util.LinkedHashSet<String> suggestions = new java.util.LinkedHashSet<>();
        Bukkit.getOnlinePlayers().stream()
                .sorted(java.util.Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER))
                .forEach(player -> {
                    String customNickname = profiles.findProfile(player.getUniqueId())
                            .map(NicknameProfile::nicknameRaw)
                            .map(CompletionNormalizer::quoteForCommand)
                            .filter(value -> !value.isBlank())
                            .orElse(null);
                    suggestions.add(customNickname == null ? player.getName() : customNickname);
                });
        return List.copyOf(suggestions);
    }

    public Result resetNickname(Player player) {
        return updateWithoutParsing(player, NicknameProfile::setNicknameRaw);
    }

    public Result resetNickname(UUID ownerUuid, String lastKnownMinecraftName) {
        if (ownerUuid == null) {
            return Result.failure("nickname.invalid_player");
        }
        NicknameProfile profile = profileForWrite(ownerUuid);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        if (lastKnownMinecraftName != null && !lastKnownMinecraftName.isBlank()) {
            profile.setLastKnownMinecraftName(lastKnownMinecraftName);
        }
        profile.setNicknameRaw(null);
        return saveAndSyncIfOnline(ownerUuid, profile, snapshot, "nickname");
    }

    public Result setPrefix(Player player, String raw) {
        return update(player, raw, "prefix", NicknameProfile::setPrefixRaw, config.prefixTextPolicy());
    }

    public Result setPrefix(UUID ownerUuid, String lastKnownMinecraftName, String raw) {
        return updateTarget(ownerUuid, lastKnownMinecraftName, raw, "prefix", NicknameProfile::setPrefixRaw, config.prefixTextPolicy());
    }

    public Result resetPrefix(Player player) {
        return updateWithoutParsing(player, NicknameProfile::setPrefixRaw);
    }

    public Result resetPrefix(UUID ownerUuid, String lastKnownMinecraftName) {
        return resetTarget(ownerUuid, lastKnownMinecraftName, "prefix", NicknameProfile::setPrefixRaw);
    }

    public Result setStatus(Player player, String raw) {
        return update(player, raw, "status", NicknameProfile::setStatusRaw, config.statusTextPolicy());
    }

    public Result setStatus(UUID ownerUuid, String lastKnownMinecraftName, String raw) {
        return updateTarget(ownerUuid, lastKnownMinecraftName, raw, "status", NicknameProfile::setStatusRaw, config.statusTextPolicy());
    }

    public Result resetStatus(Player player) {
        return updateWithoutParsing(player, NicknameProfile::setStatusRaw);
    }

    public Result resetStatus(UUID ownerUuid, String lastKnownMinecraftName) {
        return resetTarget(ownerUuid, lastKnownMinecraftName, "status", NicknameProfile::setStatusRaw);
    }

    public VisibilityResult setNicknameVisible(UUID ownerUuid, String lastKnownMinecraftName, VisibilityAction action) {
        return setVisibility(ownerUuid, lastKnownMinecraftName, action, false);
    }

    public VisibilityResult setTitleVisible(UUID ownerUuid, String lastKnownMinecraftName, VisibilityAction action) {
        return setVisibility(ownerUuid, lastKnownMinecraftName, action, true);
    }

    private VisibilityResult setVisibility(UUID ownerUuid, String lastKnownMinecraftName, VisibilityAction action, boolean title) {
        if (ownerUuid == null || action == null) {
            return VisibilityResult.failure("nickname.invalid_player");
        }
        NicknameProfile profile = profileForWrite(ownerUuid);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        touchLastKnownName(profile, lastKnownMinecraftName);
        boolean current = title ? profile.titleVisible() : profile.nicknameVisible();
        boolean enabled = action == VisibilityAction.TOGGLE ? !current : action == VisibilityAction.ON;
        if (title) {
            profile.setTitleVisible(enabled);
        } else {
            profile.setNicknameVisible(enabled);
        }
        Result result = saveAndSyncIfOnline(ownerUuid, profile, snapshot, title ? "title-visible" : "nickname-visible");
        return result.success()
                ? VisibilityResult.success(enabled)
                : VisibilityResult.failure(result.key());
    }

    public Result setStaticColor(Player player, int rgb) {
        return setStaticColor(player.getUniqueId(), player.getName(), rgb, false);
    }

    public Result setStaticColor(UUID ownerUuid, String lastKnownMinecraftName, int rgb, boolean prefix) {
        if (ownerUuid == null) {
            return Result.failure("nickname.invalid_player");
        }
        NicknameProfile profile = profileForWrite(ownerUuid);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        touchLastKnownName(profile, lastKnownMinecraftName);
        int normalized = rgb & 0xFFFFFF;
        boolean changed;
        if (prefix) {
            changed = profile.prefixColorMode() != NicknameColorMode.STATIC
                    || !java.util.Objects.equals(profile.prefixStyleColorRgb(), normalized)
                    || !profile.prefixStyleGradientRgb().isEmpty();
            profile.setPrefixColorMode(NicknameColorMode.STATIC);
            profile.setPrefixStyleColorRgb(normalized);
            profile.setPrefixStyleGradientRgb(List.of());
            profile.setPrefixLineModes(uniformLineModes(lineCount(profile.effectivePrefixRaw(), config.prefixTextPolicy()), new NicknameLineMode(NicknameColorMode.STATIC, NicknameAnimationMode.NONE)));
        } else {
            changed = profile.colorMode() != NicknameColorMode.STATIC
                    || !java.util.Objects.equals(profile.styleColorRgb(), normalized)
                    || !profile.styleGradientRgb().isEmpty();
            profile.setColorMode(NicknameColorMode.STATIC);
            profile.setStyleColorRgb(normalized);
            profile.setStyleGradientRgb(List.of());
            profile.setNicknameLineModes(uniformLineModes(lineCount(profile.nicknameRaw() == null ? profile.lastKnownMinecraftName() : profile.nicknameRaw(), config.nicknameTextPolicy()), new NicknameLineMode(NicknameColorMode.STATIC, NicknameAnimationMode.NONE)));
        }
        changed = changed || !profile.nicknameLineModes().equals(snapshot.nicknameLineModes())
                || !profile.prefixLineModes().equals(snapshot.prefixLineModes());
        if (!changed) {
            return saveOnly(profile, snapshot, "color");
        }
        return saveAndSyncIfOnline(ownerUuid, profile, snapshot, "color");
    }

    public Result setGradientColors(Player player, List<Integer> colorsRgb) {
        return setGradientColors(player.getUniqueId(), player.getName(), colorsRgb, false);
    }

    public Result setGradientColors(UUID ownerUuid, String lastKnownMinecraftName, List<Integer> colorsRgb, boolean prefix) {
        if (colorsRgb == null || colorsRgb.size() < 2 || colorsRgb.size() > 8) {
            return Result.failure("nickname.invalid_gradient_colors");
        }
        if (ownerUuid == null) {
            return Result.failure("nickname.invalid_player");
        }
        List<Integer> normalized = colorsRgb.stream()
                .filter(java.util.Objects::nonNull)
                .map(value -> value & 0xFFFFFF)
                .toList();
        if (normalized.size() < 2 || normalized.size() > 8) {
            return Result.failure("nickname.invalid_gradient_colors");
        }

        NicknameProfile profile = profileForWrite(ownerUuid);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        touchLastKnownName(profile, lastKnownMinecraftName);
        boolean changed;
        if (prefix) {
            changed = profile.prefixColorMode() != NicknameColorMode.GRADIENT
                    || !profile.prefixStyleGradientRgb().equals(normalized)
                    || profile.prefixStyleColorRgb() != null;
            profile.setPrefixColorMode(NicknameColorMode.GRADIENT);
            profile.setPrefixStyleColorRgb(null);
            profile.setPrefixStyleGradientRgb(normalized);
            profile.setPrefixLineModes(uniformLineModes(lineCount(profile.effectivePrefixRaw(), config.prefixTextPolicy()), new NicknameLineMode(NicknameColorMode.GRADIENT, NicknameAnimationMode.NONE)));
        } else {
            changed = profile.colorMode() != NicknameColorMode.GRADIENT
                    || !profile.styleGradientRgb().equals(normalized)
                    || profile.styleColorRgb() != null;
            profile.setColorMode(NicknameColorMode.GRADIENT);
            profile.setStyleColorRgb(null);
            profile.setStyleGradientRgb(normalized);
            profile.setNicknameLineModes(uniformLineModes(lineCount(profile.nicknameRaw() == null ? profile.lastKnownMinecraftName() : profile.nicknameRaw(), config.nicknameTextPolicy()), new NicknameLineMode(NicknameColorMode.GRADIENT, NicknameAnimationMode.NONE)));
        }
        changed = changed || !profile.nicknameLineModes().equals(snapshot.nicknameLineModes())
                || !profile.prefixLineModes().equals(snapshot.prefixLineModes());
        if (!changed) {
            return saveOnly(profile, snapshot, "color");
        }
        return saveAndSyncIfOnline(ownerUuid, profile, snapshot, "color");
    }

    public Result clearColorMode(Player player) {
        return clearColorMode(player.getUniqueId(), player.getName(), false);
    }

    public Result clearColorMode(UUID ownerUuid, String lastKnownMinecraftName, boolean prefix) {
        if (ownerUuid == null) {
            return Result.failure("nickname.invalid_player");
        }
        NicknameProfile profile = profileForWrite(ownerUuid);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        touchLastKnownName(profile, lastKnownMinecraftName);
        boolean changed;
        if (prefix) {
            changed = profile.prefixColorMode() != NicknameColorMode.NONE
                    || profile.prefixAnimationMode() != NicknameAnimationMode.NONE
                    || profile.prefixStyleColorRgb() != null
                    || !profile.prefixStyleGradientRgb().isEmpty();
            profile.setPrefixColorMode(NicknameColorMode.NONE);
            profile.setPrefixAnimationMode(NicknameAnimationMode.NONE);
            profile.setPrefixStyleColorRgb(null);
            profile.setPrefixStyleGradientRgb(List.of());
            profile.setPrefixLineModes(Map.of());
        } else {
            changed = profile.colorMode() != NicknameColorMode.NONE
                    || profile.animationMode() != NicknameAnimationMode.NONE
                    || profile.styleColorRgb() != null
                    || !profile.styleGradientRgb().isEmpty();
            profile.setColorMode(NicknameColorMode.NONE);
            profile.setAnimationMode(NicknameAnimationMode.NONE);
            profile.setStyleColorRgb(null);
            profile.setStyleGradientRgb(List.of());
            profile.setNicknameLineModes(Map.of());
        }
        changed = changed || !profile.nicknameLineModes().equals(snapshot.nicknameLineModes())
                || !profile.prefixLineModes().equals(snapshot.prefixLineModes());
        if (!changed) {
            return saveOnly(profile, snapshot, "color");
        }
        return saveAndSyncIfOnline(ownerUuid, profile, snapshot, "color");
    }

    public Result setNicknameMode(Player player, NicknameColorMode colorMode, NicknameAnimationMode animationMode, String lineSelector) {
        return setNicknameMode(player.getUniqueId(), player.getName(), colorMode, animationMode, lineSelector);
    }

    public Result setNicknameMode(UUID ownerUuid, String lastKnownMinecraftName, NicknameColorMode colorMode, NicknameAnimationMode animationMode, String lineSelector) {
        if (ownerUuid == null) {
            return Result.failure("nickname.invalid_player");
        }
        NicknameProfile profile = profileForWrite(ownerUuid);
        touchLastKnownName(profile, lastKnownMinecraftName);
        String fallbackName = profile.lastKnownMinecraftName() == null ? "" : profile.lastKnownMinecraftName();
        Integer missingLine = firstMissingLine(lineSelector, lineCount(profile.nicknameRaw() == null ? fallbackName : profile.nicknameRaw(), config.nicknameTextPolicy()));
        if (missingLine != null) {
            return Result.failure("nickname.line_missing." + missingLine);
        }
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        int nicknameLineCount = lineCount(profile.nicknameRaw() == null ? fallbackName : profile.nicknameRaw(), config.nicknameTextPolicy());
        profile.setNicknameLineModes(updateLineModes(
                profile.nicknameLineModes(),
                profile.colorMode(),
                profile.animationMode(),
                profile.nicknameLineSelector(),
                nicknameLineCount,
                lineSelector,
                new NicknameLineMode(colorMode, animationMode)
        ));
        boolean changed = profile.colorMode() != colorMode
                || profile.animationMode() != animationMode
                || !profile.nicknameLineSelector().equals(lineSelector)
                || !profile.nicknameLineModes().equals(snapshot.nicknameLineModes());
        profile.setColorMode(colorMode);
        profile.setAnimationMode(animationMode);
        profile.setNicknameLineSelector(lineSelector);
        if (!changed) {
            return saveOnly(profile, snapshot, "mode");
        }
        return saveAndSyncIfOnline(ownerUuid, profile, snapshot, "mode");
    }

    public Result setPrefixMode(Player player, NicknameColorMode colorMode, NicknameAnimationMode animationMode, String lineSelector) {
        return setPrefixMode(player.getUniqueId(), player.getName(), colorMode, animationMode, lineSelector);
    }

    public Result setPrefixMode(UUID ownerUuid, String lastKnownMinecraftName, NicknameColorMode colorMode, NicknameAnimationMode animationMode, String lineSelector) {
        if (ownerUuid == null) {
            return Result.failure("nickname.invalid_player");
        }
        NicknameProfile profile = profileForWrite(ownerUuid);
        touchLastKnownName(profile, lastKnownMinecraftName);
        Integer missingLine = firstMissingLine(lineSelector, lineCount(profile.effectivePrefixRaw(), config.prefixTextPolicy()));
        if (missingLine != null) {
            return Result.failure("nickname.line_missing." + missingLine);
        }
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        int prefixLineCount = lineCount(profile.effectivePrefixRaw(), config.prefixTextPolicy());
        profile.setPrefixLineModes(updateLineModes(
                profile.prefixLineModes(),
                profile.prefixColorMode(),
                profile.prefixAnimationMode(),
                profile.prefixLineSelector(),
                prefixLineCount,
                lineSelector,
                new NicknameLineMode(colorMode, animationMode)
        ));
        boolean changed = profile.prefixColorMode() != colorMode
                || profile.prefixAnimationMode() != animationMode
                || !profile.prefixLineSelector().equals(lineSelector)
                || !profile.prefixLineModes().equals(snapshot.prefixLineModes());
        profile.setPrefixColorMode(colorMode);
        profile.setPrefixAnimationMode(animationMode);
        profile.setPrefixLineSelector(lineSelector);
        if (!changed) {
            return saveOnly(profile, snapshot, "mode");
        }
        return saveAndSyncIfOnline(ownerUuid, profile, snapshot, "mode");
    }

    public Result setAnimationMode(Player player, NicknameAnimationMode animationMode) {
        NicknameProfile profile = profiles.touch(player);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        if (animationMode == NicknameAnimationMode.NONE) {
            boolean animatedColor = profile.colorMode() == NicknameColorMode.RAINBOW || profile.colorMode() == NicknameColorMode.ANIMATED_GRADIENT;
            boolean changed = profile.animationMode() != NicknameAnimationMode.NONE || animatedColor;
            profile.setAnimationMode(NicknameAnimationMode.NONE);
            if (animatedColor) {
                profile.setColorMode(NicknameColorMode.NONE);
            }
            if (!changed) {
                return saveOnly(profile, snapshot, "animation");
            }
            return saveAndSync(player, profile, snapshot, "animation");
        }
        if (profile.animationMode() == animationMode) {
            return saveOnly(profile, snapshot, "animation");
        }
        profile.setAnimationMode(animationMode);
        return saveAndSync(player, profile, snapshot, "animation");
    }

    public Result setExternalPrefix(Player player, String source, String raw) {
        if (source == null || source.isBlank()) {
            return Result.failure("nickname.invalid_source");
        }
        return setPrefix(player, raw);
    }

    public Result setExternalPrefix(UUID ownerUuid, String source, String raw) {
        if (source == null || source.isBlank()) {
            return Result.failure("nickname.invalid_source");
        }
        return update(ownerUuid, raw, "prefix", NicknameProfile::setPrefixRaw, config.prefixTextPolicy());
    }

    public Result clearExternalPrefix(Player player, String source) {
        if (source == null || source.isBlank()) {
            return Result.failure("nickname.invalid_source");
        }
        return resetPrefix(player);
    }

    public Result clearExternalPrefix(UUID ownerUuid, String source) {
        if (source == null || source.isBlank()) {
            return Result.failure("nickname.invalid_source");
        }
        return updateWithoutParsing(ownerUuid, NicknameProfile::setPrefixRaw);
    }

    public Result setExternalStatus(Player player, String source, String raw) {
        return updateExternal(player, source, raw, "status", NicknameProfile::setStatusSlot);
    }

    public Result setExternalStatus(UUID ownerUuid, String source, String raw) {
        return updateExternal(ownerUuid, source, raw, "status", NicknameProfile::setStatusSlot);
    }

    public Result clearExternalStatus(Player player, String source) {
        return updateExternalWithoutParsing(player, source, NicknameProfile::removeStatusSlot);
    }

    public Result clearExternalStatus(UUID ownerUuid, String source) {
        return updateExternalWithoutParsing(ownerUuid, source, NicknameProfile::removeStatusSlot);
    }

    public void removeExternalSourceForAll(String source) {
        for (java.util.UUID ownerUuid : profiles.removeExternalSource(source)) {
            Player player = Bukkit.getPlayer(ownerUuid);
            if (player != null) {
                displayNames.refresh(player);
                modMessages.broadcastPlayer(player);
            }
        }
    }

    private Result update(Player player, String raw, String fieldName, BiConsumer<NicknameProfile, String> writer) {
        return update(player, raw, fieldName, writer, NicknameTextPolicy.defaults());
    }

    private Result update(Player player, String raw, String fieldName, BiConsumer<NicknameProfile, String> writer, NicknameTextPolicy policy) {
        NicknameParser.ParseResult parsed = NicknameParser.parse(raw, policy);
        if (!parsed.valid()) {
            return Result.failure(parsed.validation().errorKey());
        }

        NicknameProfile profile = profiles.touch(player);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        writer.accept(profile, raw);
        return saveAndSync(player, profile, snapshot, fieldName);
    }

    private Result update(UUID ownerUuid, String raw, String fieldName, BiConsumer<NicknameProfile, String> writer) {
        return update(ownerUuid, raw, fieldName, writer, NicknameTextPolicy.defaults());
    }

    private Result update(UUID ownerUuid, String raw, String fieldName, BiConsumer<NicknameProfile, String> writer, NicknameTextPolicy policy) {
        NicknameParser.ParseResult parsed = NicknameParser.parse(raw, policy);
        if (!parsed.valid()) {
            return Result.failure(parsed.validation().errorKey());
        }
        if (ownerUuid == null) {
            return Result.failure("nickname.invalid_source");
        }

        NicknameProfile profile = profileForWrite(ownerUuid);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        writer.accept(profile, raw);
        return saveAndSyncIfOnline(ownerUuid, profile, snapshot, fieldName);
    }

    private Result updateTarget(
            UUID ownerUuid,
            String lastKnownMinecraftName,
            String raw,
            String fieldName,
            BiConsumer<NicknameProfile, String> writer,
            NicknameTextPolicy policy
    ) {
        NicknameParser.ParseResult parsed = NicknameParser.parse(raw, policy);
        if (!parsed.valid()) {
            return Result.failure(parsed.validation().errorKey());
        }
        if (ownerUuid == null) {
            return Result.failure("nickname.invalid_player");
        }
        NicknameProfile profile = profileForWrite(ownerUuid);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        touchLastKnownName(profile, lastKnownMinecraftName);
        writer.accept(profile, raw);
        return saveAndSyncIfOnline(ownerUuid, profile, snapshot, fieldName);
    }

    private Result resetTarget(UUID ownerUuid, String lastKnownMinecraftName, String fieldName, BiConsumer<NicknameProfile, String> writer) {
        if (ownerUuid == null) {
            return Result.failure("nickname.invalid_player");
        }
        NicknameProfile profile = profileForWrite(ownerUuid);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        touchLastKnownName(profile, lastKnownMinecraftName);
        writer.accept(profile, null);
        return saveAndSyncIfOnline(ownerUuid, profile, snapshot, fieldName);
    }

    private Result updateExternal(Player player, String source, String raw, String fieldName, ExternalWriter writer) {
        NicknameParser.ParseResult parsed = NicknameParser.parse(raw, config.statusTextPolicy());
        if (!parsed.valid()) {
            return Result.failure(parsed.validation().errorKey());
        }
        if (source == null || source.isBlank()) {
            return Result.failure("nickname.invalid_source");
        }

        NicknameProfile profile = profiles.touch(player);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        boolean changed = writer.write(profile, source, raw);
        if (!changed) {
            return saveOnly(profile, snapshot, fieldName);
        }
        return saveAndSync(player, profile, snapshot, fieldName);
    }

    private Result updateExternal(UUID ownerUuid, String source, String raw, String fieldName, ExternalWriter writer) {
        NicknameParser.ParseResult parsed = NicknameParser.parse(raw, config.statusTextPolicy());
        if (!parsed.valid()) {
            return Result.failure(parsed.validation().errorKey());
        }
        if (ownerUuid == null || source == null || source.isBlank()) {
            return Result.failure("nickname.invalid_source");
        }

        NicknameProfile profile = profileForWrite(ownerUuid);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        boolean changed = writer.write(profile, source, raw);
        if (!changed) {
            return saveOnly(profile, snapshot, fieldName);
        }
        return saveAndSyncIfOnline(ownerUuid, profile, snapshot, fieldName);
    }

    private Result updateExternalWithoutParsing(Player player, String source, ExternalRemover remover) {
        if (source == null || source.isBlank()) {
            return Result.failure("nickname.invalid_source");
        }

        NicknameProfile profile = profiles.touch(player);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        boolean changed = remover.remove(profile, source);
        if (!changed) {
            return saveOnly(profile, snapshot, "");
        }
        return saveAndSync(player, profile, snapshot, "");
    }

    private Result updateExternalWithoutParsing(UUID ownerUuid, String source, ExternalRemover remover) {
        if (ownerUuid == null || source == null || source.isBlank()) {
            return Result.failure("nickname.invalid_source");
        }

        NicknameProfile profile = profileForWrite(ownerUuid);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        boolean changed = remover.remove(profile, source);
        if (!changed) {
            return saveOnly(profile, snapshot, "");
        }
        return saveAndSyncIfOnline(ownerUuid, profile, snapshot, "");
    }

    private Result updateWithoutParsing(Player player, BiConsumer<NicknameProfile, String> writer) {
        NicknameProfile profile = profiles.touch(player);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        writer.accept(profile, null);
        return saveAndSync(player, profile, snapshot, "");
    }

    private Result updateWithoutParsing(UUID ownerUuid, BiConsumer<NicknameProfile, String> writer) {
        if (ownerUuid == null) {
            return Result.failure("nickname.invalid_source");
        }

        NicknameProfile profile = profileForWrite(ownerUuid);
        NicknameProfile.Snapshot snapshot = profile.snapshot();
        writer.accept(profile, null);
        return saveAndSyncIfOnline(ownerUuid, profile, snapshot, "");
    }

    private Result saveAndSync(Player player, NicknameProfile profile, NicknameProfile.Snapshot snapshot, String fieldName) {
        if (!profiles.saveDirty()) {
            profile.restore(snapshot);
            return Result.failure("nickname.save_failed");
        }
        displayNames.refresh(player);
        modMessages.broadcastPlayer(player);
        return Result.success(fieldName);
    }

    private Result saveAndSyncIfOnline(UUID ownerUuid, NicknameProfile profile, NicknameProfile.Snapshot snapshot, String fieldName) {
        if (!profiles.saveDirty()) {
            profile.restore(snapshot);
            return Result.failure("nickname.save_failed");
        }
        Player player = Bukkit.getPlayer(ownerUuid);
        if (player != null) {
            displayNames.refresh(player);
            modMessages.broadcastPlayer(player);
        }
        return Result.success(fieldName);
    }

    private Result saveOnly(NicknameProfile profile, NicknameProfile.Snapshot snapshot, String fieldName) {
        if (!profiles.saveDirty()) {
            profile.restore(snapshot);
            return Result.failure("nickname.save_failed");
        }
        return Result.success(fieldName);
    }

    private Optional<LookupPlayer> toLookupPlayer(UUID ownerUuid) {
        Player online = Bukkit.getPlayer(ownerUuid);
        return profiles.findProfile(ownerUuid)
                .map(profile -> new LookupPlayer(
                        ownerUuid,
                        online == null ? nullToEmpty(profile.lastKnownMinecraftName()) : online.getName(),
                        profile.nicknameRaw()
                ))
                .or(() -> Optional.ofNullable(online).map(player -> new LookupPlayer(player.getUniqueId(), player.getName(), null)));
    }

    private static boolean containsLegacyColorCode(String raw) {
        for (int i = 0; i + 1 < raw.length(); i++) {
            if (raw.charAt(i) == '&' && isLegacyColorChar(raw.charAt(i + 1))) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsHexColorCode(String raw) {
        for (int i = 0; i + 7 <= raw.length(); i++) {
            if (raw.charAt(i) == '&' && raw.charAt(i + 1) == '#') {
                boolean hex = true;
                for (int j = i + 2; j < i + 8; j++) {
                    if (!isHexChar(raw.charAt(j))) {
                        hex = false;
                        break;
                    }
                }
                if (hex) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isLegacyColorChar(char value) {
        char lower = Character.toLowerCase(value);
        return (lower >= '0' && lower <= '9') || (lower >= 'a' && lower <= 'f') || (lower >= 'k' && lower <= 'o') || lower == 'r';
    }

    private static boolean isHexChar(char value) {
        return (value >= '0' && value <= '9') || (value >= 'a' && value <= 'f') || (value >= 'A' && value <= 'F');
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private NicknameProfile profileForWrite(UUID ownerUuid) {
        Player online = Bukkit.getPlayer(ownerUuid);
        return online == null ? profiles.profile(ownerUuid) : profiles.touch(online);
    }

    private static void touchLastKnownName(NicknameProfile profile, String lastKnownMinecraftName) {
        if (lastKnownMinecraftName != null && !lastKnownMinecraftName.isBlank()) {
            profile.setLastKnownMinecraftName(lastKnownMinecraftName);
        }
    }

    private static int lineCount(String raw, NicknameTextPolicy policy) {
        if (raw == null || raw.isBlank()) {
            return 0;
        }
        NicknameParser.ParseResult parsed = NicknameParser.parse(raw, policy);
        return parsed.valid() ? parsed.lines().size() : 0;
    }

    private static Integer firstMissingLine(String selector, int lineCount) {
        if (selector == null || selector.isBlank() || "all".equalsIgnoreCase(selector)) {
            return null;
        }
        String normalized = selector.replace(" ", "");
        for (String part : normalized.split(",")) {
            int rangeIndex = part.indexOf("..");
            if (rangeIndex > 0) {
                Integer start = positiveInteger(part.substring(0, rangeIndex));
                Integer end = positiveInteger(part.substring(rangeIndex + 2));
                if (start != null && start > lineCount) {
                    return start;
                }
                if (end != null && end > lineCount) {
                    return end;
                }
                continue;
            }
            Integer line = positiveInteger(part);
            if (line != null && line > lineCount) {
                return line;
            }
        }
        return null;
    }

    private static boolean isAllLines(String selector) {
        return selector == null || selector.isBlank() || "all".equalsIgnoreCase(selector);
    }

    private static String subtractLines(String currentSelector, String disabledSelector, int lineCount) {
        Set<Integer> remaining = selectedLines(currentSelector, lineCount);
        remaining.removeAll(selectedLines(disabledSelector, lineCount));
        if (remaining.isEmpty()) {
            return null;
        }
        if (remaining.size() == lineCount) {
            return "all";
        }
        return remaining.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
    }

    private static Map<Integer, NicknameLineMode> uniformLineModes(int lineCount, NicknameLineMode mode) {
        Map<Integer, NicknameLineMode> modes = new LinkedHashMap<>();
        for (int line = 1; line <= lineCount; line++) {
            modes.put(line, mode);
        }
        return modes;
    }

    private static Map<Integer, NicknameLineMode> updateLineModes(
            Map<Integer, NicknameLineMode> currentModes,
            NicknameColorMode legacyColorMode,
            NicknameAnimationMode legacyAnimationMode,
            String legacySelector,
            int lineCount,
            String targetSelector,
            NicknameLineMode nextMode
    ) {
        Map<Integer, NicknameLineMode> modes = new LinkedHashMap<>();
        Set<Integer> legacyLines = selectedLines(legacySelector, lineCount);
        NicknameLineMode legacyMode = new NicknameLineMode(legacyColorMode, legacyAnimationMode);
        for (int line = 1; line <= lineCount; line++) {
            NicknameLineMode fallback = legacyLines.contains(line) ? legacyMode : NicknameLineMode.NONE;
            modes.put(line, currentModes.getOrDefault(line, fallback));
        }
        for (Integer line : selectedLines(targetSelector, lineCount)) {
            modes.put(line, nextMode);
        }
        return modes;
    }

    private static Set<Integer> selectedLines(String selector, int lineCount) {
        Set<Integer> lines = new TreeSet<>();
        if (isAllLines(selector)) {
            for (int line = 1; line <= lineCount; line++) {
                lines.add(line);
            }
            return lines;
        }
        String normalized = selector.replace(" ", "");
        for (String part : normalized.split(",")) {
            int rangeIndex = part.indexOf("..");
            if (rangeIndex > 0) {
                Integer start = positiveInteger(part.substring(0, rangeIndex));
                Integer end = positiveInteger(part.substring(rangeIndex + 2));
                if (start != null && end != null) {
                    for (int line = Math.min(start, end); line <= Math.max(start, end); line++) {
                        if (line <= lineCount) {
                            lines.add(line);
                        }
                    }
                }
                continue;
            }
            Integer line = positiveInteger(part);
            if (line != null && line <= lineCount) {
                lines.add(line);
            }
        }
        return lines;
    }

    private static Integer positiveInteger(String raw) {
        try {
            int value = Integer.parseInt(raw);
            return value > 0 ? value : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public record Result(boolean success, String key) {
        public static Result success(String key) {
            return new Result(true, key);
        }

        public static Result failure(String key) {
            return new Result(false, key);
        }
    }

    public enum VisibilityAction {
        ON,
        OFF,
        TOGGLE
    }

    public record VisibilityResult(boolean success, String key, boolean enabled) {
        public static VisibilityResult success(boolean enabled) {
            return new VisibilityResult(true, "", enabled);
        }

        public static VisibilityResult failure(String key) {
            return new VisibilityResult(false, key, false);
        }
    }

    public record LookupResult(NicknameResolveResult.Status status, List<LookupPlayer> matches) {
    }

    public record LookupPlayer(UUID ownerUuid, String minecraftName, String nicknameRaw) {
    }

    @FunctionalInterface
    private interface ExternalWriter {
        boolean write(NicknameProfile profile, String source, String raw);
    }

    @FunctionalInterface
    private interface ExternalRemover {
        boolean remove(NicknameProfile profile, String source);
    }
}
