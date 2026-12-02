package kr.meeor.nickname.fabric.server;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

final class FabricPlayerLevel {
    private FabricPlayerLevel() {}

    static ServerLevel get(ServerPlayer player) {
        return player.serverLevel();
    }
}
