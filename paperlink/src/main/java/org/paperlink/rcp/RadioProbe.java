package org.paperlink.rcp;

import tools.jackson.databind.ObjectMapper;
import org.paperlink.rcp.protocol.MacFrames;
import org.paperlink.rcp.radio.RadioEvent;
import org.paperlink.rcp.radio.spinel.SpinelRadio;
import java.util.HashMap;
import java.util.Map;

final class RadioProbe {
    private RadioProbe() {}

    static void run(String[] args) throws Exception {
        Map<String,String> env = new HashMap<>(System.getenv());
        int listen = 0;
        boolean trace = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--profile" -> env.put("OEPL_RADIO_PROFILE", args[++i]);
                case "--port" -> env.put("OEPL_PORT", args[++i]);
                case "--channel" -> env.put("OEPL_CHANNEL", args[++i]);
                case "--listen" -> listen = Integer.parseInt(args[++i]);
                case "--verbose" -> trace = true;
                default -> throw new IllegalArgumentException("Unknown probe argument: " + args[i]);
            }
        }
        var config = Config.fromEnvironment(env);
        try (var radio = SpinelRadio.open(config.port(), config.profile(), trace)) {
            System.out.println(new ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsString(radio.probe(false)));
            if (listen > 0) {
                radio.start(config.channel());
                long deadline = System.nanoTime() + listen * 1_000_000_000L;
                while (System.nanoTime() < deadline && !Thread.currentThread().isInterrupted()) {
                    if (radio.receive() instanceof RadioEvent.Frame frame) {
                        var packet = MacFrames.parse(frame);
                        if (packet != null) System.out.printf("%s | CH %d | RSSI %d dBm | LQI %d | %s%n",
                                packet.mac(), frame.channel(), frame.rssi(), frame.lqi(), packet.type());
                    }
                }
            }
        }
    }
}
