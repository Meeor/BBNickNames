package kr.meeor.nickname.server.extension.npc;

import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;

final class NpcMannequinSupport {
    private NpcMannequinSupport() {
    }

    static EntityType entityType() {
        return EntityType.VILLAGER;
    }

    static void configure(Entity entity, String profileName) {
        // These Paper versions have no mannequin API.
    }

    static void clearDescription(Entity entity) {
        // The villager fallback already has a single nameplate.
    }
}
