package kr.meeor.nickname.fabric.server;

import net.minecraft.world.entity.Entity;

final class FabricEntityState {
    private FabricEntityState() {}

    static void makeInvulnerable(Entity entity) {
        entity.setPermanentlyInvulnerable(true);
    }

    static boolean hasTag(Entity entity, String tag) {
        return entity.entityTags().contains(tag);
    }
}
