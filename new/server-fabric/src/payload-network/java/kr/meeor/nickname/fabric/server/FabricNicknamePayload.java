package kr.meeor.nickname.fabric.server;

import kr.meeor.nickname.common.protocol.ModProtocol;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

record FabricNicknamePayload(byte[] bytes) implements CustomPacketPayload {
    static final Type<FabricNicknamePayload> TYPE = new Type<>(FabricIdentifiers.CHANNEL);
    static final StreamCodec<RegistryFriendlyByteBuf, FabricNicknamePayload> CODEC = StreamCodec.of(
            (buffer, payload) -> buffer.writeBytes(payload.bytes),
            buffer -> {
                int length = buffer.readableBytes();
                if (length > ModProtocol.MAX_PAYLOAD_BYTES + ModProtocol.HEADER_BYTES) {
                    throw new IllegalArgumentException("BBNickNames payload is too large: " + length);
                }
                byte[] data = new byte[length];
                buffer.readBytes(data);
                return new FabricNicknamePayload(data);
            }
    );

    @Override
    public Type<FabricNicknamePayload> type() {
        return TYPE;
    }
}
