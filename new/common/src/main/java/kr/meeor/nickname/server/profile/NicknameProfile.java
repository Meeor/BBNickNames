package kr.meeor.nickname.server.profile;

import kr.meeor.nickname.common.text.NicknameAnimationMode;
import kr.meeor.nickname.common.text.NicknameColorMode;
import kr.meeor.nickname.common.text.NicknameRawText;
import kr.meeor.nickname.common.sync.NicknameLineMode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class NicknameProfile {
    private final UUID ownerUuid;
    private String lastKnownMinecraftName;
    private String nicknameRaw;
    private String prefixRaw;
    private String statusRaw;
    private final PrefixStatusSlots prefixSlots = new PrefixStatusSlots();
    private final PrefixStatusSlots statusSlots = new PrefixStatusSlots();
    private boolean nicknameVisible = true;
    private boolean titleVisible = true;
    private boolean overheadEnabled = true;
    private boolean tabEnabled = true;
    private boolean chatEnabled = true;
    private NicknameColorMode colorMode = NicknameColorMode.NONE;
    private NicknameAnimationMode animationMode = NicknameAnimationMode.NONE;
    private String nicknameLineSelector = "all";
    private Map<Integer, NicknameLineMode> nicknameLineModes = Map.of();
    private Integer styleColorRgb;
    private List<Integer> styleGradientRgb = List.of();
    private NicknameColorMode prefixColorMode = NicknameColorMode.NONE;
    private NicknameAnimationMode prefixAnimationMode = NicknameAnimationMode.NONE;
    private String prefixLineSelector = "all";
    private Map<Integer, NicknameLineMode> prefixLineModes = Map.of();
    private Integer prefixStyleColorRgb;
    private List<Integer> prefixStyleGradientRgb = List.of();
    private int npcSuccessfulChanges;
    private long revision;
    private boolean dirty;

    public NicknameProfile(UUID ownerUuid) {
        this.ownerUuid = Objects.requireNonNull(ownerUuid, "ownerUuid");
    }

    public UUID ownerUuid() {
        return ownerUuid;
    }

    public String lastKnownMinecraftName() {
        return lastKnownMinecraftName;
    }

    public void setLastKnownMinecraftName(String lastKnownMinecraftName) {
        if (!Objects.equals(this.lastKnownMinecraftName, lastKnownMinecraftName)) {
            this.lastKnownMinecraftName = lastKnownMinecraftName;
            touch();
        }
    }

    public String nicknameRaw() {
        return nicknameRaw;
    }

    public void setNicknameRaw(String nicknameRaw) {
        String next = blankToNull(NicknameRawText.decodeUnicodeEscapes(nicknameRaw));
        if (!Objects.equals(this.nicknameRaw, next)) {
            this.nicknameRaw = next;
            touch();
        }
    }

    public String prefixRaw() {
        return prefixRaw;
    }

    public String effectivePrefixRaw() {
        return prefixRaw;
    }

    public void setPrefixRaw(String prefixRaw) {
        String next = blankToNull(NicknameRawText.decodeUnicodeEscapes(prefixRaw));
        if (!Objects.equals(this.prefixRaw, next)) {
            this.prefixRaw = next;
            touch();
        }
    }

    public String statusRaw() {
        return statusRaw;
    }

    public String effectiveStatusRaw() {
        if (statusRaw != null) {
            return statusRaw;
        }
        return joinedSlots(statusSlots.values());
    }

    public void setStatusRaw(String statusRaw) {
        String next = blankToNull(NicknameRawText.decodeUnicodeEscapes(statusRaw));
        if (!Objects.equals(this.statusRaw, next)) {
            this.statusRaw = next;
            touch();
        }
    }

    public boolean overheadEnabled() {
        return overheadEnabled;
    }

    public boolean nicknameVisible() {
        return nicknameVisible;
    }

    public void setNicknameVisible(boolean nicknameVisible) {
        if (this.nicknameVisible != nicknameVisible) {
            this.nicknameVisible = nicknameVisible;
            touch();
        }
    }

    public boolean titleVisible() {
        return titleVisible;
    }

    public void setTitleVisible(boolean titleVisible) {
        if (this.titleVisible != titleVisible) {
            this.titleVisible = titleVisible;
            touch();
        }
    }

    public void setOverheadEnabled(boolean overheadEnabled) {
        if (this.overheadEnabled != overheadEnabled) {
            this.overheadEnabled = overheadEnabled;
            touch();
        }
    }

    public boolean tabEnabled() {
        return tabEnabled;
    }

    public void setTabEnabled(boolean tabEnabled) {
        if (this.tabEnabled != tabEnabled) {
            this.tabEnabled = tabEnabled;
            touch();
        }
    }

    public boolean chatEnabled() {
        return chatEnabled;
    }

    public void setChatEnabled(boolean chatEnabled) {
        if (this.chatEnabled != chatEnabled) {
            this.chatEnabled = chatEnabled;
            touch();
        }
    }

    public NicknameColorMode colorMode() {
        return colorMode;
    }

    public void setColorMode(NicknameColorMode colorMode) {
        NicknameColorMode next = colorMode == null ? NicknameColorMode.NONE : colorMode;
        if (this.colorMode != next) {
            this.colorMode = next;
            touch();
        }
    }

    public int styleColorRgb(int fallbackRgb) {
        return styleColorRgb == null ? fallbackRgb : styleColorRgb;
    }

    public Integer styleColorRgb() {
        return styleColorRgb;
    }

    public void setStyleColorRgb(Integer styleColorRgb) {
        Integer next = styleColorRgb == null ? null : styleColorRgb & 0xFFFFFF;
        if (!Objects.equals(this.styleColorRgb, next)) {
            this.styleColorRgb = next;
            touch();
        }
    }

    public List<Integer> styleGradientRgb() {
        return styleGradientRgb;
    }

    public void setStyleGradientRgb(List<Integer> styleGradientRgb) {
        List<Integer> next = styleGradientRgb == null
                ? List.of()
                : styleGradientRgb.stream()
                        .filter(Objects::nonNull)
                        .map(value -> value & 0xFFFFFF)
                        .limit(8)
                        .toList();
        if (!Objects.equals(this.styleGradientRgb, next)) {
            this.styleGradientRgb = next;
            touch();
        }
    }

    public NicknameAnimationMode animationMode() {
        return animationMode;
    }

    public void setAnimationMode(NicknameAnimationMode animationMode) {
        NicknameAnimationMode next = animationMode == null ? NicknameAnimationMode.NONE : animationMode;
        if (this.animationMode != next) {
            this.animationMode = next;
            touch();
        }
    }

    public String nicknameLineSelector() {
        return nicknameLineSelector;
    }

    public void setNicknameLineSelector(String nicknameLineSelector) {
        String next = normalizeLineSelector(nicknameLineSelector);
        if (!Objects.equals(this.nicknameLineSelector, next)) {
            this.nicknameLineSelector = next;
            touch();
        }
    }

    public Map<Integer, NicknameLineMode> nicknameLineModes() {
        return nicknameLineModes;
    }

    public void setNicknameLineModes(Map<Integer, NicknameLineMode> modes) {
        Map<Integer, NicknameLineMode> next = normalizeLineModes(modes);
        if (!Objects.equals(this.nicknameLineModes, next)) {
            this.nicknameLineModes = next;
            touch();
        }
    }

    public NicknameColorMode prefixColorMode() {
        return prefixColorMode;
    }

    public void setPrefixColorMode(NicknameColorMode prefixColorMode) {
        NicknameColorMode next = prefixColorMode == null ? NicknameColorMode.NONE : prefixColorMode;
        if (this.prefixColorMode != next) {
            this.prefixColorMode = next;
            touch();
        }
    }

    public NicknameAnimationMode prefixAnimationMode() {
        return prefixAnimationMode;
    }

    public void setPrefixAnimationMode(NicknameAnimationMode prefixAnimationMode) {
        NicknameAnimationMode next = prefixAnimationMode == null ? NicknameAnimationMode.NONE : prefixAnimationMode;
        if (this.prefixAnimationMode != next) {
            this.prefixAnimationMode = next;
            touch();
        }
    }

    public String prefixLineSelector() {
        return prefixLineSelector;
    }

    public void setPrefixLineSelector(String prefixLineSelector) {
        String next = normalizeLineSelector(prefixLineSelector);
        if (!Objects.equals(this.prefixLineSelector, next)) {
            this.prefixLineSelector = next;
            touch();
        }
    }

    public Map<Integer, NicknameLineMode> prefixLineModes() {
        return prefixLineModes;
    }

    public void setPrefixLineModes(Map<Integer, NicknameLineMode> modes) {
        Map<Integer, NicknameLineMode> next = normalizeLineModes(modes);
        if (!Objects.equals(this.prefixLineModes, next)) {
            this.prefixLineModes = next;
            touch();
        }
    }

    public int prefixStyleColorRgb(int fallbackRgb) {
        return prefixStyleColorRgb == null ? fallbackRgb : prefixStyleColorRgb;
    }

    public Integer prefixStyleColorRgb() {
        return prefixStyleColorRgb;
    }

    public void setPrefixStyleColorRgb(Integer prefixStyleColorRgb) {
        Integer next = prefixStyleColorRgb == null ? null : prefixStyleColorRgb & 0xFFFFFF;
        if (!Objects.equals(this.prefixStyleColorRgb, next)) {
            this.prefixStyleColorRgb = next;
            touch();
        }
    }

    public List<Integer> prefixStyleGradientRgb() {
        return prefixStyleGradientRgb;
    }

    public void setPrefixStyleGradientRgb(List<Integer> prefixStyleGradientRgb) {
        List<Integer> next = prefixStyleGradientRgb == null
                ? List.of()
                : prefixStyleGradientRgb.stream()
                        .filter(Objects::nonNull)
                        .map(value -> value & 0xFFFFFF)
                        .limit(8)
                        .toList();
        if (!Objects.equals(this.prefixStyleGradientRgb, next)) {
            this.prefixStyleGradientRgb = next;
            touch();
        }
    }

    public int npcSuccessfulChanges() {
        return npcSuccessfulChanges;
    }

    public void setNpcSuccessfulChanges(int npcSuccessfulChanges) {
        int next = Math.max(0, npcSuccessfulChanges);
        if (this.npcSuccessfulChanges != next) {
            this.npcSuccessfulChanges = next;
            touch();
        }
    }

    public void incrementNpcSuccessfulChanges() {
        setNpcSuccessfulChanges(npcSuccessfulChanges + 1);
    }

    public long revision() {
        return revision;
    }

    public void setRevision(long revision) {
        this.revision = Math.max(0L, revision);
    }

    public boolean dirty() {
        return dirty;
    }

    public Snapshot snapshot() {
        return new Snapshot(nicknameRaw, prefixRaw, statusRaw, prefixSlots.values(), statusSlots.values(), nicknameVisible, titleVisible, overheadEnabled, tabEnabled, chatEnabled, colorMode, animationMode, nicknameLineSelector, nicknameLineModes, styleColorRgb, styleGradientRgb, prefixColorMode, prefixAnimationMode, prefixLineSelector, prefixLineModes, prefixStyleColorRgb, prefixStyleGradientRgb, npcSuccessfulChanges, revision, dirty);
    }

    public void restore(Snapshot snapshot) {
        this.nicknameRaw = snapshot.nicknameRaw;
        this.prefixRaw = snapshot.prefixRaw;
        this.statusRaw = snapshot.statusRaw;
        this.prefixSlots.replaceAll(snapshot.prefixSlots);
        this.statusSlots.replaceAll(snapshot.statusSlots);
        this.nicknameVisible = snapshot.nicknameVisible;
        this.titleVisible = snapshot.titleVisible;
        this.overheadEnabled = snapshot.overheadEnabled;
        this.tabEnabled = snapshot.tabEnabled;
        this.chatEnabled = snapshot.chatEnabled;
        this.colorMode = snapshot.colorMode;
        this.animationMode = snapshot.animationMode;
        this.nicknameLineSelector = snapshot.nicknameLineSelector;
        this.nicknameLineModes = snapshot.nicknameLineModes;
        this.styleColorRgb = snapshot.styleColorRgb;
        this.styleGradientRgb = snapshot.styleGradientRgb;
        this.prefixColorMode = snapshot.prefixColorMode;
        this.prefixAnimationMode = snapshot.prefixAnimationMode;
        this.prefixLineSelector = snapshot.prefixLineSelector;
        this.prefixLineModes = snapshot.prefixLineModes;
        this.prefixStyleColorRgb = snapshot.prefixStyleColorRgb;
        this.prefixStyleGradientRgb = snapshot.prefixStyleGradientRgb;
        this.npcSuccessfulChanges = snapshot.npcSuccessfulChanges;
        this.revision = snapshot.revision;
        this.dirty = snapshot.dirty;
    }

    public Map<String, String> prefixSlots() {
        return prefixSlots.values();
    }

    public void replacePrefixSlots(Map<String, String> slots) {
        this.prefixSlots.replaceAll(slots);
    }

    public boolean setPrefixSlot(String source, String raw) {
        boolean changed = prefixSlots.set(source, raw);
        if (changed) {
            touch();
        }
        return changed;
    }

    public boolean removePrefixSlot(String source) {
        boolean changed = prefixSlots.remove(source);
        if (changed) {
            touch();
        }
        return changed;
    }

    public Map<String, String> statusSlots() {
        return statusSlots.values();
    }

    public void replaceStatusSlots(Map<String, String> slots) {
        this.statusSlots.replaceAll(slots);
    }

    public boolean setStatusSlot(String source, String raw) {
        boolean changed = statusSlots.set(source, raw);
        if (changed) {
            touch();
        }
        return changed;
    }

    public boolean removeStatusSlot(String source) {
        boolean changed = statusSlots.remove(source);
        if (changed) {
            touch();
        }
        return changed;
    }

    public void markClean() {
        this.dirty = false;
    }

    public void markDirty() {
        touch();
    }

    private void touch() {
        revision++;
        dirty = true;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static String normalizeLineSelector(String value) {
        return value == null || value.isBlank() ? "all" : value.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private static Map<Integer, NicknameLineMode> normalizeLineModes(Map<Integer, NicknameLineMode> modes) {
        if (modes == null || modes.isEmpty()) {
            return Map.of();
        }
        Map<Integer, NicknameLineMode> normalized = new LinkedHashMap<>();
        modes.entrySet().stream()
                .filter(entry -> entry.getKey() != null && entry.getKey() > 0 && entry.getValue() != null)
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> normalized.put(entry.getKey(), entry.getValue()));
        return Map.copyOf(normalized);
    }

    private static String joinedSlots(Map<String, String> slots) {
        if (slots.isEmpty()) {
            return null;
        }
        return String.join(" ", slots.values());
    }

    public record Snapshot(
            String nicknameRaw,
            String prefixRaw,
            String statusRaw,
            Map<String, String> prefixSlots,
            Map<String, String> statusSlots,
            boolean nicknameVisible,
            boolean titleVisible,
            boolean overheadEnabled,
            boolean tabEnabled,
            boolean chatEnabled,
            NicknameColorMode colorMode,
            NicknameAnimationMode animationMode,
            String nicknameLineSelector,
            Map<Integer, NicknameLineMode> nicknameLineModes,
            Integer styleColorRgb,
            List<Integer> styleGradientRgb,
            NicknameColorMode prefixColorMode,
            NicknameAnimationMode prefixAnimationMode,
            String prefixLineSelector,
            Map<Integer, NicknameLineMode> prefixLineModes,
            Integer prefixStyleColorRgb,
            List<Integer> prefixStyleGradientRgb,
            int npcSuccessfulChanges,
            long revision,
            boolean dirty
    ) {
        public Snapshot {
            prefixSlots = Map.copyOf(prefixSlots);
            statusSlots = Map.copyOf(statusSlots);
            nicknameLineModes = nicknameLineModes == null ? Map.of() : Map.copyOf(nicknameLineModes);
            styleGradientRgb = styleGradientRgb == null ? List.of() : List.copyOf(styleGradientRgb);
            prefixStyleGradientRgb = prefixStyleGradientRgb == null ? List.of() : List.copyOf(prefixStyleGradientRgb);
            prefixLineModes = prefixLineModes == null ? Map.of() : Map.copyOf(prefixLineModes);
        }
    }
}
