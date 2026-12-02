package kr.meeor.nickname.fabric.server;

import kr.meeor.nickname.common.protocol.ModProtocol;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;

final class FabricIdentifiers {
    static final Identifier CHANNEL = Identifier.parse(ModProtocol.CHANNEL);

    private FabricIdentifiers() {}

    static String dimension(Level level) {
        return level.dimension().identifier().toString();
    }

    static boolean valid(String value) {
        return Identifier.tryParse(value) != null;
    }

    static Identifier vanilla(String path) {
        return Identifier.withDefaultNamespace(path);
    }
}
