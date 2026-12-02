package kr.meeor.nickname.fabric.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import kr.meeor.nickname.common.text.NicknameTextPolicy;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public record FabricSettings(
        boolean requireClientMod, String expectedModVersion, int handshakeTimeoutTicks, int probeIntervalTicks,
        boolean overheadEnabled, boolean tabEnabled, boolean chatEnabled,
        String overheadPrefixNicknameSeparator, String tabSeparator, String chatSeparator,
        int minVisibleLength, int maxVisibleLength, int nicknameMaxLines, int prefixMaxLines, int statusMaxLines,
        boolean allowSectionSign, String npcDisplayName, int npcMaxSuccessfulChanges
) {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static FabricSettings defaults() {
        return new FabricSettings(true, "1.0.0", 600, 20,
                true, true, true, " ", " ", " ", 1, 32, 3, 2, 2,
                false, "닉네임 변경", 1);
    }

    static FabricSettings load(Path path) throws IOException {
        JsonObject values = GSON.toJsonTree(defaults()).getAsJsonObject();
        if (Files.notExists(path)) {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(values) + System.lineSeparator(), StandardOpenOption.CREATE_NEW);
            return defaults();
        }
        try (Reader reader = Files.newBufferedReader(path); JsonReader json = FabricServerPlatform.strictJsonReader(reader)) {
            JsonObject input = GSON.getAdapter(JsonObject.class).read(json);
            if (input == null || json.peek() != JsonToken.END_DOCUMENT) {
                throw new IOException("config.json must contain a JSON object");
            }
            input.entrySet().forEach(entry -> values.add(entry.getKey(), entry.getValue()));
            FabricSettings settings = GSON.fromJson(values, FabricSettings.class);
            settings.validate();
            return settings;
        } catch (JsonParseException | IllegalArgumentException exception) {
            throw new IOException("Invalid BBNickNames config.json", exception);
        }
    }

    private void validate() {
        if (expectedModVersion == null || npcDisplayName == null
                || handshakeTimeoutTicks < 1 || probeIntervalTicks < 1 || npcMaxSuccessfulChanges < 0
                || minVisibleLength < 1 || maxVisibleLength < minVisibleLength || maxVisibleLength > 64
                || !validLines(nicknameMaxLines) || !validLines(prefixMaxLines) || !validLines(statusMaxLines)
                || !validSeparator(overheadPrefixNicknameSeparator) || tabSeparator == null || chatSeparator == null) {
            throw new IllegalArgumentException("Invalid limits, display settings or separators");
        }
    }

    private static boolean validLines(int lines) {
        return lines >= 1 && lines <= 16;
    }

    private static boolean validSeparator(String separator) {
        return separator != null && separator.getBytes(StandardCharsets.UTF_8).length <= 256;
    }

    public NicknameTextPolicy nicknameTextPolicy() {
        return policy(nicknameMaxLines);
    }

    public NicknameTextPolicy prefixTextPolicy() {
        return policy(prefixMaxLines);
    }

    public NicknameTextPolicy statusTextPolicy() {
        return policy(statusMaxLines);
    }

    private NicknameTextPolicy policy(int maxLines) {
        return new NicknameTextPolicy(minVisibleLength, maxVisibleLength, maxLines, allowSectionSign, NicknameTextPolicy.WHITE_RGB);
    }
}
