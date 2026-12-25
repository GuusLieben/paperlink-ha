package org.paperlink.rcp.service;

import org.paperlink.rcp.Config;
import org.paperlink.rcp.radio.RadioProfile;
import org.paperlink.rcp.radio.RadioSettings;
import org.paperlink.rcp.radio.SerialDevices;
import org.paperlink.rcp.storage.Repository;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/** Persistence, validation and application of user-selectable radio settings. */
public final class RadioConfiguration {
    private final Config defaults;
    private final Repository repository;
    private final RadioWorker worker;
    private final Supplier<List<SerialDevices.Device>> devices;

    public RadioConfiguration(Config defaults, Repository repository, RadioWorker worker,
                              Supplier<List<SerialDevices.Device>> devices) {
        this.defaults = defaults;
        this.repository = repository;
        this.worker = worker;
        this.devices = devices;
    }

    public synchronized void load() {
        if (!managed()) {
            repository.loadRadioSettings().ifPresent(settings -> worker.reconfigure(settings.applyTo(defaults)));
        }
    }

    public boolean managed() { return defaults.radioSettingsManaged(); }

    public RadioSettings settings() { return RadioSettings.from(worker.config()); }

    public List<SerialDevices.Device> devices() { return devices.get(); }

    public synchronized RadioSettings save(RadioSettings settings) {
        if (managed()) throw new IllegalArgumentException("Radio settings are managed externally");
        RadioProfile.Option profile = RadioProfile.option(settings.profile());
        if (settings.enabled() && settings.port() == null && !profile.autoDetect())
            throw new IllegalArgumentException("Select a serial device for this profile");

        // A saved path may be temporarily disconnected. New paths must come from enumeration.
        if (settings.port() != null && !Objects.equals(settings.port(), settings().port())
                && devices().stream().noneMatch(d -> settings.port().equals(d.path())))
            throw new IllegalArgumentException("Serial device is not available; refresh the device list");

        repository.saveRadioSettings(settings);
        worker.reconfigure(settings.applyTo(defaults));
        return settings;
    }

    public synchronized void reconnect() { worker.reconfigure(worker.config()); }
}
