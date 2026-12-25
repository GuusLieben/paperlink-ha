package org.paperlink.rcp.http;

import org.paperlink.rcp.service.Services;
import org.paperlink.rcp.storage.TagSettings;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class TagController {
    private final Services services;

    public TagController(Services services) { this.services = services; }

    @GetMapping("/status")
    public Map<String,Object> status() { return services.status(); }

    @GetMapping("/tags")
    public List<Map<String,Object>> tags() { return services.listTags(); }

    @PostMapping(path = "/tags/{mac}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String,Object> image(@PathVariable("mac") String mac,
                                   @RequestPart("file") MultipartFile upload,
                                   @RequestParam(name = "color", required = false) String color,
                                   @RequestParam(name = "width", required = false) Integer width,
                                   @RequestParam(name = "height", required = false) Integer height,
                                   @RequestParam(name = "rotation", defaultValue = "270") int rotation) throws IOException {
        return services.queueImage(Requests.mac(mac), Requests.read(upload), Requests.bool(color), width, height, rotation);
    }

    @PostMapping("/tags/{mac}/settings")
    public TagSettings settings(@PathVariable("mac") String mac,
                                @RequestParam(name = "alias", defaultValue = "") String alias,
                                @RequestParam(name = "interval", defaultValue = "1") int interval) {
        return services.tags().updateSettings(Requests.mac(mac), alias, interval);
    }

    @GetMapping("/tags/{mac}/preview/{state}")
    public ResponseEntity<byte[]> preview(@PathVariable("mac") String mac, @PathVariable("state") String state) {
        return Requests.blob(services.repository().preview(Requests.mac(mac), state), MediaType.IMAGE_PNG);
    }
}
