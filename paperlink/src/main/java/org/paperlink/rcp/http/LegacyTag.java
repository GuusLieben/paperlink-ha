package org.paperlink.rcp.http;

import org.paperlink.rcp.storage.Tag;
import java.util.LinkedHashMap;
import java.util.Map;

final class LegacyTag {
    private LegacyTag() {}

    static Map<String,Object> serialize(Tag tag) {
        Map<String,Object> result = new LinkedHashMap<>();
        long seen = (long) tag.lastSeen();
        result.put("mac", tag.mac());
        result.put("alias", tag.alias());
        result.put("hwType", tag.hw() == null ? 0 : tag.hw());
        result.put("temperature", tag.temperature());
        result.put("batteryMv", tag.battery());
        result.put("RSSI", tag.rssi());
        result.put("LQI", tag.lqi());
        result.put("lastseen", seen);
        result.put("nextupdate", seen + 60L * tag.interval());
        result.put("pending", "pending".equals(tag.imageState()) ? 1 : 0);
        result.put("version", tag.firmware() == null ? 0 : tag.firmware());
        result.put("contentMode", 0);
        result.put("isexternal", false);
        return result;
    }
}
