package kr.meeor.nickname.fabric.server;

import com.google.gson.stream.JsonReader;
import com.mojang.authlib.GameProfile;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

import java.io.Reader;
import java.util.Optional;
import java.util.UUID;

final class FabricServerPlatform {
    private FabricServerPlatform() {}

    static JsonReader strictJsonReader(Reader input) {
        return new JsonReader(input);
    }

    static Optional<GameProfile> fetchProfile(MinecraftServer server, String name) {
        return server.usesAuthentication() ? server.getProfileCache().get(name) : Optional.empty();
    }

    static String profileName(GameProfile profile) {
        return profile.getName();
    }

    static UUID profileId(GameProfile profile) {
        return profile.getId();
    }

    static InteractionResult interactionSuccess() {
        return InteractionResult.CONSUME;
    }

    static Entity findEntity(ServerLevel level, UUID id) {
        return level.getEntity(id);
    }

    static boolean supportsMannequin() {
        return false;
    }

    static Entity createNpc(ServerLevel level, String profileName) {
        if (profileName != null) {
            throw new IllegalArgumentException("Mannequin NPCs are unavailable in this Minecraft version.");
        }
        Mob villager = FabricVillagerFactory.create(level);
        if (villager == null) {
            throw new IllegalStateException("The villager entity could not be created.");
        }
        villager.setNoAi(true);
        villager.setPersistenceRequired();
        return villager;
    }

}
