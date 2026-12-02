package kr.meeor.nickname.fabric.server;

import kr.meeor.nickname.common.render.NicknameColorEffects;
import kr.meeor.nickname.common.sync.NicknameRenderState;
import kr.meeor.nickname.common.text.NicknameLine;
import kr.meeor.nickname.common.text.TextDecorationState;
import kr.meeor.nickname.common.text.TextSegment;
import kr.meeor.nickname.server.profile.NicknameProfile;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

final class FabricDisplayNames {
    private FabricDisplayNames() { }

    static Component displayName(ServerPlayer player, FabricNickServer backend, boolean tab) {
        FabricSettings settings = backend.settings();
        NicknameProfile profile = backend.profiles().find(player.getUUID());
        if (profile == null || (tab ? !settings.tabEnabled() || !profile.tabEnabled() : !settings.chatEnabled() || !profile.chatEnabled())) {
            return null;
        }
        NicknameRenderState state = backend.profiles().state(profile, false, settings);
        long now = tab ? 0L : System.currentTimeMillis();

        List<NicknameLine> prefix = new ArrayList<>(state.prefixLines().size());
        for (int index = 0; index < state.prefixLines().size(); index++) {
            NicknameLine line = state.prefixLines().get(index);
            prefix.add(tab
                    ? NicknameColorEffects.applyPrefixTab(line, state, index, state.prefixLines().size())
                    : NicknameColorEffects.applyPrefix(line, state, index, state.prefixLines().size(), now));
        }
        List<NicknameLine> names = new ArrayList<>(state.nicknameLines().size());
        for (int index = 0; index < state.nicknameLines().size(); index++) {
            NicknameLine line = state.nicknameLines().get(index);
            names.add(tab
                    ? NicknameColorEffects.applyTab(line, state, index, state.nicknameLines().size())
                    : NicknameColorEffects.apply(line, state, index, state.nicknameLines().size(), now));
        }

        String separator = tab ? settings.tabSeparator() : settings.chatSeparator();
        MutableComponent component = Component.empty();
        boolean appended = appendLines(component, prefix, separator, false);
        appended = appendLines(component, names, separator, appended);
        return appendLines(component, state.statusLines(), separator, appended)
                ? component : Component.literal(FabricServerPlatform.profileName(player.getGameProfile()));
    }

    static void refreshTab(MinecraftServer server, ServerPlayer player) {
        server.getPlayerList().broadcastAll(new ClientboundPlayerInfoUpdatePacket(
                ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME, player));
    }

    private static boolean appendLines(MutableComponent component, List<NicknameLine> lines, String separator, boolean appended) {
        for (int index = 0; index < lines.size(); index++) {
            if (appended) {
                component.append(index == 0 ? separator : " ");
            }
            for (TextSegment segment : lines.get(index).segments()) {
                TextDecorationState decoration = segment.decoration();
                Style style = Style.EMPTY.withColor(segment.rgb())
                        .withBold(decoration.bold()).withItalic(decoration.italic()).withUnderlined(decoration.underlined())
                        .withStrikethrough(decoration.strikethrough()).withObfuscated(decoration.obfuscated());
                component.append(Component.literal(segment.text()).setStyle(style));
            }
            appended = true;
        }
        return appended;
    }
}
