package org.paperlink.rcp.storage;

import org.paperlink.rcp.protocol.Payloads;

public record ImageJob(byte[] data, int kind, byte[] version) {
    public ImageJob(byte[] data, int kind) { this(data, kind, Payloads.version(data)); }
}
