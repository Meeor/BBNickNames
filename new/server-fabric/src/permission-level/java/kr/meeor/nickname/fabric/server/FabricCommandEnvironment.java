package kr.meeor.nickname.fabric.server;

import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;

import java.util.concurrent.Executor;

final class FabricCommandEnvironment {
    private FabricCommandEnvironment() {}

    static boolean canManageNicknames(CommandSourceStack source) {
        return source.hasPermission(2);
    }

    static Executor profileExecutor() {
        return Util.backgroundExecutor();
    }
}
