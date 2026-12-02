package kr.meeor.nickname.server.profile;

import kr.meeor.nickname.common.text.NicknameRawText;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class PrefixStatusSlots {
    private final Map<String, String> slots = new LinkedHashMap<>();

    public Map<String, String> values() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(slots));
    }

    public void replaceAll(Map<String, String> values) {
        slots.clear();
        values.entrySet().stream()
                .filter(entry -> entry.getKey() != null && !entry.getKey().isBlank())
                .filter(entry -> entry.getValue() != null && !entry.getValue().isBlank())
                .sorted(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER))
                .forEach(entry -> slots.put(normalizeSource(entry.getKey()), NicknameRawText.decodeUnicodeEscapes(entry.getValue())));
    }

    public boolean set(String source, String raw) {
        String normalizedSource = normalizeSource(source);
        if (normalizedSource.isEmpty()) {
            return false;
        }
        if (raw == null || raw.isBlank()) {
            return slots.remove(normalizedSource) != null;
        }
        String decodedRaw = NicknameRawText.decodeUnicodeEscapes(raw);
        String previous = slots.put(normalizedSource, decodedRaw);
        return !decodedRaw.equals(previous);
    }

    public boolean remove(String source) {
        return slots.remove(normalizeSource(source)) != null;
    }

    public boolean empty() {
        return slots.isEmpty();
    }

    private static String normalizeSource(String source) {
        return source == null ? "" : source.trim().toLowerCase();
    }
}
