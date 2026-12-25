package org.paperlink.rcp;

import org.junit.jupiter.api.Test;
import org.paperlink.rcp.protocol.*;
import org.paperlink.rcp.radio.RadioEvent;
import org.paperlink.rcp.radio.RadioProfile.Dialect;
import org.paperlink.rcp.radio.spinel.*;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;
import static org.paperlink.rcp.protocol.Bytes.*;

class ProtocolTest {
    @Test void hdlcEscapesAndRejectsBadCrc() {
        byte[] data = unhex("807e7d1113f80102");
        byte[] encoded = Hdlc.encode(data);
        Hdlc decoder = new Hdlc();
        assertTrue(decoder.feed(Arrays.copyOfRange(encoded, 0, 3)).isEmpty());
        assertArrayEquals(data, decoder.feed(Arrays.copyOfRange(encoded, 3, encoded.length)).getFirst());
        encoded[1] ^= 1;
        assertTrue(decoder.feed(encoded).isEmpty());
    }

    @Test void packedIntegers() {
        for (long value : new long[]{0, 127, 128, 513, 0xFFFFFFFFL}) {
            byte[] data = PackedInteger.encode(value);
            assertEquals(value, PackedInteger.decode(data, 0).value());
        }
        assertThrows(IllegalArgumentException.class, () -> PackedInteger.decode(new byte[]{(byte) 0x80}, 0));
    }

    @Test void macFrameMatchesPython() {
        byte[] frame = MacFrames.encode("0000033506733E1B", "0200000000000001", 1, PacketType.PONG, new byte[]{25});
        assertEquals("41cc0147441b3e7306350300000100000000000002ee19", hex(frame));
        var packet = MacFrames.parse(new RadioEvent.Frame(frame, 25, -38, 255));
        assertEquals("0200000000000001", packet.mac());
        assertEquals(PacketType.PONG, packet.type());
        assertArrayEquals(new byte[]{25}, packet.payload());
    }

    @Test void blockPartsAndAnnouncement() {
        byte[] data = new byte[5624];
        Arrays.fill(data, (byte) 0xFE);
        byte[] mask = unhex("ffffffffffff");
        var parts = Blocks.parts(data, 0, mask);
        assertEquals(42, parts.size());
        assertEquals(102, parts.getFirst().length);
        assertEquals(4096, u16(parts.getFirst(), 3));
        assertEquals((4096 * 254) & 65535, u16(parts.getFirst(), 5));
        assertEquals(1528, u16(Blocks.parts(data, 1, mask).getFirst(), 3));
        assertEquals(2, Blocks.parts(data, 1, unhex("030000000000")).size());
        byte[] announcement = Payloads.availability(data, Payloads.IMAGE_MONO, 1);
        assertEquals(17, announcement.length);
        assertArrayEquals(Payloads.version(data), Arrays.copyOfRange(announcement, 1, 9));
        assertArrayEquals(unhex("0100000000000000000000000000000100"), Payloads.availability(EMPTY, 0, 1));
    }

    @Test void rawFrames() {
        byte[] frame = unhex("010203");
        byte[] metadata = new byte[26];
        metadata[0] = -38; metadata[6] = 25; metadata[7] = (byte) 255;
        byte[] payload = concat(unhex("0500"), frame, new byte[2], metadata);
        var decoded = RawFrames.decode(payload, Dialect.PHOSCON);
        assertArrayEquals(frame, decoded.data());
        assertEquals(-38, decoded.rssi());
        assertEquals(25, decoded.channel());
        assertEquals(255, decoded.lqi());
        payload[7 + 18] = 1;
        assertNull(RawFrames.decode(payload, Dialect.PHOSCON));
        byte[] ot = concat(unhex("0500"), frame, new byte[2], unhex("da000000020019ff010000"));
        assertArrayEquals(frame, RawFrames.decode(ot, Dialect.OPENTHREAD).data());
        assertArrayEquals(unhex("0500010203000019000001"), RawFrames.encode(frame, 25, Dialect.PHOSCON));
        assertEquals(23, RawFrames.encode(frame, 25, Dialect.OPENTHREAD).length);
    }

    @Test void checkIn() {
        var check = Payloads.CheckIn.decode(unhex("00000017a80a0400002800"));
        assertEquals(23, check.temperature());
        assertEquals(2728, check.battery());
        assertEquals(4, check.hardware());
        assertEquals(0x28, check.firmware());
    }
}
