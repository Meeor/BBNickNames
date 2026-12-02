package kr.meeor.nickname.fabric.server;

import kr.meeor.nickname.common.protocol.NicknameSyncCodec;
import kr.meeor.nickname.common.protocol.ProtocolException;
import kr.meeor.nickname.common.sync.NicknameLineMode;
import kr.meeor.nickname.common.text.NicknameAnimationMode;
import kr.meeor.nickname.common.text.NicknameColorMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FabricProfilesTest {
    private static final UUID OWNER = UUID.fromString("a159cb83-80a5-4c39-bdd7-eb1cda25ad58");

    @TempDir
    Path directory;

    @Test
    void aLongLegacySelectorKeepsItsLineModesWithinTheProtocolLimit() throws IOException, ProtocolException {
        FabricProfiles profiles = new FabricProfiles(directory.resolve("players.yml"));
        profiles.load();
        var profile = profiles.touch(OWNER, "MinecraftName");
        profile.setNicknameRaw("첫 줄\\n두 번째 줄");
        profile.setColorMode(NicknameColorMode.STATIC);
        profile.setNicknameLineSelector("1,".repeat(200) + "1");

        var state = profiles.state(profile, true, FabricSettings.defaults());
        var decoded = NicknameSyncCodec.decodeState(NicknameSyncCodec.encodeState(state));

        assertEquals(new NicknameLineMode(NicknameColorMode.STATIC, NicknameAnimationMode.NONE),
                decoded.nicknameLineModes().get(0));
        assertEquals(NicknameLineMode.NONE, decoded.nicknameLineModes().get(decoded.nicknameLineModes().size() - 1));
    }

    @Test
    void createsAnEmptyStoreAndRoundTripsChanges() throws IOException {
        Path file = directory.resolve("nested/players.yml");
        FabricProfiles profiles = new FabricProfiles(file);
        profiles.load();
        assertTrue(Files.isRegularFile(file));
        assertTrue(profiles.all().isEmpty());

        var profile = profiles.touch(OWNER, "MinecraftName");
        profile.setNicknameRaw("닉네임");
        profile.incrementNpcSuccessfulChanges();
        profiles.save();

        FabricProfiles restarted = new FabricProfiles(file);
        restarted.load();
        assertEquals("MinecraftName", restarted.find(OWNER).lastKnownMinecraftName());
        assertEquals("닉네임", restarted.find(OWNER).nicknameRaw());
        assertEquals(1, restarted.find(OWNER).npcSuccessfulChanges());
        assertFalse(restarted.find(OWNER).dirty());

        restarted.remove(OWNER);
        restarted.save();
        restarted.load();
        assertNull(restarted.find(OWNER));
    }

    @Test
    void readsAndPreservesPaperFieldsAndLegacySelectors() throws IOException {
        Path file = directory.resolve("players.yml");
        Files.writeString(file, """
                players:
                  %s:
                    last-known-minecraft-name: MinecraftName
                    nickname: '&a달'
                    prefix: '&e[칭호]'
                    status: ''
                    prefix-sources:
                      season: '[봄]'
                    status-sources:
                      season: 라이브
                    nickname-visible: false
                    title-visible: false
                    overhead-enabled: true
                    chat-enabled: false
                    tab-enabled: false
                    color-mode: GRADIENT
                    animation-mode: NONE
                    nickname-line-scope: '1,3'
                    nickname-line-modes:
                      '1':
                        color-mode: RAINBOW
                        animation-mode: RAINBOW
                    style-color-rgb: 17
                    style-gradient-rgb: [65280, 255]
                    prefix-color-mode: STATIC
                    prefix-animation-mode: NONE
                    prefix-line-scope: '2'
                    prefix-style-color-rgb: 42
                    npc-successful-changes: 2
                    revision: 42
                """.formatted(OWNER));
        FabricProfiles profiles = new FabricProfiles(file);
        profiles.load();

        var profile = profiles.find(OWNER);
        assertEquals("MinecraftName", profile.lastKnownMinecraftName());
        assertEquals("&a달", profile.nicknameRaw());
        assertEquals(Map.of("season", "[봄]"), profile.prefixSlots());
        assertEquals(Map.of("season", "라이브"), profile.statusSlots());
        assertFalse(profile.nicknameVisible());
        assertFalse(profile.titleVisible());
        assertFalse(profile.chatEnabled());
        assertFalse(profile.tabEnabled());
        assertEquals("1,3", profile.nicknameLineSelector());
        assertEquals("2", profile.prefixLineSelector());
        assertEquals(Map.of(1, new NicknameLineMode(NicknameColorMode.RAINBOW, NicknameAnimationMode.RAINBOW)), profile.nicknameLineModes());
        assertEquals(List.of(65280, 255), profile.styleGradientRgb());
        assertEquals(42, profile.prefixStyleColorRgb());
        assertEquals(2, profile.npcSuccessfulChanges());
        assertEquals(42L, profile.revision());

        profile.setNicknameRaw("변경");
        var expected = profile.snapshot();
        profiles.save();
        profiles.load();
        var persisted = profiles.find(OWNER);
        assertEquals(expected.nicknameRaw(), persisted.nicknameRaw());
        assertEquals(expected.prefixSlots(), persisted.prefixSlots());
        assertEquals(expected.statusSlots(), persisted.statusSlots());
        assertEquals(expected.nicknameLineModes(), persisted.nicknameLineModes());
        assertEquals(expected.revision(), persisted.revision());
    }

    @Test
    void failedReloadKeepsProfilesAndProtectsTheFileUntilRecovery() throws IOException {
        Path file = directory.resolve("players.yml");
        FabricProfiles profiles = new FabricProfiles(file);
        profiles.load();
        profiles.touch(OWNER, "MinecraftName").setNicknameRaw("원본");
        profiles.save();
        String original = Files.readString(file);

        String broken = "players: [not-a-mapping]\n";
        Files.writeString(file, broken);
        assertThrows(IOException.class, profiles::load);
        assertEquals("원본", profiles.find(OWNER).nicknameRaw());
        profiles.find(OWNER).setNicknameRaw("덮어쓰기");
        assertThrows(IOException.class, profiles::save);
        assertEquals(broken, Files.readString(file));

        Files.delete(file);
        assertThrows(IOException.class, profiles::load);
        assertThrows(IOException.class, profiles::save);
        assertFalse(Files.exists(file));

        Files.writeString(file, original);
        profiles.load();
        assertEquals("원본", profiles.find(OWNER).nicknameRaw());
        profiles.find(OWNER).setNicknameRaw("복구");
        profiles.save();
        profiles.load();
        assertEquals("복구", profiles.find(OWNER).nicknameRaw());
    }

    @Test
    void combinesLegacyAndPerLineModesAndAppliesVisibilityIndependently() throws IOException {
        FabricProfiles profiles = new FabricProfiles(directory.resolve("players.yml"));
        profiles.load();
        var profile = profiles.touch(OWNER, "MinecraftName");
        profile.setNicknameRaw("&a첫 줄\\n두 번째 줄");
        profile.setColorMode(NicknameColorMode.STATIC);
        profile.setNicknameLineSelector("1..2");
        profile.setNicknameLineModes(Map.of(2, NicknameLineMode.NONE));
        profile.setPrefixRaw("[칭호]");
        profile.setStatusRaw("라이브");
        FabricSettings settings = FabricSettings.defaults();

        var overhead = profiles.state(profile, true, settings);
        assertTrue(overhead.overheadEnabled());
        assertEquals(" ", overhead.prefixNicknameSeparator());
        assertEquals(2, overhead.nicknameLines().size());
        assertEquals(new NicknameLineMode(NicknameColorMode.STATIC, NicknameAnimationMode.NONE),
                overhead.nicknameLineModes().get(0));
        assertEquals(NicknameLineMode.NONE, overhead.nicknameLineModes().get(overhead.nicknameLineModes().size() - 1));
        assertEquals("[칭호]", overhead.prefixLines().get(0).segments().get(0).text());
        assertEquals("라이브", overhead.statusLines().get(0).segments().get(0).text());

        profile.setTitleVisible(false);
        var flat = profiles.state(profile, false, settings);
        assertEquals("\n", flat.prefixNicknameSeparator());
        assertTrue(flat.prefixLines().isEmpty());
        assertFalse(flat.statusLines().isEmpty());

        profile.setNicknameVisible(false);
        var hidden = profiles.state(profile, true, settings);
        assertEquals("MinecraftName", hidden.nicknameLines().get(0).segments().get(0).text());
        assertEquals(NicknameColorMode.NONE, hidden.colorMode());
        assertTrue(hidden.prefixLines().isEmpty());
        assertTrue(hidden.statusLines().isEmpty());
    }

    @Test
    void duplicateYamlMappingDoesNotReplaceTheOriginalFile() throws IOException {
        Path file = directory.resolve("players.yml");
        String invalid = "players: {}\nplayers: {}\n";
        Files.writeString(file, invalid);
        FabricProfiles profiles = new FabricProfiles(file);
        assertThrows(IOException.class, profiles::load);
        assertThrows(IOException.class, profiles::save);
        assertEquals(invalid, Files.readString(file));
    }
}
