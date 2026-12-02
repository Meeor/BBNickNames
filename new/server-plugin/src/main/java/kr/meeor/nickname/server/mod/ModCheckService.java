package kr.meeor.nickname.server.mod;

import net.kyori.adventure.text.Component;
import kr.meeor.nickname.server.profile.NicknameProfileRepository;
import kr.meeor.nickname.server.config.PluginConfig;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ModCheckService implements Listener {
    private final Plugin plugin;
    private volatile PluginConfig config;
    private final ModMessageService messageService;
    private final NicknameProfileRepository profiles;
    private final Map<UUID, BukkitTask> pendingChecks = new ConcurrentHashMap<>();

    public ModCheckService(Plugin plugin, PluginConfig config, ModMessageService messageService, NicknameProfileRepository profiles) {
        this.plugin = plugin;
        this.config = config;
        this.messageService = messageService;
        this.profiles = profiles;
    }

    public void updateConfig(PluginConfig config) {
        this.config = java.util.Objects.requireNonNull(config, "config");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        profiles.touch(event.getPlayer());
        startHandshake(event.getPlayer());
    }

    public void startOnlinePlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            profiles.touch(player);
            startHandshake(player);
        }
    }

    public void startHandshake(Player player) {
        UUID playerId = player.getUniqueId();
        complete(playerId);
        messageService.sessions().remove(playerId);
        if (!config.modCheckEnabled()) {
            return;
        }

        messageService.onHandshake(playerId, () -> complete(playerId));
        debug("HANDSHAKE_START player=" + player.getName());

        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            private int elapsedTicks;

            @Override
            public void run() {
                elapsedTicks += config.modCheckProbeIntervalTicks();
                Player online = Bukkit.getPlayer(playerId);
                if (online == null) {
                    complete(playerId);
                    return;
                }
                if (messageService.sessions().isModCapable(playerId)) {
                    complete(playerId);
                    return;
                }
                if (elapsedTicks >= config.modCheckTimeoutTicks()) {
                    complete(playerId);
                    debug("HANDSHAKE_TIMEOUT player=" + online.getName());
                    if (config.shouldKickForMissingMod()) {
                        plugin.getLogger().warning("Kicking " + online.getName() + " because the BBNickNames handshake timed out after "
                                + config.modCheckTimeoutTicks() + " ticks.");
                        online.kick(Component.text(config.modCheckKickMessage()));
                    }
                    return;
                }

                debug("HANDSHAKE_RETRY player=" + online.getName() + " elapsedTicks=" + elapsedTicks);
                messageService.sendHelloRequest(online);
            }
        }, config.modCheckProbeIntervalTicks(), config.modCheckProbeIntervalTicks());
        pendingChecks.put(playerId, task);
        messageService.sendHelloRequest(player);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        complete(playerId);
        messageService.broadcastRemove(playerId);
        messageService.sessions().remove(playerId);
    }

    public void shutdown() {
        for (UUID playerId : pendingChecks.keySet()) {
            complete(playerId);
        }
        messageService.shutdown();
    }

    private void complete(UUID playerId) {
        messageService.clearHandshake(playerId);
        BukkitTask task = pendingChecks.remove(playerId);
        if (task != null) {
            task.cancel();
        }
    }

    private void debug(String message) {
        if (config.debug()) {
            plugin.getLogger().info("[BBNickNames-Debug] " + message);
        }
    }
}
