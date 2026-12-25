#!/usr/bin/env bash
# Read validated Supervisor options without evaluating configuration as shell code.
# Source this file in the launcher with the options.json path as its argument.
options_file=${1:?Missing options file}
[[ -r "$options_file" ]] || { echo "Cannot read Home Assistant options: $options_file" >&2; return 1; }

option() {
    jq -er --arg key "$1" 'if has($key) then .[$key] | tostring else error("Missing option: " + $key) end' "$options_file"
}

source_mode=$(option configuration_source)
case "$source_mode" in
    home_assistant) export OEPL_RADIO_SETTINGS_MANAGED=true ;;
    dashboard) export OEPL_RADIO_SETTINGS_MANAGED=false ;;
    *) echo "Invalid configuration_source: $source_mode" >&2; return 1 ;;
esac

OEPL_RADIO_PROFILE=$(option radio_profile)
OEPL_PORT=$(jq -er '.serial_device // ""' "$options_file")
OEPL_BAUDRATE=$(option baudrate)
OEPL_CHANNEL=$(option channel)
OEPL_RTSCTS=$(option rtscts)
OEPL_XONXOFF=$(option xonxoff)
OEPL_RADIO_ENABLED=$(option radio_enabled)
OEPL_MAC=$(option ap_mac)
integration_api=$(option enable_integration_api)

# Empty strings mean profile defaults in PaperLink.
[[ "$OEPL_BAUDRATE" != 0 ]] || OEPL_BAUDRATE=""
if [[ "$source_mode" == home_assistant && "$OEPL_RADIO_ENABLED" == true &&
      "$OEPL_RADIO_PROFILE" != conbee-ii && -z "$OEPL_PORT" ]]; then
    echo "Select an explicit serial_device for OpenThread RCP profiles, or disable radio_enabled." >&2
    return 1
fi

export OEPL_RADIO_PROFILE OEPL_PORT OEPL_BAUDRATE OEPL_CHANNEL OEPL_RTSCTS OEPL_XONXOFF OEPL_RADIO_ENABLED OEPL_MAC
export OEPL_DB=/data/oepl.db OEPL_HTTP_PORT=8000
case "$integration_api" in
    true)
        export OEPL_HTTP_HOST=0.0.0.0
        echo "Direct HTTP API enabled: restrict it to trusted clients."
        ;;
    false) export OEPL_HTTP_HOST=127.0.0.1 ;;
    *) echo "Invalid enable_integration_api: $integration_api" >&2; return 1 ;;
esac
echo "Radio configuration source: $source_mode"
