package kr.meeor.nickname.fabric.server;

import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.storage.TagValueInput;

import java.io.Reader;
import java.util.Optional;
import java.util.UUID;

final class FabricServerPlatform {
    private FabricServerPlatform() {}

    static JsonReader strictJsonReader(Reader input) {
        JsonReader reader = new JsonReader(input);
        reader.setStrictness(Strictness.STRICT);
        return reader;
    }

    static Optional<GameProfile> fetchProfile(MinecraftServer server, String name) {
        return server.services().profileResolver().fetchByName(name);
    }

    static String profileName(GameProfile profile) {
        return profile.name();
    }

    static UUID profileId(GameProfile profile) {
        return profile.id();
    }

    static InteractionResult interactionSuccess() {
        return InteractionResult.SUCCESS_SERVER;
    }

    static Entity findEntity(ServerLevel level, UUID id) {
        return level.getEntityInAnyDimension(id);
    }

    static boolean supportsMannequin() {
        return true;
    }

    static Entity createNpc(ServerLevel level, String profileName) {
        if (profileName == null) {
            Mob villager = (Mob) entityType("villager").create(level, EntitySpawnReason.COMMAND);
            if (villager == null) {
                throw new IllegalStateException("The villager entity could not be created.");
            }
            villager.setNoAi(true);
            villager.setPersistenceRequired();
            return villager;
        }

        Entity mannequin = entityType("mannequin").create(level, EntitySpawnReason.COMMAND);
        if (mannequin == null) {
            throw new IllegalStateException("The mannequin entity could not be created.");
        }
        CompoundTag data = new CompoundTag();
        data.put("profile", ResolvableProfile.CODEC.encodeStart(
                NbtOps.INSTANCE, ResolvableProfile.createUnresolved(profileName)
        ).getOrThrow());
        data.putBoolean("immovable", true);
        data.putBoolean("hide_description", true);
        mannequin.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
        return mannequin;
    }

    private static EntityType<?> entityType(String id) {
        return BuiltInRegistries.ENTITY_TYPE.get(FabricIdentifiers.vanilla(id))
                .orElseThrow(() -> new IllegalStateException("Entity type not found: " + id)).value();
    }
}
