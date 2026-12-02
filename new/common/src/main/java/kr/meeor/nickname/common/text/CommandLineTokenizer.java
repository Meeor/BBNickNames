package kr.meeor.nickname.common.text;

import java.util.ArrayList;
import java.util.List;

public final class CommandLineTokenizer {
    private CommandLineTokenizer() {
    }

    public static Result tokenize(String[] rawArgs) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        boolean escaping = false;
        boolean tokenStarted = false;

        String joined = String.join(" ", rawArgs);
        for (int index = 0; index < joined.length(); index++) {
            char value = joined.charAt(index);
            if (escaping) {
                if (value == '"' || value == '\\') {
                    current.append(value);
                } else {
                    current.append('\\').append(value);
                }
                escaping = false;
                tokenStarted = true;
                continue;
            }
            if (value == '\\' && quoted) {
                escaping = true;
                continue;
            }
            if (value == '"') {
                quoted = !quoted;
                tokenStarted = true;
                continue;
            }
            if (Character.isWhitespace(value) && !quoted) {
                if (tokenStarted) {
                    tokens.add(current.toString());
                    current.setLength(0);
                    tokenStarted = false;
                }
                continue;
            }
            current.append(value);
            tokenStarted = true;
        }
        if (escaping) {
            current.append('\\');
        }
        if (quoted) {
            return new Result(List.of(), false);
        }
        if (tokenStarted) {
            tokens.add(current.toString());
        }
        return new Result(tokens, true);
    }

    public record Result(List<String> tokens, boolean valid) {
        public Result {
            tokens = List.copyOf(tokens);
        }
    }
}
