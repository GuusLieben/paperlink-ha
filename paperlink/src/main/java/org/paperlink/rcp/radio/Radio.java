package org.paperlink.rcp.radio;

import java.util.Map;

public interface Radio extends AutoCloseable {
    String start(int channel);
    int transmit(byte[] frame, int channel);
    RadioEvent receive();
    Map<String, Object> info();
    @Override void close();
}
