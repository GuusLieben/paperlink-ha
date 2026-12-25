package org.paperlink.rcp.radio.spinel;

import org.paperlink.rcp.radio.ByteTransport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import static org.paperlink.rcp.protocol.Bytes.*;
import static org.paperlink.rcp.radio.spinel.Spinel.*;

public final class SpinelTransport implements AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger(SpinelTransport.class);
    private final ByteTransport serial;
    private final Hdlc decoder = new Hdlc();
    private final Deque<byte[]> frames = new ArrayDeque<>();
    private final boolean trace;
    private int tid;

    record Message(int tid, long property, byte[] data) {}

    public SpinelTransport(ByteTransport serial, boolean trace) {
        this.serial = serial;
        this.trace = trace;
        try {
            serial.write(new byte[]{0x7E});
        } catch (RuntimeException e) {
            serial.close();
            throw e;
        }
    }

    int send(int command, byte[] payload) {
        tid = tid % 15 + 1;
        byte[] bytes = concat(new byte[]{(byte) (0x80 | tid)}, PackedInteger.encode(command), payload);
        if (trace) LOG.info("Spinel TX {}", hex(bytes));
        serial.write(Hdlc.encode(bytes));
        return tid;
    }

    Message receive() {
        if (frames.isEmpty()) frames.addAll(decoder.feed(serial.read()));
        while (!frames.isEmpty()) {
            byte[] data = frames.removeFirst();
            if (trace) LOG.info("Spinel RX {}", hex(data));
            if (data.length == 0 || (data[0] & 0xF0) != 0x80) continue;
            try {
                var command = PackedInteger.decode(data, 1);
                var property = PackedInteger.decode(data, command.next());
                if (command.value() == IS)
                    return new Message(data[0] & 15, property.value(), Arrays.copyOfRange(data, property.next(), data.length));
            } catch (IllegalArgumentException ignored) {
                // Invalid input is discarded instead of interrupting the radio session.
            }
        }
        return null;
    }

    private byte[] request(int command, int property, byte[] value) {
        int token = send(command, concat(PackedInteger.encode(property), value));
        long deadline = System.nanoTime() + PROPERTY_TIMEOUT;
        while (System.nanoTime() < deadline && !Thread.currentThread().isInterrupted()) {
            Message reply = receive();
            if (reply == null || reply.tid() != token) continue;
            if (reply.property() == property) return reply.data();
            if (reply.property() == LAST_STATUS) {
                long status = PackedInteger.decode(reply.data(), 0).value();
                if (status == 0 && command == SET) return EMPTY;
                throw new IllegalStateException("Property 0x%x: Spinel status %d".formatted(property, status));
            }
        }
        throw new IllegalStateException("Property 0x%x: no response (check firmware, UART and flow control)".formatted(property));
    }

    byte[] get(int property) { return request(GET, property, EMPTY); }
    byte[] set(int property, byte[] value) { return request(SET, property, value); }

    @Override public void close() { serial.close(); }
}
