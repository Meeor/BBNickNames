package kr.meeor.nickname.server.mod;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ModSessionRegistry {
    private final Set<UUID> modCapablePlayers = ConcurrentHashMap.newKeySet();

    public void markModCapable(UUID playerId) {
        modCapablePlayers.add(playerId);
    }

    public boolean isModCapable(UUID playerId) {
        return modCapablePlayers.contains(playerId);
    }

    public void remove(UUID playerId) {
        modCapablePlayers.remove(playerId);
    }

    public void clear() {
        modCapablePlayers.clear();
    }
}
