package org.paperlink.rcp.radio.spinel;

final class Spinel {
    static final int RESET = 1, GET = 2, SET = 3, IS = 6;
    static final int LAST_STATUS = 0, PROTOCOL_VERSION = 1, NCP_VERSION = 2, CAPS = 5, HWADDR = 8;
    static final int PHY_ENABLED = 0x20, PHY_CHAN = 0x21, PHY_CHAN_SUPPORTED = 0x22;
    static final int MAC_RAW_STREAM_ENABLED = 0x37, MAC_PROMISCUOUS_MODE = 0x38, PHOSCON_RX_ON_WHEN_IDLE = 0x3B;
    static final int STREAM_RAW = 0x71;
    static final long PROPERTY_TIMEOUT = 3_000_000_000L;
    static boolean resetStatus(long status) { return status >= 112 && status <= 120; }
    private Spinel() {}
}
