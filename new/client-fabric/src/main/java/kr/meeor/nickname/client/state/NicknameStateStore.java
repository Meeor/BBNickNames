package kr.meeor.nickname.client.state;

import kr.meeor.nickname.common.protocol.NicknameSyncPayload;
import kr.meeor.nickname.common.sync.NicknameRenderState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class NicknameStateStore {
    private static final Logger LOGGER = LoggerFactory.getLogger("BBNickNames");

    private final Map<UUID, NicknameRenderState> renderStates = new ConcurrentHashMap<>();
    private volatile boolean serverAcknowledged;
    private volatile String lastError;

    public boolean serverAcknowledged() {
        return serverAcknowledged;
    }

    public String lastError() {
        return lastError;
    }

    public Collection<NicknameRenderState> renderStates() {
        return Map.copyOf(renderStates).values();
    }

    public NicknameRenderState renderState(UUID ownerId) {
        return renderStates.get(ownerId);
    }

    public void markServerAcknowledged() {
        serverAcknowledged = true;
        lastError = null;
    }

    public void markDisconnected() {
        serverAcknowledged = false;
        renderStates.clear();
    }

    public void markError(String message) {
        lastError = message;
    }

    public void replaceAll(NicknameSyncPayload payload) {
        renderStates.clear();
        for (NicknameRenderState state : payload.states()) {
            renderStates.put(state.ownerUuid(), state);
        }
        LOGGER.debug("BBNickNames state replaced. players={}", renderStates.size());
    }

    public void put(NicknameRenderState state) {
        renderStates.compute(state.ownerUuid(), (ownerId, current) -> {
            if (current != null && current.revision() > state.revision()) {
                return current;
            }
            return state;
        });
        LOGGER.debug("BBNickNames state updated. owner={} minecraftName={} nicknameLines={} prefixLines={} statusLines={} revision={}",
                state.ownerUuid(),
                state.lastKnownMinecraftName(),
                state.nicknameLines().size(),
                state.prefixLines().size(),
                state.statusLines().size(),
                state.revision());
    }

    public void remove(UUID ownerId) {
        renderStates.remove(ownerId);
    }
}
