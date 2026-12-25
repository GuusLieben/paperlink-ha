package org.paperlink.rcp.protocol;

public enum PacketType {
    AVAIL_DATA_SHORTREQ(0xE3), BLOCK_REQUEST(0xE4), AVAIL_DATA_REQ(0xE5),
    AVAIL_DATA_INFO(0xE6), BLOCK_PARTIAL_REQUEST(0xE7), BLOCK_PART(0xE8),
    BLOCK_REQUEST_ACK(0xE9), XFER_COMPLETE(0xEA), XFER_COMPLETE_ACK(0xEB),
    PING(0xED), PONG(0xEE);

    public final int code;
    PacketType(int code) { this.code = code; }

    public static PacketType fromCode(int code) {
        for (PacketType type : values()) if (type.code == code) return type;
        return null;
    }
}
