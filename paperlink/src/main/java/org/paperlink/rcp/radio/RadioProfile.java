package org.paperlink.rcp.radio;

import org.paperlink.rcp.Config;
import java.util.List;
import java.util.Map;

public record RadioProfile(String name, Dialect dialect, int baudrate, boolean rtscts, boolean xonxoff) {
    public enum Dialect { PHOSCON, OPENTHREAD }

    public record Option(String name, String label, int baudrate, boolean autoDetect, boolean experimental) {}

    private static final List<Option> OPTIONS = List.of(
            new Option("conbee-ii", "ConBee II (Phoscon RCP)", 115200, true, false),
            new Option("sonoff-zbdongle-e", "SONOFF ZBDongle-E (OpenThread RCP)", 460800, false, true),
            new Option("openthread", "Generic OpenThread RCP", 460800, false, true));

    public RadioProfile {
        if (baudrate <= 0 || baudrate > 4000000) throw new IllegalArgumentException("Invalid baud rate");
    }

    public static List<Option> options() { return OPTIONS; }

    public static Option option(String name) {
        return OPTIONS.stream().filter(p -> p.name().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown radio profile: " + name));
    }

    public static RadioProfile named(String name, int baudrate, boolean rtscts, boolean xonxoff) {
        Option option = option(name);
        return new RadioProfile(name, option.autoDetect() ? Dialect.PHOSCON : Dialect.OPENTHREAD,
                baudrate, rtscts, xonxoff);
    }

    public static RadioProfile fromEnvironment(Map<String, String> env) {
        String name = env.getOrDefault("OEPL_RADIO_PROFILE", "conbee-ii");
        String baud = env.get("OEPL_BAUDRATE");
        int baudrate = baud == null || baud.isBlank() ? option(name).baudrate() : Integer.parseInt(baud);
        return named(name, baudrate, Config.flag(env, "OEPL_RTSCTS", false), Config.flag(env, "OEPL_XONXOFF", false));
    }
}
