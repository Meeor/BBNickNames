package kr.meeor.nickname.fabric.server;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.util.Util;

import java.util.concurrent.Executor;

final class FabricCommandEnvironment {
    private FabricCommandEnvironment() {}

    static boolean canManageNicknames(CommandSourceStack source) {
        return Commands.LEVEL_GAMEMASTERS.check(source.permissions());
    }

    static Executor profileExecutor() {
        return Util.backgroundExecutor();
    }
}
