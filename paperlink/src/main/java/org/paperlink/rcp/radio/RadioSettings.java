package org.paperlink.rcp.radio;

import org.paperlink.rcp.Config;

/** User-selectable radio configuration, independent of server and database settings. */
public record RadioSettings(String profile, String port, int channel, int baudrate,
                            boolean rtscts, boolean xonxoff, boolean enabled) {
    public RadioSettings {
        RadioProfile.named(profile, baudrate, rtscts, xonxoff);
        if (channel < 11 || channel > 26) throw new IllegalArgumentException("Channel must be between 11 and 26");
        if (port != null) {
            port = port.strip();
            if (port.length() > 1024 || port.chars().anyMatch(Character::isISOControl))
                throw new IllegalArgumentException("Invalid serial device path");
            if (port.isEmpty()) port = null;
        }
    }

    public static RadioSettings from(Config config) {
        RadioProfile p = config.profile();
        return new RadioSettings(p.name(), config.port(), config.channel(), p.baudrate(),
                p.rtscts(), p.xonxoff(), config.radioEnabled());
    }

    public RadioProfile radioProfile() {
        return RadioProfile.named(profile, baudrate, rtscts, xonxoff);
    }

    public Config applyTo(Config defaults) {
        return new Config(defaults.database(), channel, defaults.mac(), port, radioProfile(),
                defaults.host(), defaults.httpPort(), enabled, defaults.radioSettingsManaged());
    }
}
