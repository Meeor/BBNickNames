package kr.meeor.nickname.server.service;

import kr.meeor.nickname.server.config.PluginConfig;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;

public final class ExternalSourceCleanupListener implements Listener {
    private volatile PluginConfig config;
    private final NicknameApplicationService nicknames;

    public ExternalSourceCleanupListener(PluginConfig config, NicknameApplicationService nicknames) {
        this.config = config;
        this.nicknames = nicknames;
    }

    public void updateConfig(PluginConfig config) {
        this.config = java.util.Objects.requireNonNull(config, "config");
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        if (!config.removeExternalSourcesOnPluginDisable()) {
            return;
        }
        nicknames.removeExternalSourceForAll(event.getPlugin().getName());
    }
}
