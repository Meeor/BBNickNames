package kr.meeor.nickname.client.network;

import kr.meeor.nickname.common.protocol.ModProtocol;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.@identifierClass@;

public record NicknamePayload(byte[] bytes) implements CustomPacketPayload {
    public static final @identifierClass@ ID = @identifierClass@.tryParse(ModProtocol.CHANNEL);
    public static final CustomPacketPayload.Type<NicknamePayload> TYPE = new CustomPacketPayload.Type<>(ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, NicknamePayload> CODEC = StreamCodec.of(
            (buffer, payload) -> buffer.writeBytes(payload.bytes),
            buffer -> {
                int readableBytes = buffer.readableBytes();
                if (readableBytes > ModProtocol.MAX_PAYLOAD_BYTES + ModProtocol.HEADER_BYTES) {
                    throw new IllegalArgumentException("BBNickNames payload is too large: " + readableBytes);
                }
                byte[] bytes = new byte[readableBytes];
                buffer.readBytes(bytes);
                return new NicknamePayload(bytes);
            }
    );

    public NicknamePayload {
        bytes = bytes == null ? new byte[0] : bytes.clone();
    }

    @Override
    public byte[] bytes() {
        return bytes.clone();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
