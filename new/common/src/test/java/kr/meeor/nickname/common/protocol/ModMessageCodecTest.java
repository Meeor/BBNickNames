package kr.meeor.nickname.common.protocol;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModMessageCodecTest {
    @Test
    void roundTripsHeaderAndPayload() throws ProtocolException {
        byte[] payload = "미오르".getBytes(StandardCharsets.UTF_8);

        ModMessageCodec.DecodedMessage decoded = ModMessageCodec.decode(
                ModMessageCodec.encode(ModMessageType.SYNC_PLAYER, 42L, payload)
        );

        assertEquals(ModProtocol.VERSION, decoded.header().protocolVersion());
        assertEquals(ModMessageType.SYNC_PLAYER, decoded.header().messageType());
        assertEquals(42L, decoded.header().requestId());
        assertEquals(payload.length, decoded.header().payloadLength());
        assertArrayEquals(payload, decoded.payload());
    }

    @Test
    void rejectsUnknownMessageType() {
        ByteBuffer buffer = ByteBuffer.allocate(Integer.BYTES + Integer.BYTES + Long.BYTES + Integer.BYTES);
        buffer.putInt(ModProtocol.VERSION);
        buffer.putInt(9999);
        buffer.putLong(1L);
        buffer.putInt(0);

        ProtocolException exception = assertThrows(ProtocolException.class, () -> ModMessageCodec.decode(buffer.array()));

        assertTrue(exception.getMessage().contains("unknown message type"));
    }

    @Test
    void rejectsPayloadLengthMismatch() {
        ByteBuffer buffer = ByteBuffer.allocate(Integer.BYTES + Integer.BYTES + Long.BYTES + Integer.BYTES + 1);
        buffer.putInt(ModProtocol.VERSION);
        buffer.putInt(ModMessageType.HELLO.id());
        buffer.putLong(1L);
        buffer.putInt(2);
        buffer.put((byte) 7);

        ProtocolException exception = assertThrows(ProtocolException.class, () -> ModMessageCodec.decode(buffer.array()));

        assertTrue(exception.getMessage().contains("payload length mismatch"));
    }

    @Test
    void rejectsNegativeRequestId() {
        ByteBuffer buffer = ByteBuffer.allocate(Integer.BYTES + Integer.BYTES + Long.BYTES + Integer.BYTES);
        buffer.putInt(ModProtocol.VERSION);
        buffer.putInt(ModMessageType.HELLO.id());
        buffer.putLong(-1L);
        buffer.putInt(0);

        ProtocolException exception = assertThrows(ProtocolException.class, () -> ModMessageCodec.decode(buffer.array()));

        assertTrue(exception.getMessage().contains("invalid request id"));
    }
}
