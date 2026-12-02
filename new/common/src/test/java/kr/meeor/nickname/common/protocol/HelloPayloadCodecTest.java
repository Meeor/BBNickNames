package kr.meeor.nickname.common.protocol;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HelloPayloadCodecTest {
    @Test
    void roundTripsModVersion() throws ProtocolException {
        HelloPayloadCodec.HelloPayload decoded = HelloPayloadCodec.decode(HelloPayloadCodec.encode("1.0.0"));

        assertEquals("1.0.0", decoded.modVersion());
    }

    @Test
    void treatsEmptyPayloadAsUnknownLegacyVersion() throws ProtocolException {
        HelloPayloadCodec.HelloPayload decoded = HelloPayloadCodec.decode(new byte[0]);

        assertEquals("", decoded.modVersion());
    }

    @Test
    void rejectsTrailingBytes() {
        byte[] encoded = HelloPayloadCodec.encode("1.0.0");
        ByteBuffer buffer = ByteBuffer.allocate(encoded.length + 1);
        buffer.put(encoded);
        buffer.put((byte) 1);

        assertThrows(ProtocolException.class, () -> HelloPayloadCodec.decode(buffer.array()));
    }
}
