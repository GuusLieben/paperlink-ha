package org.paperlink.rcp.service;

import org.paperlink.rcp.Config;
import org.paperlink.rcp.radio.*;
import org.paperlink.rcp.radio.spinel.SpinelRadio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.function.Function;

/**
 * One long-lived worker owns the radio, including all reconnects. Changing settings
 * interrupts the current attempt; the old transport is closed before another opens.
 */
public final class RadioWorker implements AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger(RadioWorker.class);

    public record State(String phase, String message, Map<String,Object> info) {}
    private record Request(Config config) {}

    private final TagRegistry tags;
    private final ImageQueue jobs;
    private final TransferManager transfers;
    private final Function<Config, Radio> factory;
    private volatile Request requested;
    private volatile State state;
    private volatile boolean running;
    private Thread thread;
    private int sequence;

    public RadioWorker(Config config, TagRegistry tags, ImageQueue jobs, TransferManager transfers,
                       Function<Config, Radio> factory) {
        this.requested = new Request(config);
        this.tags = tags;
        this.jobs = jobs;
        this.transfers = transfers;
        this.factory = factory;
        this.state = connecting(config);
    }

    public RadioWorker(Config config, TagRegistry tags, ImageQueue jobs, TransferManager transfers) {
        this(config, tags, jobs, transfers, value -> SpinelRadio.open(value.port(), value.profile(), false));
    }

    private static State connecting(Config config) {
        return new State(config.radioEnabled() ? "connecting" : "disabled",
                config.radioEnabled() ? "Connecting to radio" : "disabled", Map.of());
    }

    public Config config() { return requested.config(); }
    public State state() { return state; }

    public synchronized void reconfigure(Config config) {
        requested = new Request(config);
        state = connecting(config);
        if (thread != null) thread.interrupt();
        notifyAll();
    }

    public synchronized void start() {
        if (thread != null && thread.isAlive()) throw new IllegalStateException("Radio already running");
        running = true;
        thread = Thread.ofPlatform().daemon().name("paperlink-radio").start(this::run);
    }

    private synchronized void report(Request request, State value) {
        if (requested == request && running) state = value;
    }

    private boolean current(Request request) {
        return running && requested == request && !Thread.currentThread().isInterrupted();
    }

    private void run() {
        while (running) {
            // Interrupt only cancels the previous attempt. New requests are read after clearing it.
            Thread.interrupted();
            Request attempt = requested;
            Config config = attempt.config();
            if (!config.radioEnabled()) {
                awaitChange(attempt, 0);
                continue;
            }
            report(attempt, connecting(config));
            RadioSession session = null;
            try {
                if (!current(attempt)) continue;
                try (Radio opened = factory.apply(config)) {
                    if (!current(attempt)) continue;
                    String firmware = opened.start(config.channel());
                    if (!current(attempt)) continue;
                    report(attempt, new State("connected", firmware, opened.info()));
                    LOG.info("Radio ready: {}", firmware);
                    session = new RadioSession(opened, config, sequence);
                    var accessPoint = new AccessPoint(config, tags, jobs, transfers);
                    while (current(attempt)) {
                        RadioEvent event = opened.receive();
                        if (!current(attempt)) break;
                        switch (event) {
                            case RadioEvent.Frame frame -> accessPoint.receive(frame, session);
                            case RadioEvent.TxResult result -> session.confirm(result);
                            case null -> { }
                        }
                        session.expire();
                        transfers.tick(session);
                    }
                }
            } catch (RuntimeException e) {
                if (current(attempt)) {
                    report(attempt, new State("error", e.toString(), Map.of()));
                    LOG.warn("Radio failure; reconnecting: {}", e.toString());
                }
            } finally {
                if (session != null) sequence = session.sequence();
                transfers.reset();
            }
            awaitChange(attempt, 2000);
        }
    }

    private synchronized void awaitChange(Request attempt, long millis) {
        if (!running || requested != attempt || Thread.currentThread().isInterrupted()) return;
        try { wait(millis); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    @Override public void close() {
        Thread current;
        synchronized (this) {
            running = false;
            current = thread;
            if (current == null) return;
            current.interrupt();
            notifyAll();
        }
        try { current.join(5000); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        if (current.isAlive()) LOG.warn("Radio worker did not stop in time");
    }
}
