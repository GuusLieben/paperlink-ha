package org.paperlink.rcp.radio;

public interface ByteTransport extends AutoCloseable {
    byte[] read();
    void write(byte[] bytes);
    @Override void close();
}
