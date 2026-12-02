package kr.meeor.nickname.client.network;

import kr.meeor.nickname.client.config.NicknameRenderConfig;
import kr.meeor.nickname.client.gui.NicknameEditScreen;
import kr.meeor.nickname.client.state.NicknameStateStore;
import kr.meeor.nickname.common.protocol.ModMessageCodec;
import kr.meeor.nickname.common.protocol.ModMessageType;
import kr.meeor.nickname.common.protocol.ModProtocol;
import kr.meeor.nickname.common.protocol.NicknameSyncCodec;
import kr.meeor.nickname.common.protocol.ProtocolException;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class NicknameClientNetwork {
    private static final Logger LOGGER = LoggerFactory.getLogger("BBNickNames");
    private static final NicknameStateStore STATE = new NicknameStateStore();
    private static final NicknameRenderConfig RENDER_CONFIG = NicknameRenderConfig.defaults();

    private NicknameClientNetwork() {
    }

    public static void register() {
        NicknameClientTransport.register(NicknameClientNetwork::handle, () -> {
            STATE.markDisconnected();
            sendHello(0L);
        }, STATE::markDisconnected);

        LOGGER.info("BBNickNames client initialized. channel={} verticalOffset={} defaultColor=#{}, selfVisible={}",
                ModProtocol.CHANNEL,
                RENDER_CONFIG.verticalOffset(),
                Integer.toHexString(RENDER_CONFIG.defaultColorRgb()),
                RENDER_CONFIG.selfVisible());
    }

    public static NicknameStateStore state() {
        return STATE;
    }

    private static void handle(byte[] payload) {
        ModMessageCodec.DecodedMessage decoded;
        try {
            decoded = ModMessageCodec.decode(payload);
        } catch (ProtocolException ex) {
            STATE.markError(ex.getMessage());
            LOGGER.warn("Invalid BBNickNames server message: {}", ex.getMessage());
            return;
        }

        if (!decoded.header().isCurrentVersion()) {
            STATE.markError("protocol_mismatch:" + decoded.header().protocolVersion());
            LOGGER.warn("BBNickNames protocol mismatch. server={} client={}",
                    decoded.header().protocolVersion(),
                    ModProtocol.VERSION);
            return;
        }

        ModMessageType type = decoded.header().messageType();
        LOGGER.debug("Received BBNickNames payload type={} requestId={} payloadBytes={}",
                type,
                decoded.header().requestId(),
                decoded.header().payloadLength());
        if (type == ModMessageType.HELLO_REQUEST) {
            sendHello(decoded.header().requestId());
            return;
        }
        if (type == ModMessageType.HELLO_ACK) {
            STATE.markServerAcknowledged();
            return;
        }
        if (type == ModMessageType.SYNC_FULL) {
            try {
                STATE.replaceAll(NicknameSyncCodec.decodeSyncPayload(decoded.payload()));
            } catch (ProtocolException ex) {
                STATE.markError(ex.getMessage());
                LOGGER.warn("Invalid BBNickNames full sync payload: {}", ex.getMessage());
            }
            return;
        }
        if (type == ModMessageType.SYNC_PLAYER) {
            try {
                STATE.put(NicknameSyncCodec.decodeState(decoded.payload()));
            } catch (ProtocolException ex) {
                STATE.markError(ex.getMessage());
                LOGGER.warn("Invalid BBNickNames player sync payload: {}", ex.getMessage());
            }
            return;
        }
        if (type == ModMessageType.REMOVE_PLAYER) {
            try {
                STATE.remove(NicknameSyncCodec.decodeUuid(decoded.payload()));
            } catch (ProtocolException ex) {
                STATE.markError(ex.getMessage());
                LOGGER.warn("Invalid BBNickNames remove payload: {}", ex.getMessage());
            }
            return;
        }
        if (type == ModMessageType.OPEN_NICKNAME_GUI) {
            NicknameEditScreen.open(decoded.header().requestId());
            return;
        }
        if (type == ModMessageType.CLOSE_NICKNAME_GUI) {
            NicknameEditScreen.closeFromServer(decoded.header().requestId());
            return;
        }
        if (type == ModMessageType.ERROR) {
            STATE.markError(new String(decoded.payload(), java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    private static void sendHello(long requestId) {
        if (!NicknameClientTransport.canSend()) {
            LOGGER.debug("BBNickNames channel is not currently sendable.");
            return;
        }
        NicknameClientTransport.send(NicknameProtocol.hello(requestId, clientModVersion()));
    }

    public static void sendNicknameSubmit(long requestId, String raw) {
        if (NicknameClientTransport.canSend()) {
            NicknameClientTransport.send(NicknameProtocol.nicknameSubmit(requestId, raw));
        }
    }

    public static void sendGuiClosed(long requestId) {
        if (NicknameClientTransport.canSend()) {
            NicknameClientTransport.send(NicknameProtocol.guiClosed(requestId));
        }
    }

    private static String clientModVersion() {
        return FabricLoader.getInstance()
                .getModContainer("bbnicknames")
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("");
    }
}
