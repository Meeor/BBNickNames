package kr.meeor.nickname.common.text;

import java.util.List;

public record NicknameLine(List<TextSegment> segments) {
    public NicknameLine {
        segments = List.copyOf(segments);
    }
}
