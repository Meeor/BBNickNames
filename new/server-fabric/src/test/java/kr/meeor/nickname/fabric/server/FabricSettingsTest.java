package kr.meeor.nickname.fabric.server;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FabricSettingsTest {
    @TempDir
    Path directory;

    @Test
    void createsDefaultsAndKeepsUnspecifiedSettingsOnReload() throws IOException {
        Path file = directory.resolve("config.json");

        assertEquals(FabricSettings.defaults(), FabricSettings.load(file));
        assertTrue(Files.isRegularFile(file));

        Files.writeString(file, """
                {"tabEnabled": false, "npcMaxSuccessfulChanges": 3}
                """);
        FabricSettings reloaded = FabricSettings.load(file);

        assertFalse(reloaded.tabEnabled());
        assertTrue(reloaded.chatEnabled());
        assertEquals(3, reloaded.npcMaxSuccessfulChanges());
        assertEquals(FabricSettings.defaults().nicknameTextPolicy(), reloaded.nicknameTextPolicy());
    }

    @Test
    void preservesConfigurationWithInvalidProtocolLimits() throws IOException {
        Path file = directory.resolve("config.json");
        String invalid = """
                {"maxVisibleLength": 65}
                """;
        Files.writeString(file, invalid);

        assertThrows(IOException.class, () -> FabricSettings.load(file));
        assertEquals(invalid, Files.readString(file));
    }

    @Test
    void rejectsLenientJsonAndTrailingValues() throws IOException {
        Path file = directory.resolve("config.json");

        for (String malformed : List.of("{tabEnabled: false}", "{\"tabEnabled\": false} {}")) {
            Files.writeString(file, malformed);
            assertThrows(IOException.class, () -> FabricSettings.load(file));
            assertEquals(malformed, Files.readString(file));
        }
    }
}
