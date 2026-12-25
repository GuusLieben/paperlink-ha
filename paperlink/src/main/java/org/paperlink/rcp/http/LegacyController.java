package org.paperlink.rcp.http;

import org.paperlink.rcp.Config;
import org.paperlink.rcp.image.TagProfile;
import org.paperlink.rcp.service.Services;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartHttpServletRequest;

import java.io.IOException;
import java.util.*;

@RestController
public class LegacyController {
    private final Services services;

    public LegacyController(Services services) { this.services = services; }

    @GetMapping("/get_db")
    public Map<String,Object> database(@RequestParam(name = "mac", required = false) String mac) {
        return Map.of("tags", services.repository().listTags().stream()
                .filter(tag -> mac == null || mac.isEmpty() || tag.mac().equalsIgnoreCase(mac))
                .map(LegacyTag::serialize).toList());
    }

    @GetMapping("/sysinfo")
    public Map<String,Object> systemInfo() {
        var config = services.config();
        return Map.of("env", config.profile().name(), "buildversion", "0.6.0",
                "mac", config.mac().substring(4), "channel", config.channel());
    }

    @GetMapping("/get_ap_config")
    public Map<String,Object> apConfig() {
        var config = services.config();
        return Map.of("alias", "PaperLink RCP", "channel", config.channel(),
                "shorten", 0, "env", config.profile().name());
    }

    @GetMapping("/get_wifi_config")
    public Map<String,Object> wifiConfig() {
        String ap = services.config().mac();
        String mac = ap.equals("0200000000000001") ? "02:00:00:00:00:01"
                : ap.substring(4).replaceAll("(..)(?!$)", "$1:");
        Map<String,Object> wifi = new LinkedHashMap<>();
        for (String key : List.of("ssid", "pw", "ip", "mask", "gw", "dns", "appw", "eip", "emask", "egw", "edns"))
            wifi.put(key, "");
        wifi.put("apfallback", 0);
        wifi.put("mac", mac);
        wifi.put("ethernet", true);
        return wifi;
    }

    @GetMapping("/tagtypes/{filename}")
    public Map<String,Object> tagType(@PathVariable("filename") String name) {
        if (name.endsWith(".json")) name = name.substring(0, name.length() - 5);
        TagProfile profile;
        try { profile = TagProfile.PROFILES.get(Integer.parseInt(name, 16)); }
        catch (NumberFormatException e) { profile = null; }
        if (profile == null) throw new ApiException(404, "Unknown tag type");
        return Map.of("name", profile.name(), "width", profile.width(), "height", profile.height(),
                "rotatebuffer", 1, "bpp", 2, "colortable", List.of(List.of(255,255,255), List.of(0,0,0), List.of(255,0,0)));
    }

    @PostMapping(path = "/imgupload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.TEXT_PLAIN_VALUE)
    public String upload(MultipartHttpServletRequest request,
                         @RequestParam("mac") String mac) throws IOException {
        if (mac.isBlank()) throw new ApiException(400, "Missing MAC address");
        var upload = request.getMultiFileMap().values().stream().flatMap(List::stream).findFirst()
                .orElseThrow(() -> new ApiException(400, "No image provided"));
        services.queueImage(mac, Requests.read(upload), true, null, null, 270);
        return "OK";
    }

    @GetMapping("/current/{filename}")
    public ResponseEntity<byte[]> current(@PathVariable("filename") String filename) {
        if (!filename.endsWith(".raw")) throw new ApiException(404, "Not found");
        String mac = Requests.mac(filename.substring(0, filename.length() - 4));
        return Requests.blob(services.repository().completedImage(mac), MediaType.APPLICATION_OCTET_STREAM);
    }
}
