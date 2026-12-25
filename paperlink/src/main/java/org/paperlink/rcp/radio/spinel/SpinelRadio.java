package org.paperlink.rcp.radio.spinel;

import org.paperlink.rcp.radio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;
import static org.paperlink.rcp.protocol.Bytes.*;
import static org.paperlink.rcp.radio.spinel.Spinel.*;

public final class SpinelRadio implements Radio {
    private final RadioProfile profile;
    private final String port;
    private final SpinelTransport transport;
    private volatile Map<String, Object> info = Map.of();

    public static SpinelRadio open(String configured, RadioProfile profile, boolean trace) {
        String port = SerialTransport.resolvePort(configured, profile);
        return new SpinelRadio(port, profile, new SerialTransport(port, profile), trace);
    }

    public SpinelRadio(String port, RadioProfile profile, ByteTransport serial, boolean trace) {
        this.port = port;
        this.profile = profile;
        this.transport = new SpinelTransport(serial, trace);
    }

    private boolean phoscon() { return profile.dialect() == RadioProfile.Dialect.PHOSCON; }

    private String firmware() {
        byte[] bytes = transport.get(NCP_VERSION);
        int length = bytes.length;
        while (length > 0 && bytes[length - 1] == 0) length--;
        return new String(bytes, 0, length, StandardCharsets.UTF_8);
    }

    private Map<String, Object> identity(String firmware) {
        return Map.of("firmware", firmware, "profile", profile.name(), "port", port, "baudrate", profile.baudrate());
    }

    private void reset() {
        transport.send(RESET, new byte[]{(byte) (phoscon() ? 2 : 1)});
        long deadline = System.nanoTime() + PROPERTY_TIMEOUT;
        while (System.nanoTime() < deadline && !Thread.currentThread().isInterrupted()) {
            var reply = transport.receive();
            if (reply != null && reply.tid() == 0 && reply.property() == LAST_STATUS
                    && resetStatus(PackedInteger.decode(reply.data(), 0).value())) return;
        }
        throw new IllegalStateException("Radio reset not acknowledged");
    }

    private void probeProperty(Map<String, Object> info, String name, int prop, Function<byte[], ?> decode) {
        try {
            info.put(name, decode.apply(transport.get(prop)));
        } catch (RuntimeException e) {
            info.put(name + "_error", e.toString());
        }
    }

    public Map<String, Object> probe(boolean strict) {
        Map<String, Object> result = new LinkedHashMap<>(identity(firmware()));
        probeProperty(result, "protocol_version", PROTOCOL_VERSION, PackedInteger::decodeList);
        probeProperty(result, "capabilities", CAPS, PackedInteger::decodeList);
        probeProperty(result, "hardware_address", HWADDR, bytes -> hex(bytes));
        probeProperty(result, "channels", PHY_CHAN_SUPPORTED, bytes -> {
            List<Integer> channels = new ArrayList<>();
            for (byte b : bytes) channels.add(Byte.toUnsignedInt(b));
            return channels;
        });
        info = Map.copyOf(result);
        if (strict && (!(result.get("capabilities") instanceof List<?> capabilities)
                || !(capabilities.contains(34L) || capabilities.contains(513L))))
            throw new IllegalStateException("RCP did not report raw-radio support: " + result);
        return info;
    }

    @Override public String start(int channel) {
        if (channel < 11 || channel > 26) throw new IllegalArgumentException("Invalid channel");
        String firmware;
        if (phoscon()) {
            firmware = firmware();
            reset();
            info = identity(firmware);
        } else {
            reset();
            var properties = probe(true);
            firmware = (String) properties.get("firmware");
            if (properties.get("channels") instanceof List<?> channels
                    && !channels.isEmpty() && !channels.contains(channel))
                throw new IllegalStateException("Unsupported channel: " + channel);
        }
        setByte(PHY_ENABLED, 1);
        setByte(PHY_CHAN, channel);
        setByte(MAC_PROMISCUOUS_MODE, 2);
        if (phoscon()) setByte(PHOSCON_RX_ON_WHEN_IDLE, 1);
        setByte(MAC_RAW_STREAM_ENABLED, 1);
        return firmware;
    }

    private void setByte(int property, int value) { transport.set(property, new byte[]{(byte) value}); }

    @Override public RadioEvent receive() {
        var message = transport.receive();
        if (message == null) return null;
        if (message.tid() == 0 && message.property() == STREAM_RAW)
            return RawFrames.decode(message.data(), profile.dialect());
        if (message.property() == LAST_STATUS) {
            long status;
            try { status = PackedInteger.decode(message.data(), 0).value(); }
            catch (IllegalArgumentException e) { return null; }
            if (message.tid() != 0) return new RadioEvent.TxResult(message.tid(), (int) status);
            if (resetStatus(status)) throw new IllegalStateException("Unexpected RCP reset: " + status);
        }
        return null;
    }

    @Override public int transmit(byte[] frame, int channel) {
        return transport.send(SET, concat(PackedInteger.encode(STREAM_RAW), RawFrames.encode(frame, channel, profile.dialect())));
    }

    @Override public Map<String, Object> info() { return info; }
    @Override public void close() { transport.close(); }
}
