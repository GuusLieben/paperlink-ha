package org.paperlink.rcp.radio;

public sealed interface RadioEvent {
    record Frame(byte[] data, int channel, int rssi, int lqi) implements RadioEvent {}
    record TxResult(int token, int status) implements RadioEvent {}
}
