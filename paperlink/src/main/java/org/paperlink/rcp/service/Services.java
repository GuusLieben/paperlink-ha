package org.paperlink.rcp.service;

import org.paperlink.rcp.Config;
import org.paperlink.rcp.image.*;
import org.paperlink.rcp.storage.*;
import org.paperlink.rcp.protocol.Bytes;
import org.paperlink.rcp.radio.*;
import org.paperlink.rcp.radio.spinel.SpinelRadio;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.*;

public final class Services implements AutoCloseable {
    private final Repository repository;
    private final TagRegistry tags;
    private final ImageQueue jobs;
    private final TransferManager transfers;
    private final RadioWorker worker;
    private final RadioConfiguration radioConfiguration;

    public Services(Config config) {
        this(config, value -> SpinelRadio.open(value.port(), value.profile(), false), new SerialDevices()::list);
    }

    public Services(Config config, Function<Config, Radio> radioFactory, Supplier<List<SerialDevices.Device>> devices) {
        repository = new Repository(config.database());
        tags = new TagRegistry(repository);
        jobs = new ImageQueue(repository);
        transfers = new TransferManager(jobs);
        worker = new RadioWorker(config, tags, jobs, transfers, radioFactory);
        radioConfiguration = new RadioConfiguration(config, repository, worker, devices);
    }

    public void initialize() {
        repository.initialize();
        tags.load();
        jobs.load();
        radioConfiguration.load();
    }

    public void startRadio() { worker.start(); }
    public Config config() { return worker.config(); }
    public RadioConfiguration radioConfiguration() { return radioConfiguration; }
    public Repository repository() { return repository; }
    public TagRegistry tags() { return tags; }

    public Map<String,Object> status() {
        Config config = config();
        RadioWorker.State state = worker.state();
        return Map.of("radio", state.message(), "radio_state", state.phase(),
                "channel", config.channel(), "mac", config.mac(),
                "profile", config.profile().name(), "radio_info", state.info(),
                "radio_settings_managed", radioConfiguration.managed());
    }

    public List<Map<String,Object>> listTags() {
        return repository.listTags().stream().map(tag -> tag.nativeView(transfers.progress(tag.mac()))).toList();
    }

    public Map<String,Object> queueImage(String mac, byte[] raw, boolean color, Integer width, Integer height, int rotation) {
        mac = mac.toUpperCase(Locale.ROOT);
        Tag tag = tags.require(mac);
        TagProfile profile = tag.hw() == null ? null : TagProfile.PROFILES.get(tag.hw());
        if (width != null && height != null) profile = new TagProfile("Custom", width, height, rotation);
        if (profile == null) throw new IllegalArgumentException("Unknown hardware: supply width, height and rotation");
        var job = jobs.enqueue(mac, ImageEncoder.prepare(raw, profile, color));
        return Map.of("state", "pending", "bytes", job.data().length, "version", Bytes.hex(job.version()));
    }

    @Override public void close() { worker.close(); }
}
