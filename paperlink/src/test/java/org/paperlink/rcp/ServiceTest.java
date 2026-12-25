package org.paperlink.rcp;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.paperlink.rcp.image.ImageEncoder;
import org.paperlink.rcp.protocol.*;
import org.paperlink.rcp.radio.*;
import org.paperlink.rcp.service.*;
import org.paperlink.rcp.storage.Repository;
import java.nio.file.Path;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.paperlink.rcp.protocol.Bytes.*;

class ServiceTest {
    static final String MAC = "0000033506733E1B";
    @TempDir Path temp;

    static Config config(Path database) {
        return Config.fromEnvironment(Map.of("OEPL_DB", database.toString(), "OEPL_RADIO_ENABLED","false","OEPL_HTTP_PORT","0"));
    }

    static MacFrames.Packet checkIn() {
        return new MacFrames.Packet(MAC, PacketType.AVAIL_DATA_REQ, unhex("00000017280a0400002800"), -38, 255);
    }

    @Test void queuePersistsAndOldCompletionCannotReplaceNewImage() {
        var repo = new Repository(temp.resolve("test.db"));
        repo.initialize();
        repo.recordCheckIn(checkIn(), 1234, Payloads.CheckIn.decode(checkIn().payload()));
        var tags = new TagRegistry(repo);
        tags.updateSettings(MAC, "Hall", 5);
        var queue = new ImageQueue(repo);
        var old = queue.enqueue(MAC, new ImageEncoder.EncodedImage(new byte[]{1,2}, 32, new byte[]{3}));
        var current = queue.enqueue(MAC, new ImageEncoder.EncodedImage(new byte[]{2,3}, 32, new byte[]{4}));
        assertFalse(queue.complete(MAC, old.version()));
        var reopened = new ImageQueue(new Repository(temp.resolve("test.db")));
        reopened.load();
        assertArrayEquals(current.data(), reopened.get(MAC).data());
        assertTrue(reopened.complete(MAC, current.version()));
        assertEquals("complete", repo.getTag(MAC).orElseThrow().imageState());
        assertEquals("Hall", repo.getTag(MAC).orElseThrow().alias());
        assertArrayEquals(new byte[]{4}, repo.preview(MAC, "current"));
        assertNull(repo.preview(MAC, "pending"));
    }

    @Test void apOffersImageAndCompletesTransfer() throws Exception {
        var config = config(temp.resolve("radio.db"));
        var repo = new Repository(config.database());
        repo.initialize();
        var tags = new TagRegistry(repo);
        var jobs = new ImageQueue(repo);
        var transfers = new TransferManager(jobs);
        var ap = new AccessPoint(config,tags,jobs,transfers);
        var radio = new FakeRadio();
        var session = new RadioSession(radio, config,0);
        ap.receive(incoming(config,PacketType.PING, EMPTY), session);
        assertEquals(PacketType.PONG, radio.last().type());
        session.confirm(new RadioEvent.TxResult(1,0));
        ap.receive(incoming(config,PacketType.AVAIL_DATA_REQ,checkIn().payload()),session);
        assertEquals(PacketType.AVAIL_DATA_INFO, radio.last().type());
        assertEquals(4, repo.getTag(MAC).orElseThrow().hw());
        session.confirm(new RadioEvent.TxResult(1,0));
        var job = jobs.enqueue(MAC, new ImageEncoder.EncodedImage(new byte[]{1,2,3},32,new byte[]{4}));
        ap.receive(incoming(config,PacketType.AVAIL_DATA_REQ,checkIn().payload()),session);
        assertEquals(32, u8(radio.last().payload(),13));
        session.confirm(new RadioEvent.TxResult(1,0));
        byte[] req = Payloads.checksum(concat(job.version(),new byte[]{0,32},unhex("010000000000")));
        ap.receive(incoming(config,PacketType.BLOCK_REQUEST,req),session);
        assertEquals(PacketType.BLOCK_REQUEST_ACK,radio.last().type());
        session.confirm(new RadioEvent.TxResult(1,0));
        Thread.sleep(110);
        transfers.tick(session);
        assertEquals(PacketType.BLOCK_PART,radio.last().type());
        session.confirm(new RadioEvent.TxResult(1,0));
        ap.receive(incoming(config,PacketType.XFER_COMPLETE, EMPTY),session);
        assertEquals(PacketType.XFER_COMPLETE_ACK,radio.last().type());
        assertNull(jobs.get(MAC));
        assertEquals("complete",repo.getTag(MAC).orElseThrow().imageState());
    }

    private static RadioEvent.Frame incoming(Config config, PacketType type, byte[] payload) {
        return new RadioEvent.Frame(MacFrames.encode(config.mac(), MAC, 1, type, payload),25,-38,255);
    }

    private static final class FakeRadio implements Radio {
        private MacFrames.Packet last;
        MacFrames.Packet last() { return last; }
        public String start(int channel) { return "fake"; }
        public int transmit(byte[] frame, int channel) {
            last = MacFrames.parse(new RadioEvent.Frame(frame,channel,0,0));
            return 1;
        }
        public RadioEvent receive() { return null; }
        public Map<String,Object> info() { return Map.of(); }
        public void close() {}
    }
}
