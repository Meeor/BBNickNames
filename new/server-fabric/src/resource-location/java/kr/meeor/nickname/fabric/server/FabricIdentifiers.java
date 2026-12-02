package kr.meeor.nickname.fabric.server;

import kr.meeor.nickname.common.protocol.ModProtocol;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.Objects;

final class FabricIdentifiers {
    static final ResourceLocation CHANNEL = Objects.requireNonNull(ResourceLocation.tryParse(ModProtocol.CHANNEL));

    private FabricIdentifiers() {}

    static String dimension(Level level) {
        return level.dimension().location().toString();
    }

    static boolean valid(String value) {
        return ResourceLocation.tryParse(value) != null;
    }

    static ResourceLocation vanilla(String path) {
        return Objects.requireNonNull(ResourceLocation.tryParse("minecraft:" + path));
    }
}
