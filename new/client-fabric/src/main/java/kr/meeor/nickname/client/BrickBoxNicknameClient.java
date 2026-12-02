package kr.meeor.nickname.client;

import kr.meeor.nickname.client.network.NicknameClientNetwork;
import net.fabricmc.api.ClientModInitializer;

public final class BrickBoxNicknameClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        NicknameClientNetwork.register();
    }
}
