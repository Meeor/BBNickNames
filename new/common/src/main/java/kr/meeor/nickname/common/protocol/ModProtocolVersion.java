package kr.meeor.nickname.common.protocol;

public final class ModProtocolVersion {
    public static final int CURRENT = ModProtocol.VERSION;

    private ModProtocolVersion() {
    }

    public static boolean isCurrent(int version) {
        return version == CURRENT;
    }
}
