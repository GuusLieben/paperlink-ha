package org.paperlink.rcp.http;

import org.paperlink.rcp.radio.RadioProfile;
import org.paperlink.rcp.radio.RadioSettings;
import org.paperlink.rcp.radio.SerialDevices;
import org.paperlink.rcp.service.Services;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/radio")
public class RadioController {
    private final Services services;

    public RadioController(Services services) { this.services = services; }

    @GetMapping("/settings")
    public RadioSettings settings() { return services.radioConfiguration().settings(); }

    @GetMapping("/profiles")
    public List<RadioProfile.Option> profiles() { return RadioProfile.options(); }

    @GetMapping("/devices")
    public List<SerialDevices.Device> devices() { return services.radioConfiguration().devices(); }

    // Boxed fields allow us to reject incomplete updates instead of treating absent booleans as false.
    public record Update(String profile, String port, Integer channel, Integer baudrate,
                         Boolean rtscts, Boolean xonxoff, Boolean enabled) {
        RadioSettings toSettings() {
            if (profile == null || channel == null || baudrate == null || rtscts == null
                    || xonxoff == null || enabled == null)
                throw new IllegalArgumentException("Complete radio configuration is required");
            return new RadioSettings(profile, port, channel, baudrate, rtscts, xonxoff, enabled);
        }
    }

    @PutMapping(path = "/settings", consumes = MediaType.APPLICATION_JSON_VALUE)
    public RadioSettings save(@RequestBody Update update) {
        if (services.radioConfiguration().managed())
            throw new ApiException(409, "Radio settings are managed externally. Change them in the app configuration.");
        return services.radioConfiguration().save(update.toSettings());
    }

    @PostMapping("/reconnect")
    public Map<String,Object> reconnect() {
        services.radioConfiguration().reconnect();
        return services.status();
    }
}
