package org.paperlink.rcp;

import org.junit.jupiter.api.Test;
import org.paperlink.rcp.radio.*;
import org.paperlink.rcp.radio.spinel.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.paperlink.rcp.protocol.Bytes.*;

class SpinelRadioTest {
    @Test void phosconStartupUsesProvenSequence() {
        var serial = new FakeSerial();
        try (var radio = new SpinelRadio("fake", RadioProfile.fromEnvironment(Map.of()), serial, false)) {
            assertEquals("fake-rcp", radio.start(25));
            assertEquals(List.of("get:2", "reset:2", "set:32", "set:33", "set:56", "set:59", "set:55"), serial.commands);
            assertEquals("conbee-ii", radio.info().get("profile"));
        }
    }

    @Test void openThreadStartupProbesCapabilitiesAndOmitsPhosconProperty() {
        var serial = new FakeSerial();
        var profile = RadioProfile.fromEnvironment(Map.of("OEPL_RADIO_PROFILE", "sonoff-zbdongle-e"));
        try (var radio = new SpinelRadio("fake", profile, serial, false)) {
            assertEquals("fake-rcp", radio.start(25));
            assertEquals(List.of("reset:1", "get:2", "get:1", "get:5", "get:8", "get:34", "set:32", "set:33", "set:56", "set:55"), serial.commands);
            assertEquals(460800, radio.info().get("baudrate"));
            assertEquals(List.of(34L, 513L), radio.info().get("capabilities"));
            int token = radio.transmit(unhex("010203"), 25);
            var result = assertInstanceOf(RadioEvent.TxResult.class, radio.receive());
            assertEquals(token, result.token());
            assertEquals(0, result.status());
        }
    }

    private static final class FakeSerial implements ByteTransport {
        private final Hdlc decoder = new Hdlc();
        private final Deque<byte[]> incoming = new ArrayDeque<>();
        private final List<String> commands = new ArrayList<>();
        @Override public byte[] read() { return incoming.isEmpty() ? EMPTY : incoming.removeFirst(); }
        @Override public void write(byte[] bytes) {
            for (byte[] frame : decoder.feed(bytes)) {
                int tid = frame[0] & 15;
                var command = PackedInteger.decode(frame, 1);
                if (command.value() == 1) {
                    commands.add("reset:" + u8(frame, command.next()));
                    reply(0,0,PackedInteger.encode(112));
                    continue;
                }
                var property = PackedInteger.decode(frame, command.next());
                int prop = (int) property.value();
                commands.add((command.value() == 2 ? "get:" : "set:") + prop);
                if (command.value() == 3 && prop == 0x71) {
                    reply(tid,0,new byte[]{0});
                    continue;
                }
                byte[] result = switch (prop) {
                    case 1 -> new byte[]{4,3};
                    case 2 -> "fake-rcp\0".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    case 5 -> concat(PackedInteger.encode(34),PackedInteger.encode(513));
                    case 8 -> new byte[8];
                    case 34 -> new byte[]{11,25,26};
                    default -> new byte[]{1};
                };
                reply(tid,prop,result);
            }
        }
        private void reply(int tid,int property,byte[] data) {
            incoming.add(Hdlc.encode(concat(new byte[]{(byte)(0x80|tid),6},PackedInteger.encode(property),data)));
        }
        @Override public void close() {}
    }
}
