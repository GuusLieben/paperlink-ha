package org.paperlink.rcp.protocol;

import org.paperlink.rcp.radio.RadioEvent;
import java.util.Arrays;
import java.util.Locale;

import static org.paperlink.rcp.protocol.Bytes.*;

public final class MacFrames {
    public static final int PAN_ID = 0x4447;
    private MacFrames() {}

    public record Packet(String mac, PacketType type, byte[] payload, int rssi, int lqi) {}

    public static Packet parse(RadioEvent.Frame frame) {
        byte[] data = frame.data();
        if (data.length < 5) return null;
        int control = u16(data, 0);
        int destinationMode = control >> 10 & 3;
        int sourceMode = control >> 14 & 3;
        if ((control & 7) != 1 || (control & 8) != 0 || (control >> 12 & 3) > 1
                || (destinationMode != 2 && destinationMode != 3) || sourceMode != 3) return null;
        int destinationPan = u16(data, 3);
        int offset = 5 + (destinationMode == 2 ? 2 : 8);
        if (data.length < offset + 9) return null;
        int sourcePan = destinationPan;
        if ((control & 0x40) == 0) {
            sourcePan = u16(data, offset);
            offset += 2;
        }
        if ((destinationPan != PAN_ID && sourcePan != PAN_ID) || data.length < offset + 9) return null;
        PacketType type = PacketType.fromCode(u8(data, offset + 8));
        if (type == null) return null;
        String mac = hex(reverse(Arrays.copyOfRange(data, offset, offset + 8))).toUpperCase(Locale.ROOT);
        return new Packet(mac, type, Arrays.copyOfRange(data, offset + 9, data.length), frame.rssi(), frame.lqi());
    }

    public static byte[] encode(String destination, String source, int sequence, PacketType type, byte[] payload) {
        return littleEndian(22 + payload.length).putShort((short) 0xCC41).put((byte) sequence)
                .putShort((short) PAN_ID).put(reverse(unhex(destination))).put(reverse(unhex(source)))
                .put((byte) type.code).put(payload).array();
    }
}
