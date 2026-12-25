package org.paperlink.rcp.service;

import org.paperlink.rcp.Config;
import org.paperlink.rcp.protocol.*;
import org.paperlink.rcp.radio.*;
import static org.paperlink.rcp.protocol.Bytes.EMPTY;

public final class AccessPoint {
    private final Config config;
    private final TagRegistry tags;
    private final ImageQueue jobs;
    private final TransferManager transfers;

    public AccessPoint(Config config, TagRegistry tags, ImageQueue jobs, TransferManager transfers) {
        this.config = config;
        this.tags = tags;
        this.jobs = jobs;
        this.transfers = transfers;
    }

    public void receive(RadioEvent.Frame frame, RadioSession session) {
        var packet = MacFrames.parse(frame);
        if (packet == null || packet.mac().equals(config.mac())) return;
        switch (packet.type()) {
            case PING -> session.send(packet.mac(), PacketType.PONG, new byte[]{(byte) config.channel()});
            case AVAIL_DATA_REQ, AVAIL_DATA_SHORTREQ -> {
                var job = jobs.get(packet.mac());
                byte[] payload = Payloads.availability(job == null ? EMPTY : job.data(),
                        job == null ? 0 : job.kind(), tags.interval(packet.mac()));
                session.send(packet.mac(), PacketType.AVAIL_DATA_INFO, payload);
                // The tag listens briefly after check-in: respond before database I/O.
                tags.recordCheckIn(packet);
            }
            case BLOCK_REQUEST, BLOCK_PARTIAL_REQUEST -> transfers.requestBlock(packet, session);
            case XFER_COMPLETE -> transfers.complete(packet.mac(), session);
            default -> { }
        }
    }
}
