package org.paperlink.rcp.radio;

import com.fazecast.jSerialComm.SerialPort;
import java.util.Arrays;
import java.util.concurrent.locks.LockSupport;

public final class SerialTransport implements ByteTransport {
    private final SerialPort port;

    public static String resolvePort(String configured, RadioProfile profile) {
        if (configured != null && !configured.isBlank()) return configured;
        if (!profile.name().equals("conbee-ii")) throw new IllegalArgumentException("Set OEPL_PORT explicitly");
        return Arrays.stream(SerialPort.getCommPorts())
                .filter(p -> p.getVendorID() == 0x1CF1 && p.getProductID() == 0x0030)
                .map(SerialPort::getSystemPortPath).findFirst()
                .orElseThrow(() -> new IllegalStateException("ConBee II not found; specify OEPL_PORT"));
    }

    public SerialTransport(String path, RadioProfile profile) {
        port = SerialPort.getCommPort(path);
        port.setComPortParameters(profile.baudrate(), 8, SerialPort.ONE_STOP_BIT, SerialPort.NO_PARITY);
        port.setComPortTimeouts(SerialPort.TIMEOUT_NONBLOCKING, 0, 0);
        int flow = SerialPort.FLOW_CONTROL_DISABLED;
        if (profile.rtscts()) flow |= SerialPort.FLOW_CONTROL_RTS_ENABLED | SerialPort.FLOW_CONTROL_CTS_ENABLED;
        if (profile.xonxoff()) flow |= SerialPort.FLOW_CONTROL_XONXOFF_IN_ENABLED | SerialPort.FLOW_CONTROL_XONXOFF_OUT_ENABLED;
        port.setFlowControl(flow);
        if (!port.openPort()) throw new IllegalStateException("Unable to open serial port " + path);
        port.flushIOBuffers();
    }

    @Override public byte[] read() {
        int available = port.bytesAvailable();
        if (available < 0) throw new IllegalStateException("Serial port disconnected");
        if (available == 0) {
            LockSupport.parkNanos(2_000_000);
            return new byte[0];
        }
        byte[] bytes = new byte[Math.min(available, 4096)];
        int read = port.readBytes(bytes, bytes.length);
        if (read < 0) throw new IllegalStateException("Serial read failed");
        return Arrays.copyOf(bytes, read);
    }

    @Override public void write(byte[] bytes) {
        long deadline = System.nanoTime() + 1_000_000_000L;
        int offset = 0;
        while (offset < bytes.length) {
            if (Thread.currentThread().isInterrupted()) throw new IllegalStateException("Serial write cancelled");
            int written = port.writeBytes(bytes, bytes.length - offset, offset);
            if (written < 0 || System.nanoTime() > deadline) throw new IllegalStateException("Serial write failed or timed out");
            if (written == 0) LockSupport.parkNanos(1_000_000);
            offset += written;
        }
    }

    @Override public void close() { port.closePort(); }
}
