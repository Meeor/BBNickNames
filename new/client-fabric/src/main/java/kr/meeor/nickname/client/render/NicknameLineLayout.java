package kr.meeor.nickname.client.render;

import kr.meeor.nickname.common.render.NicknameColorEffects;
import kr.meeor.nickname.common.sync.NicknameRenderState;
import kr.meeor.nickname.common.text.NicknameLine;
import kr.meeor.nickname.common.text.NicknameTextPolicy;
import kr.meeor.nickname.common.text.TextDecorationState;
import kr.meeor.nickname.common.text.TextSegment;

import java.util.ArrayList;
import java.util.List;

public final class NicknameLineLayout {
    private NicknameLineLayout() {
    }

    public static List<NicknameLine> visibleLines(NicknameRenderState state, long frameMillis) {
        List<NicknameLine> prefix = state.prefixLines();
        List<NicknameLine> nickname = state.nicknameLines();
        String separator = state.prefixNicknameSeparator();
        List<NicknameLine> lines = new ArrayList<>(
                prefix.size() + nickname.size() + state.statusLines().size()
        );
        for (int index = 0; index < prefix.size(); index++) {
            lines.add(NicknameColorEffects.applyPrefix(prefix.get(index), state, index, prefix.size(), frameMillis));
        }
        for (int index = 0; index < nickname.size(); index++) {
            NicknameLine nickLine = NicknameColorEffects.apply(nickname.get(index), state, index, nickname.size(), frameMillis);
            if (index == 0 && !prefix.isEmpty() && !separator.contains("\\n")) {
                int lastPrefix = lines.size() - 1;
                lines.set(lastPrefix, join(lines.get(lastPrefix), nickLine, separator));
            } else {
                lines.add(nickLine);
            }
        }
        state.statusLines().stream().map(NicknameColorEffects::applyStatus).forEach(lines::add);
        return lines;
    }

    private static NicknameLine join(NicknameLine prefix, NicknameLine nickname, String separator) {
        List<TextSegment> segments = new ArrayList<>(prefix.segments().size() + nickname.segments().size() + 1);
        segments.addAll(prefix.segments());
        if (!separator.isEmpty()) {
            segments.add(new TextSegment(separator, NicknameTextPolicy.WHITE_RGB, TextDecorationState.NONE));
        }
        segments.addAll(nickname.segments());
        return new NicknameLine(segments);
    }

    public static int yOffsetFor(int lineIndex, int lineCount) {
        return -(lineCount - lineIndex - 1) * 10;
    }
}
