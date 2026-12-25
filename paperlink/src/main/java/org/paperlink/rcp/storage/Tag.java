package org.paperlink.rcp.storage;

import java.util.LinkedHashMap;
import java.util.Map;

public record Tag(String mac, Integer hw, Integer battery, Integer temperature, Integer firmware,
                  Integer rssi, Integer lqi, double lastSeen, String imageState, String alias, int interval) {
    public Map<String,Object> nativeView(Object progress) {
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("mac", mac);
        result.put("hw", hw);
        result.put("battery", battery);
        result.put("temperature", temperature);
        result.put("firmware", firmware);
        result.put("rssi", rssi);
        result.put("lqi", lqi);
        result.put("last_seen", lastSeen);
        result.put("image_state", imageState);
        result.put("alias", alias);
        result.put("interval", interval);
        result.put("progress", progress);
        return result;
    }
}
