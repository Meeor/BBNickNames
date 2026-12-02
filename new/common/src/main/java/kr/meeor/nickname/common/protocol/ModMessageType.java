package kr.meeor.nickname.common.protocol;

import java.util.HashMap;
import java.util.Map;

public enum ModMessageType {
    HELLO(1),
    HELLO_REQUEST(2),
    HELLO_ACK(3),
    SYNC_FULL(10),
    SYNC_PLAYER(11),
    REMOVE_PLAYER(12),
    NICKNAME_SUBMIT(20),
    GUI_CLOSED(21),
    OPEN_NICKNAME_GUI(30),
    CLOSE_NICKNAME_GUI(31),
    ERROR(99);

    private static final Map<Integer, ModMessageType> BY_ID = new HashMap<>();

    static {
        for (ModMessageType type : values()) {
            BY_ID.put(type.id, type);
        }
    }

    private final int id;

    ModMessageType(int id) {
        this.id = id;
    }

    public int id() {
        return id;
    }

    public static ModMessageType fromId(int id) {
        return BY_ID.get(id);
    }
}
