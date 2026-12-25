package org.paperlink.rcp.radio;

import org.paperlink.rcp.Config;
import org.paperlink.rcp.protocol.MacFrames;
import org.paperlink.rcp.protocol.PacketType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static org.paperlink.rcp.protocol.Bytes.EMPTY;

public final class RadioSession {
    private static final Logger LOG = LoggerFactory.getLogger(RadioSession.class);
    private final Radio radio;
    private final Config config;
    private int sequence;
    private Pending pending;

    private record Pending(int token, long startedAt, PacketType type, String mac) {}

    public RadioSession(Radio radio, Config config, int sequence) {
        this.radio = radio;
        this.config = config;
        this.sequence = sequence;
    }

    public boolean busy() { return pending != null; }
    public int sequence() { return sequence; }

    public boolean send(String mac, PacketType type) { return send(mac, type, EMPTY); }

    public boolean send(String mac, PacketType type, byte[] payload) {
        if (busy()) return false;
        sequence = (sequence + 1) & 255;
        byte[] frame = MacFrames.encode(mac, config.mac(), sequence, type, payload);
        int token = radio.transmit(frame, config.channel());
        pending = new Pending(token, System.nanoTime(), type, mac);
        return true;
    }

    public void confirm(RadioEvent.TxResult result) {
        if (pending == null || result.token() != pending.token()) return;
        if (result.status() != 0) LOG.warn("TX {} to {} failed: {}", pending.type(), pending.mac(), result.status());
        else if (pending.type() != PacketType.BLOCK_PART)
            LOG.info("TX {} to {} OK ({} ms)", pending.type(), pending.mac(), (System.nanoTime() - pending.startedAt()) / 1_000_000.0);
        pending = null;
    }

    public void expire() {
        if (pending != null && System.nanoTime() - pending.startedAt() > 1_000_000_000L) {
            LOG.warn("TX timed out: {}", pending);
            pending = null;
        }
    }
}
