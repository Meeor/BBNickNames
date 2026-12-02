package kr.meeor.nickname.server.util;

import org.bukkit.Bukkit;

public final class MainThreadGuard {
    private MainThreadGuard() {
    }

    public static void requireMainThread(String operation) {
        if (!Bukkit.isPrimaryThread()) {
            throw new IllegalStateException(operation + " must run on the Bukkit main thread");
        }
    }
}
