package org.paperlink.rcp;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.paperlink.rcp.radio.*;
import org.paperlink.rcp.service.Services;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

class RadioConfigurationTest {
    @TempDir Path temp;

    @Test void applySwitchesRadioWithoutOverlapAndRetainsQueuedJobs() throws Exception {
        var config = ServiceTest.config(temp.resolve("radio.db"));
        var events = new CopyOnWriteArrayList<String>();
        var open = new AtomicInteger(0);

        try (var services = new Services(config, value -> {
            assertEquals(1, open.incrementAndGet(), "Concurrent radio sessions");
            events.add("open:" + value.port());
            return new Radio() {
                @Override public String start(int channel) { return "fake-" + channel; }
                @Override public RadioEvent receive() { LockSupport.parkNanos(2_000_000); return null; }
                @Override public int transmit(byte[] frame, int channel) { return 1; }
                @Override public Map<String,Object> info() { return Map.of("port", value.port()); }
                @Override public void close() {
                    events.add("close:" + value.port());
                    open.decrementAndGet();
                }
            };
        }, () -> List.of(device("/dev/ttyUSB0"), device("/dev/ttyUSB1")))) {
            services.initialize();
            var tag = ServiceTest.checkIn();
            services.repository().recordCheckIn(tag, 1234, org.paperlink.rcp.protocol.Payloads.CheckIn.decode(tag.payload()));
            var job = new org.paperlink.rcp.storage.ImageJob(new byte[]{1,2,3}, 32);
            services.repository().saveImage(tag.mac(), job, new byte[]{4});
            services.startRadio();

            var radio = services.radioConfiguration();
            assertEquals(2, radio.devices().size());
            radio.save(new RadioSettings("conbee-ii", "/dev/ttyUSB0", 25, 115200, false, false, true));
            await(() -> "connected".equals(services.status().get("radio_state")));

            radio.save(new RadioSettings("sonoff-zbdongle-e", "/dev/ttyUSB1", 20, 460800, false, false, true));
            await(() -> events.contains("open:/dev/ttyUSB1") && "connected".equals(services.status().get("radio_state")));
            assertEquals(List.of("open:/dev/ttyUSB0", "close:/dev/ttyUSB0", "open:/dev/ttyUSB1"), events);
            assertEquals("sonoff-zbdongle-e", services.config().profile().name());
            assertEquals(20, services.config().channel());
            assertArrayEquals(job.data(), services.repository().pendingJobs().get(tag.mac()).data());

            assertThrows(IllegalArgumentException.class, () -> radio.save(
                    new RadioSettings("openthread", null, 25, 460800, false, false, true)));
            assertThrows(IllegalArgumentException.class, () -> radio.save(
                    new RadioSettings("openthread", "/dev/unknown", 25, 460800, false, false, true)));
            assertEquals("/dev/ttyUSB1", radio.settings().port());

            radio.reconnect();
            await(() -> events.stream().filter("open:/dev/ttyUSB1"::equals).count() == 2);
            radio.save(new RadioSettings("sonoff-zbdongle-e", "/dev/ttyUSB1", 20, 460800, false, false, false));
            await(() -> open.get() == 0);
            assertEquals("disabled", services.status().get("radio_state"));
        }
        assertEquals(0, open.get());
        try (var restarted = new Services(config, ignored -> { throw new AssertionError("disabled"); }, List::of)) {
            restarted.initialize();
            assertEquals("/dev/ttyUSB1", restarted.radioConfiguration().settings().port());
            assertFalse(restarted.radioConfiguration().settings().enabled());
            // A saved device that has been unplugged remains a valid configuration.
            restarted.radioConfiguration().save(restarted.radioConfiguration().settings());
        }
    }

    @Test void failedConnectionRemainsConfigurable() throws Exception {
        var config = ServiceTest.config(temp.resolve("failed.db"));
        try (var services = new Services(config, ignored -> { throw new IllegalStateException("Disconnected"); },
                () -> List.of(device("/dev/ttyUSB1")))) {
            services.initialize();
            services.startRadio();
            var radio = services.radioConfiguration();
            radio.save(new RadioSettings("sonoff-zbdongle-e", "/dev/ttyUSB1", 25, 460800, false, false, true));
            await(() -> "error".equals(services.status().get("radio_state")));
            assertTrue(String.valueOf(services.status().get("radio")).contains("Disconnected"));
            radio.save(new RadioSettings("sonoff-zbdongle-e", "/dev/ttyUSB1", 25, 460800, false, false, false));
            assertEquals("disabled", services.status().get("radio_state"));
        }
    }

    private static SerialDevices.Device device(String path) {
        return new SerialDevices.Device(path, path, "Fake serial port", 1, 2, "TEST", false);
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) Thread.sleep(10);
        assertTrue(condition.getAsBoolean(), "Timed out waiting for radio state");
    }
}
