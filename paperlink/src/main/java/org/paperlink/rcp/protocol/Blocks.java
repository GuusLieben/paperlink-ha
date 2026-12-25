package org.paperlink.rcp.protocol;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.paperlink.rcp.protocol.Bytes.*;

public final class Blocks {
    public static final int BLOCK_SIZE = 4096;
    public static final int PART_SIZE = 99;
    public static final int MAX_PARTS = 42;
    private Blocks() {}

    public static List<byte[]> parts(byte[] data, int block, byte[] mask) {
        int start = block * BLOCK_SIZE;
        if (block < 0 || start >= data.length || mask.length != 6) return List.of();
        byte[] chunk = Arrays.copyOfRange(data, start, Math.min(start + BLOCK_SIZE, data.length));
        byte[] padded = littleEndian(MAX_PARTS * PART_SIZE).putShort((short) chunk.length)
                .putShort((short) sum(chunk)).put(chunk).array();
        List<byte[]> parts = new ArrayList<>();
        for (int index = 0; index < MAX_PARTS; index++) {
            if ((mask[index / 8] & (1 << (index % 8))) == 0) continue;
            parts.add(Payloads.checksum(concat(new byte[]{(byte) block, (byte) index},
                    Arrays.copyOfRange(padded, index * PART_SIZE, (index + 1) * PART_SIZE))));
        }
        return parts;
    }
}
