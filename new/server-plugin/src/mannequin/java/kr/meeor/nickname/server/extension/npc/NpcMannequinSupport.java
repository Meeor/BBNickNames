package kr.meeor.nickname.server.extension.npc;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mannequin;

final class NpcMannequinSupport {
    private NpcMannequinSupport() {
    }

    static EntityType entityType() {
        return EntityType.MANNEQUIN;
    }

    static void configure(Entity entity, String profileName) {
        if (entity instanceof Mannequin mannequin) {
            mannequin.setImmovable(true);
            mannequin.setProfile(ResolvableProfile.resolvableProfile().name(profileName).build());
        }
    }

    static void clearDescription(Entity entity) {
        if (entity instanceof Mannequin mannequin) {
            mannequin.setDescription(null);
        }
    }
}
