package kr.meeor.nickname.server;

import kr.meeor.nickname.server.bootstrap.PaperLifecycle;
import kr.meeor.nickname.server.bootstrap.PaperRuntimeLoader;
import kr.meeor.nickname.server.config.MessageConfig;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.util.logging.Level;

public final class NicknamePlugin extends JavaPlugin {
    private PaperRuntimeLoader bundledLoader;
    private PaperLifecycle runtime;

    @Override
    public void onEnable() {
        String gameVersion = getServer().getMinecraftVersion();
        try {
            ClassLoader pluginLoader = getClassLoader();
            bundledLoader = PaperRuntimeLoader.select(getFile(), pluginLoader, gameVersion, Runtime.version().feature());
            ClassLoader runtimeLoader = bundledLoader == null ? pluginLoader : bundledLoader;
            runtime = PaperRuntimeLoader.instantiate(runtimeLoader, this);
            if (bundledLoader != null) {
                getLogger().info("BBNickNames selected its Paper implementation for Minecraft " + gameVersion + ".");
            }
            runtime.enable();
        } catch (IOException | ReflectiveOperationException | LinkageError | RuntimeException failure) {
            getLogger().log(Level.SEVERE, "BBNickNames could not enable on Minecraft " + gameVersion
                    + ": " + failure.getMessage(), failure);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        try {
            if (runtime != null) {
                runtime.disable();
            }
        } finally {
            runtime = null;
            bundledLoader = null;
        }
    }

    @Override
    public InputStream getResource(String filename) {
        InputStream resource = bundledLoader == null ? null : bundledLoader.openResource(filename);
        return resource == null ? super.getResource(filename) : resource;
    }

    public MessageConfig messages() {
        return runtime == null ? null : runtime.messages();
    }
}
