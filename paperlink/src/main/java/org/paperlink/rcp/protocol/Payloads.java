package org.paperlink.rcp.protocol;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

import static org.paperlink.rcp.protocol.Bytes.*;

public final class Payloads {
    public static final int IMAGE_MONO = 0x20;
    public static final int IMAGE_COLOR = 0x21;
    public static final int BLOCK_WAIT_MS = 100;
    private Payloads() {}

    public record CheckIn(int temperature, int battery, int hardware, Integer firmware) {
        public static CheckIn decode(byte[] payload) {
            if (payload.length < 9) return null;
            return new CheckIn(payload[3], u16(payload, 4), u8(payload, 6),
                    payload.length >= 11 ? u16(payload, 9) : null);
        }
    }

    public record BlockRequest(byte[] version, int blockId, int dataType, byte[] mask) {
        public static BlockRequest decode(byte[] payload) {
            if (payload.length < 17 || (sum(Arrays.copyOfRange(payload, 1, 17)) & 255) != u8(payload, 0)) return null;
            return new BlockRequest(Arrays.copyOfRange(payload, 1, 9), u8(payload, 9), u8(payload, 10),
                    Arrays.copyOfRange(payload, 11, 17));
        }
    }

    public static byte[] checksum(byte[] bytes) {
        return concat(new byte[]{(byte) sum(bytes)}, bytes);
    }

    // MD5 is the OEPL content version identifier, not a security primitive.
    public static byte[] version(byte[] bytes) {
        try {
            return Arrays.copyOf(MessageDigest.getInstance("MD5").digest(bytes), 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static byte[] availability(byte[] data, int kind, int interval) {
        return checksum(littleEndian(16).put(data.length == 0 ? new byte[8] : version(data))
                .putInt(data.length).put((byte) kind).put((byte) 0).putShort((short) interval).array());
    }

    public static byte[] blockAck() {
        return checksum(littleEndian(2).putShort((short) BLOCK_WAIT_MS).array());
    }
}
