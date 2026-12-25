package org.paperlink.rcp.http;

import org.paperlink.rcp.image.ImageEncoder;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Locale;

final class Requests {
    private Requests() {}

    static String mac(String value) { return value.toUpperCase(Locale.ROOT); }

    static boolean bool(String value) {
        if (value == null) return false;
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "true", "1", "yes", "on" -> true;
            case "false", "0", "no", "off" -> false;
            default -> throw new IllegalArgumentException("Invalid boolean");
        };
    }

    static byte[] read(MultipartFile upload) throws IOException {
        if (upload.getSize() > ImageEncoder.MAX_UPLOAD_SIZE) throw new ApiException(413, "File too large");
        try (var stream = upload.getInputStream()) {
            byte[] data = stream.readNBytes(ImageEncoder.MAX_UPLOAD_SIZE + 1);
            if (data.length > ImageEncoder.MAX_UPLOAD_SIZE) throw new ApiException(413, "File too large");
            return data;
        }
    }

    static ResponseEntity<byte[]> blob(byte[] bytes, MediaType type) {
        if (bytes == null || bytes.length == 0) throw new ApiException(404, "Not found");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(type).body(bytes);
    }
}
