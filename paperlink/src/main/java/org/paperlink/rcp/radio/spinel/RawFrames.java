package org.paperlink.rcp.radio.spinel;

import org.paperlink.rcp.radio.RadioEvent;
import org.paperlink.rcp.radio.RadioProfile.Dialect;
import java.util.Arrays;
import static org.paperlink.rcp.protocol.Bytes.*;

public final class RawFrames {
    private RawFrames() {}

    public static byte[] encode(byte[] frame, int channel, Dialect dialect) {
        if (channel < 11 || channel > 26 || frame.length < 1 || frame.length > 125)
            throw new IllegalArgumentException("Invalid channel or frame length");
        byte[] result = littleEndian(2 + frame.length + 2 + 4)
                .putShort((short) (frame.length + 2)).put(frame).putShort((short) 0)
                .put((byte) channel).put((byte) 0).put((byte) 0).put((byte) 1).array();
        return dialect == Dialect.OPENTHREAD ? concat(result, new byte[11], new byte[]{(byte) channel}) : result;
    }

    public static RadioEvent.Frame decode(byte[] value, Dialect dialect) {
        if (value.length < 2) return null;
        int length = u16(value, 0);
        if (length < 5 || length > 127 || value.length < length + 2) return null;
        byte[] data = Arrays.copyOfRange(value, 2, length);
        byte[] metadata = Arrays.copyOfRange(value, length + 2, value.length);
        if (dialect == Dialect.PHOSCON) {
            if (metadata.length < 26 || (u16(metadata, 2) & 5) != 0 || metadata[18] != 0) return null;
            return new RadioEvent.Frame(data, u8(metadata, 6), metadata[0], u8(metadata, 7));
        }
        if (metadata.length < 6 || (u16(metadata, 2) & 5) != 0) return null;
        int phyLength = u16(metadata, 4);
        int vendorOffset = 6 + phyLength;
        if (phyLength < 2 || metadata.length < vendorOffset + 2) return null;
        int vendorLength = u16(metadata, vendorOffset);
        int start = vendorOffset + 2;
        if (vendorLength < 1 || metadata.length < start + vendorLength) return null;
        int channel = u8(metadata, 6);
        try {
            if (PackedInteger.decode(Arrays.copyOfRange(metadata, start, start + vendorLength), 0).value() != 0
                    || channel < 11 || channel > 26) return null;
        } catch (IllegalArgumentException ignored) { return null; }
        return new RadioEvent.Frame(data, channel, metadata[0], u8(metadata, 7));
    }
}
