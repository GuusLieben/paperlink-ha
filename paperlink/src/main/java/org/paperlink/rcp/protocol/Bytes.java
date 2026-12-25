package org.paperlink.rcp.protocol;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HexFormat;

public final class Bytes {
    public static final byte[] EMPTY = new byte[0];
    private Bytes() {}

    public static ByteBuffer littleEndian(int length) {
        return ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN);
    }

    public static int u8(byte[] bytes, int offset) {
        return Byte.toUnsignedInt(bytes[offset]);
    }

    public static int u16(byte[] bytes, int offset) {
        return u8(bytes, offset) | u8(bytes, offset + 1) << 8;
    }

    public static byte[] concat(byte[]... arrays) {
        int length = 0;
        for (byte[] array : arrays) length += array.length;
        ByteBuffer result = ByteBuffer.allocate(length);
        for (byte[] array : arrays) result.put(array);
        return result.array();
    }

    public static byte[] reverse(byte[] bytes) {
        byte[] result = bytes.clone();
        for (int i = 0; i < bytes.length; i++) result[i] = bytes[bytes.length - i - 1];
        return result;
    }

    public static String hex(byte[] bytes) { return HexFormat.of().formatHex(bytes); }
    public static byte[] unhex(String hex) { return HexFormat.of().parseHex(hex); }

    public static int sum(byte[] bytes) {
        int sum = 0;
        for (byte value : bytes) sum += Byte.toUnsignedInt(value);
        return sum;
    }
}
