package kr.meeor.nickname.common.protocol;

public record ProtocolHeader(
        int protocolVersion,
        ModMessageType messageType,
        long requestId,
        int payloadLength
) {
    public boolean isCurrentVersion() {
        return protocolVersion == ModProtocol.VERSION;
    }
}
