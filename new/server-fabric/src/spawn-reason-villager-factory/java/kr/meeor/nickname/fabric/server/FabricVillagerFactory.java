package kr.meeor.nickname.fabric.server;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

final class FabricVillagerFactory {
    private FabricVillagerFactory() {}

    static Mob create(ServerLevel level) {
        return EntityType.VILLAGER.create(level, EntitySpawnReason.COMMAND);
    }
}
