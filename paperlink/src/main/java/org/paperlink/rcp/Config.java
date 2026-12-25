package org.paperlink.rcp;

import org.paperlink.rcp.radio.RadioProfile;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

public record Config(Path database, int channel, String mac, String port,
                     RadioProfile profile, String host, int httpPort, boolean radioEnabled, boolean radioSettingsManaged) {
    public Config {
        mac = mac.toUpperCase(Locale.ROOT);
        if (!mac.matches("[0-9A-F]{16}")) throw new IllegalArgumentException("Invalid OEPL_MAC");
        if (channel < 11 || channel > 26) throw new IllegalArgumentException("Invalid OEPL_CHANNEL");
        if (httpPort < 0 || httpPort > 65535) throw new IllegalArgumentException("Invalid HTTP port");
    }

    public static Config fromEnvironment(Map<String, String> env) {
        return new Config(Path.of(env.getOrDefault("OEPL_DB", "oepl.db")),
                Integer.parseInt(env.getOrDefault("OEPL_CHANNEL", "25")),
                env.getOrDefault("OEPL_MAC", "0200000000000001"),
                env.get("OEPL_PORT"), RadioProfile.fromEnvironment(env),
                env.getOrDefault("OEPL_HTTP_HOST", "127.0.0.1"),
                Integer.parseInt(env.getOrDefault("OEPL_HTTP_PORT", "8000")),
                flag(env, "OEPL_RADIO_ENABLED", true),
                flag(env, "OEPL_RADIO_SETTINGS_MANAGED", false));
    }

    public static boolean flag(Map<String, String> env, String name, boolean fallback) {
        return switch (env.getOrDefault(name, Boolean.toString(fallback)).toLowerCase(Locale.ROOT)) {
            case "true", "1", "yes", "on" -> true;
            case "false", "0", "no", "off" -> false;
            default -> throw new IllegalArgumentException("Invalid boolean: " + name);
        };
    }
}
