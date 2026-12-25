# PaperLink

> This application was developed with AI assistance. It is experimental and has not
> been end-to-end tested on Home Assistant OS.

PaperLink is a USB-radio OpenEPaperLink access point written in Java with Spring Boot.
It provides radio configuration, display discovery, image upload and a compatibility
API for the OpenEPaperLink Home Assistant integration.

## Getting started

1. Flash the USB radio with compatible RCP firmware (see below).
2. Connect it to the Home Assistant host. Ensure no other application owns the device.
3. Open the PaperLink app's Configuration tab.
4. Select a radio profile and serial device. Set `radio_enabled` to true.
5. Save, start the app, and click **Open Web UI**. Power-cycle a tag to discover the AP.

If desired, choose `configuration_source: dashboard` before starting and use PaperLink's
own device list and live radio controls instead. The radio is disabled by default to
avoid opening the wrong serial device before configuration.

## Hardware and firmware

| Adapter | Required firmware | Default baud rate |
| --- | --- | ---: |
| ConBee II | Phoscon RCP (not deCONZ/ZShark) | 115200 |
| SONOFF ZBDongle-E | OpenThread RCP (Thread Only) | 460800 |
| Generic OpenThread RCP | Compatible raw-radio Spinel RCP | 460800 |

The SONOFF **E** version is the Silicon Labs model, sometimes called Plus V2; the
**P** model is different and not supported by this profile. SONOFF/generic RCP support
is experimental. The actual firmware's baud rate and flow control must match the app.

### Flashing ConBee II

1. Stop other serial clients and back up any existing Zigbee network.
2. Connect the ConBee II to your computer.
3. Open the [Phoscon firmware updater](https://phoscon.de/updater) in a supported desktop
   Chromium browser, connect to the dongle, and select the RCP firmware family
   (the existing PaperLink project used RCP v0.3.1 beta).
4. Perform the update and reconnect the adapter to the Home Assistant host.
5. Configure the `conbee-ii` profile and default UART settings.

### Flashing SONOFF ZBDongle-E

1. Back up any existing Zigbee network and stop ZHA, Zigbee2MQTT, OTBR or other
   software using the dongle. Flashing will replace its current application firmware.
2. Connect the E dongle to a computer and open the
   [Silabs firmware flasher](https://darkxst.github.io/silabs-firmware-builder/).
3. Select **Sonoff ZBDongle-E**, connect to its serial device and choose
   **OpenThread RCP (Thread Only)**, not EZSP or MultiPAN.
4. Flash a compatible build. The default profile assumes 460800 baud without hardware
   or software flow control. Adjust the settings if the firmware uses different values.
5. Return the dongle to the HA host and select `sonoff-zbdongle-e` and its serial device.

See also the [official SONOFF flasher](https://dongle.sonoff.tech/sonoff-dongle-flasher/).
PaperLink does not require an OpenThread Border Router. Do not share a radio with OTBR
or a Zigbee coordinator.

## Configuration

| Option | Default | Description |
| --- | --- | --- |
| `configuration_source` | `home_assistant` | Control radio settings through HA or `dashboard`. |
| `radio_profile` | `conbee-ii` | Radio protocol/profile. |
| `serial_device` | Unset | Device dropdown; leave unset for ConBee II auto-detection. Choose explicitly for OpenThread RCP profiles. |
| `channel` | 25 | IEEE 802.15.4 channel 11–26. |
| `baudrate` | 0 | 0 selects the profile default. |
| `rtscts` | false | Hardware flow control. |
| `xonxoff` | false | Software flow control. |
| `radio_enabled` | false | Open the configured radio. |
| `ap_mac` | `0200000000000001` | 16-digit hexadecimal AP address, unique per AP. |
| `enable_integration_api` | false | Allow direct HTTP/WebSocket access in addition to ingress. |

In `home_assistant` mode, radio options are authoritative on every startup, and live
radio editing in the dashboard is disabled. Save changes in HA and restart the app.
In `dashboard` mode, the same options provide initial defaults, but dashboard-saved
radio settings in SQLite take precedence. Switching to HA mode leaves those settings
untouched; switching back restores them. The AP MAC and direct API option are always
controlled at startup. Tag/image settings can be edited in the dashboard in either mode.

When choosing devices, a stable `/dev/serial/by-id/...` path is preferable when available
in the container. Device availability depends on the Supervisor's serial mappings.
If an alias is not present inside the app, choose the actual `/dev/ttyACM*` or
`/dev/ttyUSB*` path. Restart the app after reconnecting a USB adapter if necessary.

## Connect the OpenEPaperLink integration

Apps and integrations are different. PaperLink installs the access point app; the
existing OpenEPaperLink integration (HACS) is still installed separately.

1. In PaperLink's Configuration tab, set `enable_integration_api: true`.
2. In the **Network** section, assign the optional `8000/tcp` mapping a host port,
   e.g. 8000. Save and restart.
3. Add the OpenEPaperLink integration via **Settings → Devices & services** and
   supply the HA host IP and selected port, e.g. `192.168.1.50:8000`.
4. Discover tags and use the integration's drawing actions.

Ingress is a browser session authenticated by HA; the integration cannot use that URL
as the access point endpoint. Direct API access is disabled by default. When enabled it
is unauthenticated, including the dashboard and image upload routes. Only make it
available on a trusted network; never expose or forward this port to the internet.
The ingress listener is separate on internal port 8099 and permits only the Supervisor
proxy address.

## Data, backups and updates

The database, pending images and tag settings are stored in `/data/oepl.db`, in the
Supervisor-managed persistent app storage. This directory also contains Supervisor's
options file. The app uses cold backups so the database is closed during backup.

When migrating a previous PaperLink instance, stop both servers, back up your old
database (including WAL/SHM if present), and restore/copy a consistent database into
the app data directory using the HA backup/restore or host administration facilities.
The app does not import files from the HA configuration directory automatically.
Keep the previous RF channel and AP MAC. Never run two instances connected to one dongle.

## Troubleshooting

- **No devices:** check Settings → System → Hardware, make sure USB passthrough to the
  HA VM is configured, and restart the app. A raw USB or privileged host mount should
  not be needed for normal USB serial operation.
- **Radio disabled:** enable it in the active configuration source.
- **Radio connection fails:** ensure that ZHA, Zigbee2MQTT, OTBR and serial terminals
  are not using the selected device. Verify RCP firmware and serial parameters.
- **Tags do not check in:** verify RF channel, restart the tag and check signal/battery.
- **Integration cannot connect:** confirm the direct API option and port mapping are
  enabled; the ingress URL is not the integration endpoint.
- **Install fails:** inspect Supervisor build logs. The app builds the Maven project
  from source and needs access to the Docker image registry and Maven Central.

See the full [application documentation](APPLICATION.md) in the repository for diagnostics,
REST endpoints, and project limitations. No production security review or physical
radio test was performed for this Java app packaging release.
