package kr.meeor.nickname.common.protocol;

import java.nio.ByteBuffer;

public final class ModMessageCodec {
    private ModMessageCodec() {
    }

    public static byte[] encode(ModMessageType type, long requestId, byte[] payload) {
        byte[] safePayload = payload == null ? new byte[0] : payload;
        if (safePayload.length > ModProtocol.MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("payload is too large: " + safePayload.length);
        }

        ByteBuffer buffer = ByteBuffer.allocate(ModProtocol.HEADER_BYTES + safePayload.length);
        buffer.putInt(ModProtocol.VERSION);
        buffer.putInt(type.id());
        buffer.putLong(requestId);
        buffer.putInt(safePayload.length);
        buffer.put(safePayload);
        return buffer.array();
    }

    public static DecodedMessage decode(byte[] bytes) throws ProtocolException {
        if (bytes == null || bytes.length < ModProtocol.HEADER_BYTES) {
            throw new ProtocolException("message is shorter than protocol header");
        }

        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        int version = buffer.getInt();
        ModMessageType type = ModMessageType.fromId(buffer.getInt());
        if (type == null) {
            throw new ProtocolException("unknown message type");
        }

        long requestId = buffer.getLong();
        if (requestId < 0L) {
            throw new ProtocolException("invalid request id: " + requestId);
        }
        int payloadLength = buffer.getInt();
        if (payloadLength < 0 || payloadLength > ModProtocol.MAX_PAYLOAD_BYTES) {
            throw new ProtocolException("invalid payload length: " + payloadLength);
        }
        if (payloadLength != buffer.remaining()) {
            throw new ProtocolException("payload length mismatch");
        }

        byte[] payload = new byte[payloadLength];
        buffer.get(payload);
        return new DecodedMessage(new ProtocolHeader(version, type, requestId, payloadLength), payload);
    }

    public record DecodedMessage(ProtocolHeader header, byte[] payload) {
    }
}
