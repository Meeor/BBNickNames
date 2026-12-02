package kr.meeor.nickname.common.protocol;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

public final class HelloPayloadCodec {
    private HelloPayloadCodec() {
    }

    public static byte[] encode(String modVersion) {
        String safeVersion = modVersion == null ? "" : modVersion;
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeUTF(safeVersion);
            return bytes.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("failed to encode hello payload", ex);
        }
    }

    public static HelloPayload decode(byte[] payload) throws ProtocolException {
        if (payload == null || payload.length == 0) {
            return new HelloPayload("");
        }
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            String modVersion = in.readUTF();
            if (in.available() != 0) {
                throw new ProtocolException("hello payload has trailing bytes");
            }
            return new HelloPayload(modVersion);
        } catch (IOException ex) {
            throw new ProtocolException("invalid hello payload");
        }
    }

    public record HelloPayload(String modVersion) {
        public HelloPayload {
            modVersion = modVersion == null ? "" : modVersion;
        }
    }
}
