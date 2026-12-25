package org.paperlink.rcp.image;

import java.util.Map;

public record TagProfile(String name, int width, int height, int rotation) {
    public static final Map<Integer, TagProfile> PROFILES = Map.of(
            0x03, new TagProfile("ST-GR22080", 212, 104, 270),
            0x04, new TagProfile("ST-GR26080", 296, 152, 270));

    public TagProfile {
        if (width <= 0 || width > 1024 || height <= 0 || height > 1024
                || (rotation != 0 && rotation != 90 && rotation != 180 && rotation != 270)
                || (rotation % 180 == 0 ? width : height) % 8 != 0)
            throw new IllegalArgumentException("Invalid dimensions or rotation");
    }

    public int framebufferWidth() { return rotation % 180 == 0 ? width : height; }
    public int framebufferHeight() { return rotation % 180 == 0 ? height : width; }
}
