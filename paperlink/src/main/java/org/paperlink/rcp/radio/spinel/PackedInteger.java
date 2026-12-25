package org.paperlink.rcp.radio.spinel;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import static org.paperlink.rcp.protocol.Bytes.u8;

public final class PackedInteger {
    private PackedInteger() {}
    public record Decoded(long value, int next) {}

    public static byte[] encode(long value) {
        if (value < 0 || value > 0xFFFFFFFFL) throw new IllegalArgumentException("Invalid packed integer");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        while (value >= 128) {
            output.write((int) (value & 127) | 128);
            value >>>= 7;
        }
        output.write((int) value);
        return output.toByteArray();
    }

    public static Decoded decode(byte[] bytes, int offset) {
        long value = 0;
        for (int shift = 0; shift < 35 && offset < bytes.length; shift += 7) {
            int b = u8(bytes, offset++);
            value |= (long) (b & 127) << shift;
            if (b < 128 && value <= 0xFFFFFFFFL) return new Decoded(value, offset);
            if (b < 128) break;
        }
        throw new IllegalArgumentException("Malformed packed integer");
    }

    public static List<Long> decodeList(byte[] bytes) {
        List<Long> result = new ArrayList<>();
        for (int offset = 0; offset < bytes.length;) {
            Decoded decoded = decode(bytes, offset);
            result.add(decoded.value());
            offset = decoded.next();
        }
        return result;
    }
}
