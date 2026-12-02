package kr.meeor.nickname.common.protocol;

import kr.meeor.nickname.common.sync.NicknameRenderState;
import kr.meeor.nickname.common.sync.NicknameLineMode;
import kr.meeor.nickname.common.text.NicknameAnimationMode;
import kr.meeor.nickname.common.text.NicknameColorMode;
import kr.meeor.nickname.common.text.NicknameLine;
import kr.meeor.nickname.common.text.TextDecorationState;
import kr.meeor.nickname.common.text.TextSegment;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class NicknameSyncCodec {
    private static final int MAX_STATES = 512;
    private static final int MAX_LINES = 16;
    private static final int MAX_SEGMENTS = 64;
    private static final int MAX_STRING_BYTES = 256;
    private static final int MAX_GRADIENT_COLORS = 8;

    private NicknameSyncCodec() {
    }

    public static byte[] encodeSyncPayload(NicknameSyncPayload payload) {
        return write(out -> {
            out.writeInt(payload.states().size());
            for (NicknameRenderState state : payload.states()) {
                writeState(out, state);
            }
        });
    }

    /**
     * Returns one SYNC_FULL payload followed by any SYNC_PLAYER payloads that did not fit.
     * Only the first message should replace the receiver's existing state.
     */
    public static List<byte[]> encodeFullSyncPayloads(NicknameSyncPayload payload) {
        return encodeFullSyncPayloads(payload, ModProtocol.MAX_PAYLOAD_BYTES);
    }

    public static List<byte[]> encodeFullSyncPayloads(NicknameSyncPayload payload, int maxPayloadBytes) {
        if (maxPayloadBytes < Integer.BYTES || maxPayloadBytes > ModProtocol.MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("invalid nickname sync payload limit: " + maxPayloadBytes);
        }
        List<byte[]> states = new ArrayList<>(payload.states().size());
        for (NicknameRenderState state : payload.states()) {
            byte[] encoded = encodeState(state);
            if (encoded.length > maxPayloadBytes) {
                throw new IllegalArgumentException("nickname state exceeds the payload limit: " + state.ownerUuid());
            }
            states.add(encoded);
        }

        int fullSyncBytes = Integer.BYTES;
        int fullSyncCount = 0;
        for (byte[] state : states) {
            if (fullSyncCount == MAX_STATES || state.length > maxPayloadBytes - fullSyncBytes) {
                break;
            }
            fullSyncBytes += state.length;
            fullSyncCount++;
        }

        List<byte[]> firstBatch = states.subList(0, fullSyncCount);
        byte[] fullSync = write(out -> {
            out.writeInt(firstBatch.size());
            for (byte[] state : firstBatch) {
                out.write(state);
            }
        });
        List<byte[]> payloads = new ArrayList<>(states.size() - fullSyncCount + 1);
        payloads.add(fullSync);
        payloads.addAll(states.subList(fullSyncCount, states.size()));
        return payloads;
    }

    public static NicknameSyncPayload decodeSyncPayload(byte[] bytes) throws ProtocolException {
        return read(bytes, in -> {
            int size = readBoundedCount(in, MAX_STATES, "states");
            List<NicknameRenderState> states = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                states.add(readState(in));
            }
            ensureFullyRead(in);
            return new NicknameSyncPayload(states);
        });
    }

    public static byte[] encodeState(NicknameRenderState state) {
        return write(out -> writeState(out, state));
    }

    public static NicknameRenderState decodeState(byte[] bytes) throws ProtocolException {
        return read(bytes, in -> {
            NicknameRenderState state = readState(in);
            ensureFullyRead(in);
            return state;
        });
    }

    public static byte[] encodeUuid(UUID uuid) {
        return write(out -> writeUuid(out, uuid));
    }

    public static UUID decodeUuid(byte[] bytes) throws ProtocolException {
        return read(bytes, in -> {
            UUID uuid = readUuid(in);
            ensureFullyRead(in);
            return uuid;
        });
    }

    private static void writeState(DataOutputStream out, NicknameRenderState state) throws IOException {
        writeUuid(out, state.ownerUuid());
        writeString(out, state.lastKnownMinecraftName());
        out.writeBoolean(state.overheadEnabled());
        writeLines(out, state.nicknameLines());
        writeLines(out, state.prefixLines());
        writeLines(out, state.statusLines());
        out.writeInt(state.colorMode().ordinal());
        out.writeInt(state.animationMode().ordinal());
        writeString(out, state.nicknameLineSelector());
        out.writeInt(state.defaultColorRgb());
        writeColors(out, state.gradientColorsRgb());
        writeLineModes(out, state.nicknameLineModes());
        out.writeInt(state.prefixColorMode().ordinal());
        out.writeInt(state.prefixAnimationMode().ordinal());
        writeString(out, state.prefixLineSelector());
        out.writeInt(state.prefixDefaultColorRgb());
        writeColors(out, state.prefixGradientColorsRgb());
        writeLineModes(out, state.prefixLineModes());
        writeString(out, state.prefixNicknameSeparator());
        out.writeLong(state.revision());
    }

    private static NicknameRenderState readState(DataInputStream in) throws IOException, ProtocolException {
        UUID ownerUuid = readUuid(in);
        String lastKnownMinecraftName = readString(in);
        boolean overheadEnabled = in.readBoolean();
        List<NicknameLine> nicknameLines = readLines(in);
        List<NicknameLine> prefixLines = readLines(in);
        List<NicknameLine> statusLines = readLines(in);
        NicknameColorMode colorMode = readEnum(in.readInt(), NicknameColorMode.values(), "color mode");
        NicknameAnimationMode animationMode = readEnum(in.readInt(), NicknameAnimationMode.values(), "animation mode");
        String nicknameLineSelector = readString(in);
        int defaultColorRgb = in.readInt();
        List<Integer> gradientColorsRgb = readColors(in);
        List<NicknameLineMode> nicknameLineModes = readLineModes(in);
        NicknameColorMode prefixColorMode = readEnum(in.readInt(), NicknameColorMode.values(), "prefix color mode");
        NicknameAnimationMode prefixAnimationMode = readEnum(in.readInt(), NicknameAnimationMode.values(), "prefix animation mode");
        String prefixLineSelector = readString(in);
        int prefixDefaultColorRgb = in.readInt();
        List<Integer> prefixGradientColorsRgb = readColors(in);
        List<NicknameLineMode> prefixLineModes = readLineModes(in);
        String prefixNicknameSeparator = readString(in);
        long revision = in.readLong();
        return new NicknameRenderState(
                ownerUuid,
                lastKnownMinecraftName,
                overheadEnabled,
                nicknameLines,
                prefixLines,
                statusLines,
                colorMode,
                animationMode,
                nicknameLineSelector,
                defaultColorRgb,
                gradientColorsRgb,
                nicknameLineModes,
                prefixColorMode,
                prefixAnimationMode,
                prefixLineSelector,
                prefixDefaultColorRgb,
                prefixGradientColorsRgb,
                prefixLineModes,
                prefixNicknameSeparator,
                revision
        );
    }

    private static void writeColors(DataOutputStream out, List<Integer> colors) throws IOException {
        out.writeInt(colors.size());
        for (Integer color : colors) {
            out.writeInt(color == null ? 0xFFFFFF : color & 0xFFFFFF);
        }
    }

    private static List<Integer> readColors(DataInputStream in) throws IOException, ProtocolException {
        int count = readBoundedCount(in, MAX_GRADIENT_COLORS, "gradient colors");
        List<Integer> colors = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            colors.add(in.readInt() & 0xFFFFFF);
        }
        return colors;
    }

    private static void writeLineModes(DataOutputStream out, List<NicknameLineMode> modes) throws IOException {
        out.writeInt(modes.size());
        for (NicknameLineMode mode : modes) {
            NicknameLineMode safe = mode == null ? NicknameLineMode.NONE : mode;
            out.writeInt(safe.colorMode().ordinal());
            out.writeInt(safe.animationMode().ordinal());
        }
    }

    private static List<NicknameLineMode> readLineModes(DataInputStream in) throws IOException, ProtocolException {
        int count = readBoundedCount(in, MAX_LINES, "line modes");
        List<NicknameLineMode> modes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            modes.add(new NicknameLineMode(
                    readEnum(in.readInt(), NicknameColorMode.values(), "line color mode"),
                    readEnum(in.readInt(), NicknameAnimationMode.values(), "line animation mode")
            ));
        }
        return modes;
    }

    private static void writeLines(DataOutputStream out, List<NicknameLine> lines) throws IOException {
        out.writeInt(lines.size());
        for (NicknameLine line : lines) {
            out.writeInt(line.segments().size());
            for (TextSegment segment : line.segments()) {
                writeString(out, segment.text());
                out.writeInt(segment.rgb());
                TextDecorationState decoration = segment.decoration();
                out.writeBoolean(decoration.bold());
                out.writeBoolean(decoration.italic());
                out.writeBoolean(decoration.underlined());
                out.writeBoolean(decoration.strikethrough());
                out.writeBoolean(decoration.obfuscated());
            }
        }
    }

    private static List<NicknameLine> readLines(DataInputStream in) throws IOException, ProtocolException {
        int lineCount = readBoundedCount(in, MAX_LINES, "lines");
        List<NicknameLine> lines = new ArrayList<>(lineCount);
        for (int lineIndex = 0; lineIndex < lineCount; lineIndex++) {
            int segmentCount = readBoundedCount(in, MAX_SEGMENTS, "segments");
            List<TextSegment> segments = new ArrayList<>(segmentCount);
            for (int segmentIndex = 0; segmentIndex < segmentCount; segmentIndex++) {
                segments.add(new TextSegment(
                        readString(in),
                        in.readInt(),
                        new TextDecorationState(
                                in.readBoolean(),
                                in.readBoolean(),
                                in.readBoolean(),
                                in.readBoolean(),
                                in.readBoolean()
                        )
                ));
            }
            lines.add(new NicknameLine(segments));
        }
        return lines;
    }

    private static void writeUuid(DataOutputStream out, UUID uuid) throws IOException {
        out.writeLong(uuid.getMostSignificantBits());
        out.writeLong(uuid.getLeastSignificantBits());
    }

    private static UUID readUuid(DataInputStream in) throws IOException {
        return new UUID(in.readLong(), in.readLong());
    }

    private static void writeString(DataOutputStream out, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_STRING_BYTES) {
            throw new IllegalArgumentException("string is too large: " + bytes.length);
        }
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static String readString(DataInputStream in) throws IOException, ProtocolException {
        int length = readBoundedCount(in, MAX_STRING_BYTES, "string bytes");
        byte[] bytes = in.readNBytes(length);
        if (bytes.length != length) {
            throw new ProtocolException("truncated string");
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static int readBoundedCount(DataInputStream in, int max, String label) throws IOException, ProtocolException {
        int count = in.readInt();
        if (count < 0 || count > max) {
            throw new ProtocolException("invalid " + label + " count: " + count);
        }
        return count;
    }

    private static <E extends Enum<E>> E readEnum(int ordinal, E[] values, String label) throws ProtocolException {
        if (ordinal < 0 || ordinal >= values.length) {
            throw new ProtocolException("invalid " + label + ": " + ordinal);
        }
        return values[ordinal];
    }

    private static void ensureFullyRead(DataInputStream in) throws IOException, ProtocolException {
        if (in.available() != 0) {
            throw new ProtocolException("payload has trailing bytes");
        }
    }

    private static byte[] write(Writer writer) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            writer.write(out);
            out.flush();
            return bytes.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("failed to encode nickname sync payload", ex);
        }
    }

    private static <T> T read(byte[] bytes, Reader<T> reader) throws ProtocolException {
        try {
            return reader.read(new DataInputStream(new ByteArrayInputStream(bytes == null ? new byte[0] : bytes)));
        } catch (IOException ex) {
            throw new ProtocolException("failed to decode nickname sync payload: " + ex.getMessage());
        }
    }

    @FunctionalInterface
    private interface Writer {
        void write(DataOutputStream out) throws IOException;
    }

    @FunctionalInterface
    private interface Reader<T> {
        T read(DataInputStream in) throws IOException, ProtocolException;
    }
}
