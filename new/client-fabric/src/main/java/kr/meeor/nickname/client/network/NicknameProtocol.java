package kr.meeor.nickname.client.network;

import kr.meeor.nickname.common.protocol.HelloPayloadCodec;
import kr.meeor.nickname.common.protocol.ModMessageCodec;
import kr.meeor.nickname.common.protocol.ModMessageType;

import java.nio.charset.StandardCharsets;

public final class NicknameProtocol {
    private NicknameProtocol() {
    }

    public static byte[] hello(long requestId, String modVersion) {
        return packet(ModMessageType.HELLO, requestId, HelloPayloadCodec.encode(modVersion));
    }

    public static byte[] nicknameSubmit(long requestId, String raw) {
        return packet(ModMessageType.NICKNAME_SUBMIT, requestId, raw == null ? new byte[0] : raw.getBytes(StandardCharsets.UTF_8));
    }

    public static byte[] guiClosed(long requestId) {
        return packet(ModMessageType.GUI_CLOSED, requestId, new byte[0]);
    }

    private static byte[] packet(ModMessageType type, long requestId, byte[] payload) {
        return ModMessageCodec.encode(type, requestId, payload);
    }
}
