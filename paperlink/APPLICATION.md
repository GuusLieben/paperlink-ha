# PaperLink RCP — Spring Boot

> [!IMPORTANT]
> This project contains AI-generated code. The original Python implementation was developed iteratively with ChatGPT and tested on physical hardware. This Java port has only been software-tested; it has not undergone a comprehensive human code review or security audit. Treat it as experimental software, review the code before deploying it, and use it at your own risk.

An experimental, standalone [OpenEPaperLink](https://github.com/OpenEPaperLink/OpenEPaperLink) access point powered by an IEEE 802.15.4 radio coprocessor and a Spring Boot backend. Repurpose an existing Zigbee coordinator to communicate with electronic shelf labels without requiring a dedicated ESP32-based access point.

PaperLink communicates directly with the radio using Spinel over serial, provides a browser-based management interface, and implements a subset of the OpenEPaperLink API for compatibility with Home Assistant.

## Features

- Automatic discovery of OpenEPaperLink tags on a configured IEEE 802.15.4 channel.
- Battery voltage, temperature, firmware version, signal strength and last-seen telemetry.
- Black/white and black/white/red image uploads, with automatic resizing and rotation for supported tags.
- Block-based wireless transfers with partial retransmission support.
- Web interface with friendly names, configurable check-in intervals, image previews and transfer progress.
- SQLite persistence for tags, settings and image jobs.
- REST API and experimental OpenEPaperLink-compatible HTTP and WebSocket endpoints.
- Persistent radio configuration through the web dashboard: profile, serial device, channel, baud rate and flow control.
- Hot radio reconfiguration without restarting the HTTP server, with automatic reconnect and connection status.
- Docker Compose deployment, including support for hosts with USB device passthrough.

## Hardware compatibility

PaperLink uses a shared Spinel/HDLC driver with profiles for different radio firmware. Standard Zigbee coordinator firmware is not sufficient.

| Radio | Chipset | Firmware | Profile | Status |
| --- | --- | --- | --- | --- |
| ConBee II | ATSAMR21 | Phoscon RCP v0.3.1 beta | `conbee-ii` (default) | Hardware-tested in the Python version; Java port unverified on hardware |
| SONOFF Zigbee 3.0 USB Dongle Plus V2 (ZBDongle-E) | EFR32MG21 | OpenThread RCP, 460800 baud, no flow control | `sonoff-zbdongle-e` | Experimental; hardware validation pending |
| Other Spinel radios | Various | OpenThread RCP | `openthread` | Experimental; untested on hardware |

The Sonoff ZBDongle-P (CC2652P) is a different product and is not supported by the E profile. Neither a Zigbee NCP nor a MultiPAN RCP is the target of this implementation. A radio must be dedicated to PaperLink, not shared with a Zigbee or Thread network. The generic profile is not a guarantee of compatibility with every Spinel implementation.

| Tag | Hardware ID | Resolution | Colors | Validation |
| --- | --- | --- | --- | --- |
| ST-GR26080 | `0x04` | 296 × 152 | Black, white, red | Discovery and monochrome/color transfers tested |
| ST-GR22080 | `0x03` | 212 × 104 | Black, white, red | Discovery tested; image transfers not yet confirmed |

Both tags were tested with OpenEPaperLink firmware `v0028` or, for the ST-GR22080, discovered in the same test setup. Other firmware versions and hardware types are not validated. Unknown tags can be discovered, but image uploads may require explicit dimensions and rotation. Hardware profiles are currently bundled rather than downloaded dynamically.

## Getting started

### Prerequisites

- A radio flashed with the appropriate RCP firmware (see below).
- Electronic shelf labels already running compatible OpenEPaperLink tag firmware.
- Java 21 or newer (Java 25 recommended), Maven 3.9+ for building from source, or Docker with Docker Compose.
- Exclusive access to the radio's serial device. Stop deCONZ, Zigbee2MQTT, or any other process using the same stick.

Flashing the radio replaces its existing coordinator firmware. Back up any existing Zigbee network before repurposing the device. Use a spare radio where possible. This project does not flash radios or tags.

### Flashing the ConBee II

1. Stop other applications accessing the dongle, connect it directly to your computer and open the [Phoscon firmware updater](https://phoscon.de/updater) in a supported desktop browser (e.g. Chrome or Edge).
2. Select your **ConBee II** and connect to its serial device.
3. Choose the **RCP** firmware family, specifically the tested `rcp v0.3.1 beta` release if available. Do not select deCONZ (Zigbee coordinator) or ZShark (sniffer).
4. Start the update, wait until the updater reports success, disconnect it from the browser and reconnect the dongle if required.
5. Use the default `conbee-ii` profile, 115200 baud and no flow control.

See the [Phoscon RCP repository](https://github.com/dresden-elektronik/phoscon-rcp) and [ConBee II installation documentation](https://www.phoscon.de/en/conbee2/install) for upstream instructions.

### Flashing the SONOFF ZBDongle-E

Use an **E-version** dongle, also sold as the Zigbee 3.0 USB Dongle Plus V2. Check the model on the casing before flashing.

1. Back up any existing Zigbee network and stop all applications using this dongle (Zigbee2MQTT, ZHA, OTBR, serial terminals, etc.).
2. Connect the dongle to a computer and open the [Silabs Firmware Flasher](https://darkxst.github.io/silabs-firmware-builder/) in Chrome or Edge.
3. Under **Sonoff ZBDongle-E**, select **Connect** and choose its USB serial port.
4. Choose **OpenThread RCP (Thread Only)**, using the recommended 460800 baud build with no hardware flow control. Do not choose EZSP/Zigbee NCP or MultiPAN RCP.
5. Start flashing and wait for confirmation. Disconnect from the browser and reconnect the dongle if needed.
6. Find the resulting serial port:
   ```sh
   # On Linux:
   ls -l /dev/serial/by-id/
   ```
7. Select the `sonoff-zbdongle-e` profile with the explicit port.

Alternatively, use the [official SONOFF Dongle Flasher](https://dongle.sonoff.tech/sonoff-dongle-flasher/) and select the ZBDongle-E OpenThread RCP firmware. Check the selected build's baud rate and flow-control settings and override the profile defaults if they differ. Refer to [SONOFF's supported firmware list](https://dongle.sonoff.tech/guide/zbdongle-e/supported_firmware/) for firmware categories.

No Thread network or OpenThread Border Router is needed: PaperLink talks to the RCP directly. The flasher workflow and firmware availability are documented upstream; actual Sonoff OEPL communication is not yet confirmed.

### Radio diagnostics

Build the application or extract the runnable distribution as shown below. Ensure PaperLink and all other serial clients are stopped. First run a read-only Spinel property probe:

```sh
java --enable-native-access=ALL-UNNAMED -jar paperlink-rcp-java-0.6.0.jar probe --profile sonoff-zbdongle-e --port /dev/ttyUSB0
```

This reports the firmware string, Spinel protocol version, capabilities, hardware address and supported channels. OpenThread RCP should advertise a raw-radio capability (34 or 513). Property errors are included in the output.

Then initialize the radio and listen passively for tags on channel 25:

```sh
java --enable-native-access=ALL-UNNAMED -jar paperlink-rcp-java-0.6.0.jar probe --profile sonoff-zbdongle-e --port /dev/ttyUSB0 --channel 25 --listen 60
```

Power-cycle a tag while listening. The probe does not respond to PING or send data; run the server for two-way communication. Add `--verbose` for raw Spinel messages. Use another supported channel if the tag is searching elsewhere. Close the probe before starting the server.

Validation checklist for newly supported hardware:

- [ ] Spinel property probe works and reports raw-radio support.
- [ ] Passive probe receives a recognizable OEPL PING or check-in.
- [ ] Server responds to PING and the tag registers and checks in.
- [ ] Upload a monochrome test image and verify the actual screen.
- [ ] Upload a black/white/red image and verify transfer completion and rendering.

These tests remain to be performed on the Sonoff hardware.

### Run locally

The source distribution is a conventional Maven project. Compile and run its JUnit suite, then package the executable JAR:

```sh
mvn clean verify
cd target
```

Alternatively, use the executable release JAR, which bundles the runtime dependencies and requires Java 21+ but no Maven installation.

Start the server (choose the radio and device in the dashboard):

```sh
java --enable-native-access=ALL-UNNAMED -jar paperlink-rcp-java-0.6.0.jar
```

Open <http://localhost:8000>, choose **Radio settings**, select the correct radio profile and serial device, then select **Save & apply**. Optionally start with `OEPL_RADIO_ENABLED=false` to configure the radio before using it. ConBee II auto-detection is supported.

For first-start automation, the previous environment-variable options are still accepted:

```sh
OEPL_RADIO_PROFILE=sonoff-zbdongle-e OEPL_PORT=/dev/ttyUSB0 \
  java --enable-native-access=ALL-UNNAMED -jar paperlink-rcp-java-0.6.0.jar
```

Use the actual serial path (e.g. `/dev/serial/by-id/...` on Linux, `/dev/cu.*` on macOS, or `COM3` on Windows). To allow Home Assistant or other trusted LAN clients to connect, set `OEPL_HTTP_HOST=0.0.0.0` or Spring's `--server.address=0.0.0.0`.

Native access is enabled explicitly for jSerialComm and SQLite JDBC, which handle their own native bindings. No custom JNI, JNA or Foreign Function & Memory bindings are necessary. Run one instance per radio. For testing the HTTP server without a radio, set `OEPL_RADIO_ENABLED=false`.

### Run with Docker

Set the serial device path, preferably a stable `/dev/serial/by-id/` path where available:

```sh
export CONBEE_DEVICE=/dev/ttyACM0
docker compose up --build -d
```

For the Sonoff E instead, use:

```sh
export CONBEE_DEVICE=/dev/ttyUSB0
export OEPL_RADIO_PROFILE=sonoff-zbdongle-e
docker compose up --build -d
```

The host path variable retains its historical name `CONBEE_DEVICE` for backwards compatibility, regardless of the actual radio. Compose maps the device to `/dev/ttyACM0` inside the container.

Open `http://<host>:8000`. The supplied Compose configuration persists data in `./data`. Ensure the host grants access to the USB serial device. Docker deployment has not yet been validated for the Java port.

The default Compose file passes through **one** device. To choose between more than one device in the UI, pass them all through by editing the service's `devices` list (use the actual stable host paths, and distinct container-side paths):

```yaml
devices:
  - "/dev/serial/by-id/YOUR_CONBEE_DEVICE:/dev/ttyACM0"
  - "/dev/serial/by-id/YOUR_SONOFF_DEVICE:/dev/ttyUSB0"
```

Recreate the container after changing device mappings. The UI lists serial devices visible to the running server/container, not every USB device on the host. Select the corresponding **container** path. No privileged container or Docker socket access is required.


## Usage

1. Start the server and power on a compatible tag.
2. Wait for the tag to discover the access point and check in.
3. Select the tag in the web interface and upload an image.
4. Enable color encoding if the tag supports red.
5. Wait for the next check-in and transfer completion.

A queued image is not pushed immediately: the tag requests its update when it wakes. Short check-in intervals are useful during development, while longer intervals reduce wake-ups. Avoid replacing an image during an active transfer. Completion indicates that the tag acknowledged the transfer, not that the physical screen was visually verified.

## Home Assistant

To run PaperLink as a native Home Assistant app, follow the [app documentation](DOCS.md).
The repository includes Supervisor configuration, USB serial access, ingress, and optional direct integration access.


PaperLink aims to work with the existing [OpenEPaperLink Home Assistant integration](https://github.com/OpenEPaperLink/Home_Assistant_Integration), without a separate custom integration.

1. Install the OpenEPaperLink integration through HACS.
2. In Home Assistant, go to **Settings → Devices & services → Add integration**.
3. Select OpenEPaperLink and enter the PaperLink host and port, for example `192.168.1.50:8000`.
4. Once the tags are discovered, use the integration's drawing actions to generate display content.

Example action (replace the device ID with the actual Home Assistant device):

```yaml
action: open_epaper_link.drawcustom
target:
  device_id: YOUR_DISPLAY_DEVICE_ID
data:
  background: white
  payload:
    - type: text
      value: "Hello from Home Assistant!"
      x: 8
      y: 12
      size: 18
      color: black
```

Integration setup with the Python version has been demonstrated after adding the `/get_wifi_config` compatibility endpoint. End-to-end Home Assistant image uploads are still being validated; the multipart upload compatibility fix is included in this release. Not all integration actions are supported. Do not use tag or AP firmware update actions.

## Configuration

### Web configuration

The **Radio settings** panel contains:

- Radio profile (ConBee II, SONOFF ZBDongle-E or generic OpenThread RCP).
- A list of serial devices detected by jSerialComm, including descriptions and stable Linux USB aliases where available. Refresh to detect newly attached devices. Previously selected devices remain visible when disconnected.
- Advanced radio channel (11–26), baud rate and RTS/CTS or XON/XOFF flow control. Changing the profile resets the UART defaults.
- Enable/disable the radio, save and apply changes, or reconnect using the saved configuration.

Settings are stored as a single row in the existing SQLite database's new `radio_settings` table. Environment variables supply initial defaults until the first web save; persisted radio settings subsequently take precedence. Set `OEPL_RADIO_SETTINGS_MANAGED=true` to make the startup radio options authoritative and disable dashboard radio edits (saved settings remain intact). Server bind address, HTTP port, database path and AP MAC remain startup configuration. Changing the RF channel may require tags to rediscover the AP. Keep the existing AP MAC when migrating.

Saving changes interrupts an active radio transfer, closes the old radio connection and reconnects using the selected configuration. The HTTP server remains running, and pending jobs stay in SQLite for retry. A failed connection is shown in the UI; the radio worker retries and can be reconfigured or disabled at any time.

To restore environment defaults, stop the application, back up the database, and delete the single row in `radio_settings` using an SQLite client (`DELETE FROM radio_settings;`). Do not delete the other tables.

### Startup defaults

| Environment variable | Default | Description |
| --- | --- | --- |
| `OEPL_RADIO_PROFILE` | `conbee-ii` | Radio profile: `conbee-ii`, `sonoff-zbdongle-e` or `openthread` |
| `OEPL_PORT` | Auto-detect (ConBee only) | Serial device; required for other profiles |
| `OEPL_BAUDRATE` | Profile default | UART speed override (115200 or 460800 by default) |
| `OEPL_RTSCTS` | `false` | Hardware flow control |
| `OEPL_XONXOFF` | `false` | Software flow control |
| `OEPL_CHANNEL` | `25` | IEEE 802.15.4 radio channel |
| `OEPL_MAC` | `0200000000000001` | 64-bit AP radio address; use a unique address per AP |
| `OEPL_DB` | `oepl.db` | SQLite database path (overridden by the Docker image) |
| `OEPL_HTTP_HOST` | `127.0.0.1` | HTTP bind address (Docker uses `0.0.0.0`) |
| `OEPL_HTTP_PORT` | `8000` | HTTP listen port |
| `OEPL_RADIO_ENABLED` | `true` | Set false to run without a radio |
| `OEPL_RADIO_SETTINGS_MANAGED` | `false` | When true, use startup radio settings only |
| `CONBEE_DEVICE` | `/dev/ttyACM0` | Host serial device mapped by Docker Compose |

## API

A lightweight endpoint reference is available at `/docs` and a compatible OpenAPI specification at `/openapi.json`. The Java port does not bundle Swagger UI.

| Method | Endpoint | Purpose |
| --- | --- | --- |
| GET | `/api/status` | Radio and AP status, including whether radio settings are managed externally |
| GET | `/api/tags` | Discovered tags and telemetry |
| GET | `/api/radio/settings` | Current desired radio configuration |
| GET | `/api/radio/profiles` | Available radio profiles and defaults |
| GET | `/api/radio/devices` | Enumerated serial device paths and metadata |
| PUT | `/api/radio/settings` | Persist and apply a complete JSON radio configuration (409 when managed externally) |
| POST | `/api/radio/reconnect` | Reconnect using the current settings |
| POST | `/api/tags/{mac}/image` | Queue an image using multipart field `file` |
| POST | `/api/tags/{mac}/settings` | Update tag settings |
| GET | `/api/tags/{mac}/preview/{state}` | Retrieve an image preview |

Example upload:

```sh
curl -F 'file=@image.png' \
  'http://localhost:8000/api/tags/0000033506733E1B/image?color=true'
```

The compatibility layer also provides `/get_db`, `/sysinfo`, `/get_ap_config`, `/imgupload`, `/tagtypes/{filename}`, `/current/{mac}.raw` and `/ws`. The `/get_wifi_config` endpoint and flexible multipart upload handler are included in this release. These endpoints emulate a subset of the upstream API; full compatibility is not guaranteed.

## Architecture

```mermaid
flowchart LR
    HA[Home Assistant] --> API[HTTP / WebSocket routers]
    UI[Web interface] --> API
    API --> Services[Application services]
    Services --> Registry[Tag registry]
    Services --> Jobs[Image queue]
    Registry <--> DB[(SQLite)]
    Jobs <--> DB
    Worker[Radio worker] --> AP[OEPL access point]
    AP --> Registry
    AP --> Jobs
    AP --> Transfer[Transfer manager]
    Transfer --> Jobs
    Worker --> Session[Radio session]
    Session <-->|Spinel / HDLC| Radio[IEEE 802.15.4 RCP]
    Radio <-->|802.15.4 / OEPL| Tags[E-paper tags]
```

The HTTP layer and the radio worker share the same application services. SQL is isolated
in the repository, and the radio thread owns all in-flight transmissions and block
scheduling. Cached tag intervals and image jobs allow the AP to reply to a check-in
before performing telemetry database writes.

```text
pom.xml                          # Spring Boot Maven project and executable JAR
src/main/java/org/paperlink/rcp/
  PaperLink.java                 # Spring Boot entry point
  ApplicationConfiguration.java  # Spring bean configuration and lifecycle
  Config.java                    # Environment configuration
  RadioProbe.java                # Capability and RF discovery
  protocol/                      # OEPL MAC frames, payloads, and block parts
  radio/                         # Radio abstraction, serial I/O, session tracking
    spinel/                      # HDLC framing, packed integers, Spinel radio
  image/                         # Tag geometry, image encoding and previews
  storage/                       # SQLite repository and persistent records
  service/                       # Tag registry, image queue, AP, transfer scheduling
  http/                          # Spring MVC controllers, legacy compatibility, WebSocket events
src/main/resources/
  application.properties         # Spring Boot HTTP and upload defaults
  web/                           # Dashboard and radio settings (HTML/CSS/JavaScript)
  openapi.json                   # API reference
src/test/java/                   # JUnit regression tests
Dockerfile
compose.yaml
```

### Dependency choices

| Library | Responsibility |
| --- | --- |
| Spring Boot 4.0.10 / Spring MVC / embedded Tomcat | HTTP, multipart uploads, WebSocket connections, dependency injection and static assets |
| Jackson 3 | JSON serialization |
| jSerialComm | Cross-platform serial communication (native implementation behind Java API) |
| SQLite JDBC | Existing database format using JDBC |
| Java ImageIO and Java2D | Image decoding, resizing, rotation and previews |
| SLF4J | Logging |
| JUnit Jupiter | Unit and integration testing |

The Java language baseline is 21 (records, switch patterns, modern concurrency); Java 25 is recommended for deployment. Direct FFM is intentionally not used because the native operations are already supported by established libraries. OEPL and Spinel codecs remain pure Java.

## Testing and upgrades

```sh
mvn test
```

The tests cover wire framing and checksum validation, MAC address byte order, block masks,
raw receive metadata for both dialects, color/mono framebuffer geometry, persistent jobs,
simulated tag communication, HTTP uploads, static assets and WebSocket messages,
radio switching without overlapping serial sessions, validation and persistent settings after restart.
The sources were compiled and the tests executed with Java 21 and the Eclipse compiler
against the real dependency JARs. The Maven dependency resolution could not be completed
in the development environment; the conventional Maven build configuration is supplied
for local builds. The previous standalone release JAR uses the Spring Boot launcher with compiled classes and nested dependency JARs. For v0.6.0, all 18 Java regression tests passed using the Java 21 runtime, Eclipse compiler and the real v0.5 dependency JARs. The Home Assistant container build, ingress runtime and physical radio remain to be tested.

### Migrating from the Python or previous Java implementation

1. Stop the previous server and back up your existing database and Docker data directory; include SQLite WAL/SHM files if present.
2. Extract the Java release into a new directory.
3. Copy the closed database to the new directory, or set `OEPL_DB` to its absolute path. For Docker, copy the existing `data/` directory and local `.env` file.
4. Retain the AP MAC, IEEE 802.15.4 channel, and radio settings.
5. Start the Java version and verify discovery and image transfers on your displays.

The SQLite tables, REST endpoints, Home Assistant identity, radio profile names and baud rate
defaults are retained. The API reports build version 0.6.0 and the legacy `conbee` identity for compatibility. The new radio configuration table is added automatically.
The existing web UI is included. Java ImageIO has a narrower set of built-in decoders
than Pillow; PNG and JPEG are recommended. Java2D resampling and the Java Floyd–Steinberg
implementation can differ in individual pixels from Pillow; bit-plane ordering, rotation
and size are preserved. The image preview is generated from the actual encoded framebuffer.
Error response details may differ from FastAPI. No physical RF tests were performed for the Java port.

## Limitations and security

This is an early proof of concept, not a production-ready replacement for the official access point.

- No authentication or built-in TLS. Anyone who can reach the dashboard/API can change the radio configuration and upload images. Keep the service on a trusted private network; never expose it directly to the internet.
- One radio and one server worker per instance. Concurrent tag requests may require retries.
- Limited hardware profiles and fixed-channel operation.
- Incomplete upstream API compatibility, including AP configuration, advanced tag commands and firmware updates.
- Image previews are available for newly uploaded images; existing physical screen contents cannot be read back by this application.
- Software regression tests exist, but no Java hardware regression tests or security audit.

## Contributing

Contributions, hardware compatibility reports, bug fixes and code reviews are welcome. In particular, help with protocol validation, additional tag profiles, Home Assistant compatibility, automated tests and radio abstraction would be valuable.

When reporting an issue, include the radio model and firmware, tag hardware ID and firmware, deployment method, relevant logs and reproduction steps. Remove credentials and other sensitive information before posting logs.

## Acknowledgements

- [OpenEPaperLink](https://github.com/OpenEPaperLink/OpenEPaperLink) for the tag firmware, protocol and access point ecosystem.
- [OpenThread](https://github.com/openthread/openthread) for the Spinel protocol and RCP implementation.
- [Silabs Firmware Builder](https://github.com/darkxst/silabs-firmware-builder) for the ZBDongle-E firmware builds.
- [Phoscon RCP](https://github.com/dresden-elektronik/phoscon-rcp) for the radio coprocessor firmware.
- [OpenEPaperLink Home Assistant integration](https://github.com/OpenEPaperLink/Home_Assistant_Integration) for the integration and drawing functionality.
- ChatGPT for assisting with implementation, debugging and documentation.

This is an independent experimental project and is not affiliated with or endorsed by the upstream projects or hardware manufacturers.

## License

A license has not yet been selected. Before publishing this project as open source, review the licenses of upstream code and dependencies and add an appropriate `LICENSE` file.
