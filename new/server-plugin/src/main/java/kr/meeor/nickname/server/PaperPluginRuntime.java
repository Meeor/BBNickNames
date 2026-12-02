package kr.meeor.nickname.server;

import kr.meeor.nickname.common.protocol.ModProtocol;
import kr.meeor.nickname.api.BBNickNamesApi;
import kr.meeor.nickname.server.bootstrap.PaperLifecycle;
import kr.meeor.nickname.server.command.NickCommand;
import kr.meeor.nickname.server.api.BBNickNamesApiImpl;
import kr.meeor.nickname.server.config.ConfigLoader;
import kr.meeor.nickname.server.config.MessageConfig;
import kr.meeor.nickname.server.config.PluginConfig;
import kr.meeor.nickname.server.display.DisplayNameService;
import kr.meeor.nickname.server.extension.npc.NicknameNpcService;
import kr.meeor.nickname.server.mod.ModCheckService;
import kr.meeor.nickname.server.mod.ModMessageService;
import kr.meeor.nickname.server.profile.NicknameProfileRepository;
import kr.meeor.nickname.server.service.ExternalSourceCleanupListener;
import kr.meeor.nickname.server.service.MojangProfileResolver;
import kr.meeor.nickname.server.service.NicknameApplicationService;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.nio.file.Files;
import java.util.logging.Level;

public final class PaperPluginRuntime implements PaperLifecycle {
    private final JavaPlugin plugin;
    private PluginConfig pluginConfig;
    private MessageConfig messageConfig;
    private ModMessageService modMessageService;
    private ModCheckService modCheckService;
    private NicknameProfileRepository profileRepository;
    private NicknameApplicationService nicknameService;
    private DisplayNameService displayNameService;
    private NicknameNpcService nicknameNpcService;
    private ExternalSourceCleanupListener externalSourceCleanupListener;
    private BBNickNamesApi api;

    public PaperPluginRuntime(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void enable() {
        plugin.saveDefaultConfig();
        ConfigLoader configLoader = new ConfigLoader(plugin);
        configLoader.ensureBundledYaml("messages.yml");
        if (Files.notExists(plugin.getDataFolder().toPath().resolve("players.yml"))) {
            configLoader.ensureBundledYaml("players.yml");
        }
        this.pluginConfig = PluginConfig.load(plugin);
        this.messageConfig = MessageConfig.load(configLoader);
        NicknameProfileRepository repository = new NicknameProfileRepository(plugin, pluginConfig);
        try {
            repository.reloadFromDisk();
        } catch (IllegalStateException exception) {
            plugin.getLogger().log(Level.SEVERE, "BBNickNames cannot start with an unreadable players.yml.", exception);
            plugin.getServer().getPluginManager().disablePlugin(plugin);
            return;
        }
        this.profileRepository = repository;
        this.profileRepository.startAutoSave();
        this.modMessageService = new ModMessageService(plugin, pluginConfig, profileRepository);
        this.displayNameService = new DisplayNameService(profileRepository, pluginConfig);
        this.nicknameService = new NicknameApplicationService(profileRepository, modMessageService, displayNameService, pluginConfig);
        this.nicknameNpcService = new NicknameNpcService(plugin, pluginConfig, modMessageService, nicknameService);
        this.modMessageService.setGuiMessageHandler(nicknameNpcService);
        this.modCheckService = new ModCheckService(plugin, pluginConfig, modMessageService, profileRepository);

        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, ModProtocol.CHANNEL);
        plugin.getServer().getMessenger().registerIncomingPluginChannel(plugin, ModProtocol.CHANNEL, modMessageService);
        plugin.getServer().getPluginManager().registerEvents(displayNameService, plugin);
        plugin.getServer().getPluginManager().registerEvents(modCheckService, plugin);
        plugin.getServer().getPluginManager().registerEvents(modMessageService, plugin);
        plugin.getServer().getPluginManager().registerEvents(nicknameNpcService, plugin);
        this.externalSourceCleanupListener = new ExternalSourceCleanupListener(pluginConfig, nicknameService);
        plugin.getServer().getPluginManager().registerEvents(externalSourceCleanupListener, plugin);
        this.api = new BBNickNamesApiImpl(profileRepository, nicknameService);
        plugin.getServer().getServicesManager().register(
                BBNickNamesApi.class,
                api,
                plugin,
                ServicePriority.Normal
        );
        registerCommands();
        nicknameNpcService.restoreConfiguredNpc();
        for (org.bukkit.entity.Player player : plugin.getServer().getOnlinePlayers()) {
            displayNameService.refresh(player);
        }
        modCheckService.startOnlinePlayers();

        plugin.getLogger().info("BBNickNames server plugin enabled. channel=" + ModProtocol.CHANNEL);
    }

    @Override
    public MessageConfig messages() {
        return messageConfig;
    }

    private void registerCommands() {
        PluginCommand nickCommand = plugin.getCommand("nick");
        if (nickCommand == null) {
            plugin.getLogger().warning("Command 'nick' is missing from plugin.yml.");
            return;
        }
        NickCommand executor = new NickCommand(messageConfig, nicknameService, nicknameNpcService, new MojangProfileResolver(plugin), this::reloadRuntimeConfiguration);
        nickCommand.setExecutor(executor);
        nickCommand.setTabCompleter(executor);
    }

    private synchronized MessageConfig reloadRuntimeConfiguration() {
        try {
            plugin.reloadConfig();
            ConfigLoader loader = new ConfigLoader(plugin);
            PluginConfig nextConfig = PluginConfig.load(plugin);
            MessageConfig nextMessages = MessageConfig.load(loader);

            profileRepository.reloadFromDisk();
            profileRepository.updateConfig(nextConfig);
            modMessageService.updateConfig(nextConfig);
            modCheckService.updateConfig(nextConfig);
            displayNameService.updateConfig(nextConfig);
            nicknameService.updateConfig(nextConfig);
            nicknameNpcService.updateConfig(nextConfig);
            externalSourceCleanupListener.updateConfig(nextConfig);
            this.pluginConfig = nextConfig;
            this.messageConfig = nextMessages;

            for (org.bukkit.entity.Player player : plugin.getServer().getOnlinePlayers()) {
                displayNameService.refresh(player);
            }
            for (org.bukkit.entity.Player viewer : plugin.getServer().getOnlinePlayers()) {
                modMessageService.sendFullSync(viewer);
            }
            return nextMessages;
        } catch (RuntimeException exception) {
            plugin.getLogger().log(Level.SEVERE, "Failed to reload BBNickNames configuration", exception);
            throw exception;
        }
    }

    @Override
    public void disable() {
        if (modCheckService != null) {
            modCheckService.shutdown();
            modCheckService = null;
        }
        if (displayNameService != null) {
            plugin.getServer().getOnlinePlayers().forEach(displayNameService::release);
            displayNameService = null;
        }
        if (profileRepository != null) {
            profileRepository.shutdown();
            profileRepository = null;
        }
        if (api != null) {
            plugin.getServer().getServicesManager().unregister(BBNickNamesApi.class, api);
            api = null;
        }
        plugin.getServer().getMessenger().unregisterIncomingPluginChannel(plugin);
        plugin.getServer().getMessenger().unregisterOutgoingPluginChannel(plugin);
    }
}
