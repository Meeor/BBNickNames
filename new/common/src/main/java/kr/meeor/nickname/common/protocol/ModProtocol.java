package kr.meeor.nickname.common.protocol;

public final class ModProtocol {
    public static final String CHANNEL = "bbnicknames:main";
    public static final int VERSION = 7;
    public static final int HEADER_BYTES = Integer.BYTES + Integer.BYTES + Long.BYTES + Integer.BYTES;
    public static final int MAX_PAYLOAD_BYTES = 32 * 1024;

    private ModProtocol() {
    }
}
