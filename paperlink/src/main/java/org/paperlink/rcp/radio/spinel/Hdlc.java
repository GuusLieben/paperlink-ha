package org.paperlink.rcp.radio.spinel;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class Hdlc {
    private static final int FLAG = 0x7E, ESCAPE = 0x7D;
    private static final int MAX_FRAME = 1024;
    private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    private boolean inFrame;
    private boolean escaped;

    public static int crc(byte[] data) {
        int value = 0xFFFF;
        for (byte b : data) {
            value ^= Byte.toUnsignedInt(b);
            for (int bit = 0; bit < 8; bit++)
                value = (value >>> 1) ^ ((value & 1) != 0 ? 0x8408 : 0);
        }
        return value;
    }

    private static void escapedWrite(ByteArrayOutputStream output, int value) {
        switch (value) {
            case FLAG, ESCAPE, 0x11, 0x13, 0xF8 -> {
                output.write(ESCAPE);
                output.write(value ^ 0x20);
            }
            default -> output.write(value);
        }
    }

    public static byte[] encode(byte[] bytes) {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        result.write(FLAG);
        for (byte b : bytes) escapedWrite(result, Byte.toUnsignedInt(b));
        int checksum = crc(bytes) ^ 0xFFFF;
        escapedWrite(result, checksum & 255);
        escapedWrite(result, checksum >>> 8);
        result.write(FLAG);
        return result.toByteArray();
    }

    public List<byte[]> feed(byte[] bytes) {
        List<byte[]> result = new ArrayList<>();
        for (byte b : bytes) {
            int value = Byte.toUnsignedInt(b);
            if (value == FLAG) {
                byte[] frame = buffer.toByteArray();
                if (inFrame && !escaped && frame.length >= 3 && crc(frame) == 0xF0B8)
                    result.add(Arrays.copyOf(frame, frame.length - 2));
                buffer.reset();
                escaped = false;
                inFrame = true;
            } else if (inFrame) {
                if (escaped) {
                    buffer.write(value ^ 0x20);
                    escaped = false;
                } else if (value == ESCAPE) escaped = true;
                else buffer.write(value);
                if (buffer.size() > MAX_FRAME) {
                    buffer.reset();
                    inFrame = false;
                }
            }
        }
        return result;
    }
}
