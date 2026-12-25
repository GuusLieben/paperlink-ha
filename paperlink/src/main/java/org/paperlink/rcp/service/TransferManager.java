package org.paperlink.rcp.service;

import org.paperlink.rcp.protocol.*;
import org.paperlink.rcp.protocol.MacFrames.Packet;
import org.paperlink.rcp.radio.RadioSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

public final class TransferManager {
    public record Progress(int block, int total) {}
    private record Active(String mac, byte[] version) {}

    private static final Logger LOG = LoggerFactory.getLogger(TransferManager.class);
    private final ImageQueue jobs;
    private final Deque<byte[]> parts = new ArrayDeque<>();
    private final ConcurrentHashMap<String, Progress> progress = new ConcurrentHashMap<>();
    private Active active;
    private long readyAt;

    public TransferManager(ImageQueue jobs) { this.jobs = jobs; }
    public Progress progress(String mac) { return progress.get(mac); }

    // Only the radio worker mutates active transfers or the part queue.
    public void requestBlock(Packet packet, RadioSession session) {
        var request = Payloads.BlockRequest.decode(packet.payload());
        if (request == null) return;
        var job = jobs.get(packet.mac());
        if (job == null || !Arrays.equals(job.version(), request.version())
                || job.kind() != request.dataType() || session.busy()) return;
        if (!parts.isEmpty() && active != null && !active.mac().equals(packet.mac())) return;
        var requested = Blocks.parts(job.data(), request.blockId(), request.mask());
        if (requested.isEmpty() || !session.send(packet.mac(), PacketType.BLOCK_REQUEST_ACK, Payloads.blockAck())) return;
        if (active != null && !active.mac().equals(packet.mac())) progress.remove(active.mac());
        progress.put(packet.mac(), new Progress(request.blockId() + 1, (job.data().length + Blocks.BLOCK_SIZE - 1) / Blocks.BLOCK_SIZE));
        parts.clear();
        parts.addAll(requested);
        active = new Active(packet.mac(), request.version());
        readyAt = System.nanoTime() + Payloads.BLOCK_WAIT_MS * 1_000_000L;
        LOG.info("Block {} {}: {} parts", packet.mac(), request.blockId(), parts.size());
    }

    public void complete(String mac, RadioSession session) {
        if (!session.send(mac, PacketType.XFER_COMPLETE_ACK)) return;
        if (active == null || !active.mac().equals(mac)) return;
        parts.clear();
        if (jobs.complete(mac, active.version())) LOG.info("Transfer complete: {}", mac);
        progress.remove(mac);
        active = null;
    }

    public void tick(RadioSession session) {
        if (session.busy() || parts.isEmpty() || active == null || System.nanoTime() < readyAt) return;
        if (session.send(active.mac(), PacketType.BLOCK_PART, parts.peekFirst())) parts.removeFirst();
    }

    public void reset() {
        parts.clear();
        active = null;
        readyAt = 0;
        progress.clear();
    }
}
