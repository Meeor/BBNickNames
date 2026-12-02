package kr.meeor.nickname.server.bootstrap;

import kr.meeor.nickname.server.config.MessageConfig;

public interface PaperLifecycle {
    void enable();

    void disable();

    MessageConfig messages();
}
