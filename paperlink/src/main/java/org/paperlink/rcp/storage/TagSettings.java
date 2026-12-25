package org.paperlink.rcp.storage;

public record TagSettings(String alias, int interval) {
    public static final TagSettings DEFAULT = new TagSettings("", 1);
    public TagSettings {
        if (alias == null || alias.length() > 80 || interval < 1 || interval > 1440)
            throw new IllegalArgumentException("Invalid settings");
    }
}
