#!/usr/bin/env bash
# Requires bash and jq. Run from any directory (no hardware or HA needed).
set -euo pipefail
options="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)/options.sh"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
cat > "$work/default.json" <<'JSON'
{
  "configuration_source": "home_assistant",
  "radio_profile": "conbee-ii",
  "channel": 25,
  "baudrate": 0,
  "rtscts": false,
  "xonxoff": false,
  "radio_enabled": false,
  "ap_mac": "0200000000000001",
  "enable_integration_api": false
}
JSON
check() {
    local actual="$1" expected="$2"
    [[ "$actual" == "$expected" ]] || {
        printf 'Expected [%s], received [%s]\n' "$expected" "$actual" >&2
        exit 1
    }
}
(
    source "$options" "$work/default.json"
    check "$OEPL_RADIO_SETTINGS_MANAGED" true
    check "$OEPL_RADIO_PROFILE" conbee-ii
    check "$OEPL_PORT" ""
    check "$OEPL_BAUDRATE" ""
    check "$OEPL_RADIO_ENABLED" false
    check "$OEPL_RTSCTS" false
    check "$OEPL_HTTP_HOST" 127.0.0.1
    check "$OEPL_DB" /data/oepl.db
)
jq '.radio_profile="sonoff-zbdongle-e" | .serial_device="/dev/ttyUSB0" |
    .channel=20 | .baudrate=460800 | .rtscts=true | .radio_enabled=true |
    .enable_integration_api=true' "$work/default.json" > "$work/sonoff.json"
(
    source "$options" "$work/sonoff.json"
    check "$OEPL_RADIO_SETTINGS_MANAGED" true
    check "$OEPL_RADIO_PROFILE" sonoff-zbdongle-e
    check "$OEPL_PORT" /dev/ttyUSB0
    check "$OEPL_CHANNEL" 20
    check "$OEPL_BAUDRATE" 460800
    check "$OEPL_RTSCTS" true
    check "$OEPL_RADIO_ENABLED" true
    check "$OEPL_HTTP_HOST" 0.0.0.0
)
jq '.configuration_source="dashboard" | del(.serial_device)' "$work/sonoff.json" > "$work/dashboard.json"
(
    source "$options" "$work/dashboard.json"
    check "$OEPL_RADIO_SETTINGS_MANAGED" false
    check "$OEPL_PORT" ""
)
jq 'del(.serial_device)' "$work/sonoff.json" > "$work/missing-port.json"
if bash -euc 'source "$1" "$2"' _ "$options" "$work/missing-port.json"; then
    echo "Expected failure when HA-managed OpenThread RCP has no serial device" >&2
    exit 1
fi
echo "All option mapping tests passed."
