package kr.meeor.nickname.client.render;

import kr.meeor.nickname.client.config.NicknameRenderConfig;
import kr.meeor.nickname.common.sync.NicknameRenderState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.util.UUID;

public final class NicknameVisibility {
    private NicknameVisibility() {
    }

    public static boolean shouldRender(NicknameRenderConfig config, boolean invisible, boolean spectator, NicknameRenderState renderState) {
        if (!config.enabled() || renderState == null || !renderState.overheadEnabled()) {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer viewer = minecraft.player;
        if (viewer == null || minecraft.level == null) {
            return false;
        }

        UUID ownerUuid = renderState.ownerUuid();
        if (!config.selfVisible() && viewer.getUUID().equals(ownerUuid)) {
            return false;
        }

        boolean spectatorPair = spectator && viewer.isSpectator();
        if (invisible && !spectatorPair) {
            return false;
        }

        return !spectator || spectatorPair;
    }
}
