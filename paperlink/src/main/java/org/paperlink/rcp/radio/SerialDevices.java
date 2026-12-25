package org.paperlink.rcp.radio;

import com.fazecast.jSerialComm.SerialPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Enumerates ports without opening them. Device enumeration is independent of the radio session. */
public final class SerialDevices {
    private static final Logger LOG = LoggerFactory.getLogger(SerialDevices.class);

    public record Device(String path, String name, String description, int vendorId, int productId,
                         String serialNumber, boolean stableAlias) {}

    public List<Device> list() {
        Map<String, Device> result = new LinkedHashMap<>();
        for (SerialPort p : SerialPort.getCommPorts()) {
            String path = p.getSystemPortPath();
            if (path.startsWith("/dev/") && !Files.exists(Path.of(path))) continue;
            result.put(path, new Device(path, p.getSystemPortName(), p.getDescriptivePortName(),
                    p.getVendorID(), p.getProductID(), p.getSerialNumber(), false));
        }
        // Stable USB identifiers prevent a dongle changing identity when Linux renumbers ttyUSB/ttyACM.
        Path aliases = Path.of("/dev/serial/by-id");
        if (Files.isDirectory(aliases)) {
            try (var paths = Files.list(aliases)) {
                for (Path alias : paths.sorted().toList()) {
                    try {
                        Device target = result.get(alias.toRealPath().toString());
                        if (target != null) result.put(alias.toString(), new Device(alias.toString(),
                                target.name(), target.description(), target.vendorId(), target.productId(),
                                target.serialNumber(), true));
                    } catch (IOException ignored) { /* Detached during enumeration. */ }
                }
            } catch (IOException e) { LOG.debug("Cannot enumerate stable serial aliases", e); }
        }
        return result.values().stream().sorted(Comparator.comparing(Device::stableAlias).reversed()
                .thenComparing(Device::path)).toList();
    }
}
