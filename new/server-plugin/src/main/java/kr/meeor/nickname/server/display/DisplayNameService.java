package kr.meeor.nickname.server.display;

import io.papermc.paper.event.player.AsyncChatEvent;
import kr.meeor.nickname.common.render.NicknameColorEffects;
import kr.meeor.nickname.common.sync.NicknameRenderState;
import kr.meeor.nickname.common.text.NicknameLine;
import kr.meeor.nickname.server.config.PluginConfig;
import kr.meeor.nickname.server.profile.NicknameProfile;
import kr.meeor.nickname.server.profile.NicknameProfileRepository;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class DisplayNameService implements Listener {
    private final NicknameProfileRepository profiles;
    private volatile PluginConfig config;
    private final Map<UUID, NicknameRenderState> chatStates = new ConcurrentHashMap<>();
    private final Map<UUID, NameOverride> tabOverrides = new HashMap<>();
    private final Map<UUID, NameOverride> chatOverrides = new HashMap<>();

    public DisplayNameService(NicknameProfileRepository profiles, PluginConfig config) {
        this.profiles = profiles;
        this.config = config;
    }

    public void updateConfig(PluginConfig config) {
        this.config = Objects.requireNonNull(config, "config");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        refresh(event.getPlayer());
    }

    @EventHandler
    public void onChat(AsyncChatEvent event) {
        PluginConfig currentConfig = config;
        if (!currentConfig.chatEnabled()) {
            return;
        }

        NicknameRenderState state = chatStates.get(event.getPlayer().getUniqueId());
        if (state == null) {
            return;
        }

        Component chatName = displayName(state, currentConfig.chatLineSeparator(), state.lastKnownMinecraftName(), DisplayContext.CHAT, System.currentTimeMillis());
        event.renderer((source, sourceDisplayName, message, viewer) ->
                Component.text()
                        .append(chatName)
                        .append(Component.text(": "))
                        .append(message)
                        .build()
        );
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        release(event.getPlayer());
    }

    public void refresh(Player player) {
        UUID playerId = player.getUniqueId();
        NicknameProfile profile = profiles.touch(player);
        NicknameRenderState state = profiles.displayState(player);

        if (config.tabEnabled() && profile.tabEnabled()) {
            Component tabName = displayName(state, config.tabLineSeparator(), player.getName(), DisplayContext.TAB, 0L);
            applyOverride(tabOverrides, playerId, player::playerListName, player::playerListName, tabName);
        } else {
            restoreOverride(tabOverrides.remove(playerId), player::playerListName, player::playerListName);
        }

        if (config.chatEnabled() && profile.chatEnabled()) {
            Component chatName = displayName(state, config.chatLineSeparator(), player.getName(), DisplayContext.CHAT, System.currentTimeMillis());
            applyOverride(chatOverrides, playerId, player::displayName, player::displayName, chatName);
            chatStates.put(playerId, state);
        } else {
            chatStates.remove(playerId);
            restoreOverride(chatOverrides.remove(playerId), player::displayName, player::displayName);
        }
    }

    public void release(Player player) {
        UUID playerId = player.getUniqueId();
        chatStates.remove(playerId);
        restoreOverride(chatOverrides.remove(playerId), player::displayName, player::displayName);
        restoreOverride(tabOverrides.remove(playerId), player::playerListName, player::playerListName);
    }

    private static void applyOverride(Map<UUID, NameOverride> overrides, UUID playerId, Supplier<Component> read,
                                      Consumer<Component> write, Component name) {
        Component current = read.get();
        if (name.equals(current)) {
            return;
        }
        NameOverride previous = overrides.get(playerId);
        Component restoreTo = previous != null && Objects.equals(previous.applied(), current) ? previous.original() : current;
        write.accept(name);
        overrides.put(playerId, new NameOverride(restoreTo, read.get()));
    }

    private static void restoreOverride(NameOverride override, Supplier<Component> read, Consumer<Component> write) {
        if (override != null && Objects.equals(override.applied(), read.get())) {
            write.accept(override.original());
        }
    }

    private static Component displayName(
            NicknameRenderState state,
            String separator,
            String fallbackName,
            DisplayContext context,
            long frameMillis
    ) {
        return NicknameComponentFactory.displayName(
                applyPrefixEffects(state, context, frameMillis),
                applyNicknameEffects(state, context, frameMillis),
                state.statusLines(),
                separator,
                fallbackName
        );
    }

    private static List<NicknameLine> applyPrefixEffects(NicknameRenderState state, DisplayContext context, long frameMillis) {
        List<NicknameLine> lines = new ArrayList<>(state.prefixLines().size());
        for (int i = 0; i < state.prefixLines().size(); i++) {
            NicknameLine line = context == DisplayContext.TAB
                    ? NicknameColorEffects.applyPrefixTab(state.prefixLines().get(i), state, i, state.prefixLines().size())
                    : NicknameColorEffects.applyPrefix(state.prefixLines().get(i), state, i, state.prefixLines().size(), frameMillis);
            lines.add(line);
        }
        return lines;
    }

    private static List<NicknameLine> applyNicknameEffects(NicknameRenderState state, DisplayContext context, long frameMillis) {
        List<NicknameLine> lines = new ArrayList<>(state.nicknameLines().size());
        for (int i = 0; i < state.nicknameLines().size(); i++) {
            NicknameLine line = context == DisplayContext.TAB
                    ? NicknameColorEffects.applyTab(state.nicknameLines().get(i), state, i, state.nicknameLines().size())
                    : NicknameColorEffects.apply(state.nicknameLines().get(i), state, i, state.nicknameLines().size(), frameMillis);
            lines.add(line);
        }
        return lines;
    }

    private record NameOverride(Component original, Component applied) {
    }

    private enum DisplayContext {
        CHAT,
        TAB
    }
}
