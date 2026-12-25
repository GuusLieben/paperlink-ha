package org.paperlink.rcp.service;

import org.paperlink.rcp.protocol.MacFrames.Packet;
import org.paperlink.rcp.protocol.PacketType;
import org.paperlink.rcp.protocol.Payloads.CheckIn;
import org.paperlink.rcp.storage.*;
import java.util.NoSuchElementException;
import java.util.concurrent.ConcurrentHashMap;

public final class TagRegistry {
    private final Repository repository;
    private final ConcurrentHashMap<String, TagSettings> settings = new ConcurrentHashMap<>();

    public TagRegistry(Repository repository) { this.repository = repository; }

    public synchronized void load() {
        settings.clear();
        settings.putAll(repository.loadSettings());
    }

    public int interval(String mac) { return settings.getOrDefault(mac, TagSettings.DEFAULT).interval(); }

    public Tag require(String mac) {
        return repository.getTag(mac).orElseThrow(() -> new NoSuchElementException("Unknown tag"));
    }

    public void recordCheckIn(Packet packet) {
        CheckIn telemetry = packet.type() == PacketType.AVAIL_DATA_REQ ? CheckIn.decode(packet.payload()) : null;
        repository.recordCheckIn(packet, System.currentTimeMillis() / 1000.0, telemetry);
    }

    public synchronized TagSettings updateSettings(String mac, String alias, int interval) {
        require(mac);
        var value = new TagSettings(alias, interval);
        repository.saveSettings(mac, value);
        settings.put(mac, value);
        return value;
    }
}
