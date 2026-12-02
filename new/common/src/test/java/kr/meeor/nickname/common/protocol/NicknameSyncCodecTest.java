package kr.meeor.nickname.common.protocol;

import kr.meeor.nickname.common.sync.NicknameRenderState;
import kr.meeor.nickname.common.sync.NicknameLineMode;
import kr.meeor.nickname.common.text.NicknameAnimationMode;
import kr.meeor.nickname.common.text.NicknameColorMode;
import kr.meeor.nickname.common.text.NicknameLine;
import kr.meeor.nickname.common.text.TextDecorationState;
import kr.meeor.nickname.common.text.TextSegment;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NicknameSyncCodecTest {
    @Test
    void roundTripsSyncPayload() throws ProtocolException {
        UUID owner = UUID.randomUUID();
        NicknameRenderState state = new NicknameRenderState(
                owner,
                "Meeor",
                true,
                List.of(new NicknameLine(List.of(new TextSegment("Meeor", 0xFFFFFF, TextDecorationState.NONE.withBold(true))))),
                List.of(),
                List.of(),
                NicknameColorMode.STATIC,
                NicknameAnimationMode.NONE,
                "1,3",
                0xFFFFFF,
                List.of(0xFF0000, 0x00FF00, 0x0000FF),
                List.of(new NicknameLineMode(NicknameColorMode.GRADIENT, NicknameAnimationMode.NONE)),
                NicknameColorMode.RAINBOW,
                NicknameAnimationMode.RAINBOW,
                "1..2",
                0xFF00FF,
                List.of(0x111111, 0x222222),
                List.of(new NicknameLineMode(NicknameColorMode.RAINBOW, NicknameAnimationMode.NONE)),
                " ",
                12L
        );

        NicknameSyncPayload decoded = NicknameSyncCodec.decodeSyncPayload(
                NicknameSyncCodec.encodeSyncPayload(new NicknameSyncPayload(List.of(state)))
        );

        assertEquals(1, decoded.states().size());
        assertEquals(owner, decoded.states().getFirst().ownerUuid());
        assertEquals("Meeor", decoded.states().getFirst().lastKnownMinecraftName());
        assertEquals("Meeor", decoded.states().getFirst().nicknameLines().getFirst().segments().getFirst().text());
        assertEquals(0xFFFFFF, decoded.states().getFirst().defaultColorRgb());
        assertEquals("1,3", decoded.states().getFirst().nicknameLineSelector());
        assertEquals(List.of(0xFF0000, 0x00FF00, 0x0000FF), decoded.states().getFirst().gradientColorsRgb());
        assertEquals(NicknameColorMode.GRADIENT, decoded.states().getFirst().nicknameLineModes().getFirst().colorMode());
        assertEquals(NicknameColorMode.RAINBOW, decoded.states().getFirst().prefixColorMode());
        assertEquals(NicknameAnimationMode.RAINBOW, decoded.states().getFirst().prefixAnimationMode());
        assertEquals("1..2", decoded.states().getFirst().prefixLineSelector());
        assertEquals(0xFF00FF, decoded.states().getFirst().prefixDefaultColorRgb());
        assertEquals(List.of(0x111111, 0x222222), decoded.states().getFirst().prefixGradientColorsRgb());
        assertEquals(NicknameColorMode.RAINBOW, decoded.states().getFirst().prefixLineModes().getFirst().colorMode());
        assertEquals(" ", decoded.states().getFirst().prefixNicknameSeparator());
    }

    @Test
    void rejectsTrailingBytes() {
        assertThrows(ProtocolException.class, () -> NicknameSyncCodec.decodeUuid(new byte[17]));
    }

    @Test
    void keepsSmallAndEmptySnapshotsInOneFullSync() throws ProtocolException {
        for (NicknameSyncPayload snapshot : List.of(
                new NicknameSyncPayload(List.of()),
                new NicknameSyncPayload(List.of(playerState(1))))) {
            List<byte[]> payloads = NicknameSyncCodec.encodeFullSyncPayloads(snapshot);

            assertEquals(1, payloads.size());
            assertArrayEquals(NicknameSyncCodec.encodeSyncPayload(snapshot), payloads.getFirst());
            assertEquals(snapshot, NicknameSyncCodec.decodeSyncPayload(payloads.getFirst()));
        }
    }

    @Test
    void transfersAnOversizedSnapshotUsingOneReplacementAndOrderedPlayerUpdates() throws ProtocolException {
        List<NicknameRenderState> players = IntStream.range(0, 180)
                .mapToObj(NicknameSyncCodecTest::playerState)
                .toList();
        NicknameSyncPayload snapshot = new NicknameSyncPayload(players);
        assertTrue(NicknameSyncCodec.encodeSyncPayload(snapshot).length > ModProtocol.MAX_PAYLOAD_BYTES);

        List<byte[]> payloads = NicknameSyncCodec.encodeFullSyncPayloads(snapshot);

        assertTrue(payloads.size() > 1);
        List<NicknameRenderState> restored = new ArrayList<>(NicknameSyncCodec.decodeSyncPayload(payloads.getFirst()).states());
        assertTrue(payloads.getFirst().length <= ModProtocol.MAX_PAYLOAD_BYTES);
        assertTrue(payloads.getFirst().length + payloads.get(1).length > ModProtocol.MAX_PAYLOAD_BYTES);
        for (byte[] update : payloads.subList(1, payloads.size())) {
            byte[] message = ModMessageCodec.encode(ModMessageType.SYNC_PLAYER, 0L, update);
            restored.add(NicknameSyncCodec.decodeState(ModMessageCodec.decode(message).payload()));
        }
        assertEquals(players, restored);
    }

    private static NicknameRenderState playerState(int index) {
        NicknameLine line = new NicknameLine(List.of(new TextSegment(
                "가".repeat(30) + index, 0xFFFFFF, TextDecorationState.NONE)));
        return new NicknameRenderState(
                new UUID(0L, index), "Player" + index, true,
                List.of(line), List.of(line), List.of(line),
                NicknameColorMode.NONE, NicknameAnimationMode.NONE, "all", 0xFFFFFF, List.of(), List.of(),
                NicknameColorMode.NONE, NicknameAnimationMode.NONE, "all", 0xFFFFFF, List.of(), List.of(),
                " ", index
        );
    }
}
