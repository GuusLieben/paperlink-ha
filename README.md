# PaperLink Apps for Home Assistant

> **AI-generated code:** PaperLink was developed with AI assistance. It is an experimental
> project; review the source and verify it on your hardware before relying on it.

This repository contains the PaperLink Home Assistant app (formerly called an add-on).
PaperLink uses an IEEE 802.15.4 USB radio to communicate with OpenEPaperLink e-paper
tags, without an ESP-based access point.

## Install from a custom repository

1. Publish the contents of this repository to a Git repository reachable by your Home
   Assistant OS instance. Keep `repository.yaml` at its root.
2. In Home Assistant, navigate to **Settings → Apps → Install app**.
3. Open the three-dot menu → **Repositories** and add the Git repository URL.
4. Select **PaperLink** from **PaperLink Apps**, then **Install**.
   Supervisor builds the Docker image locally. The first build can take several minutes.
5. On the Configuration tab, select the radio profile and serial device, enable the radio,
   save, then start the app. Use **Open Web UI** to access the dashboard.

See [PaperLink app documentation](paperlink/DOCS.md) for all settings, required radio
firmware, connecting the OpenEPaperLink integration, migration and troubleshooting.

## Integration with Home Assistant

PaperLink acts as an access point for OpenEPaperLink displays, handling radio communication, tag discovery, and image transfers. It does not provide its own native Home Assistant integration.

To control your displays directly from Home Assistant, use the existing [OpenEPaperLink integration](https://github.com/OpenEPaperLink/Home_Assistant_Integration), available through HACS.

Once installed, configure the integration to connect to your PaperLink server using its IP address and exposed API port. This allows you to manage displays, monitor tag telemetry, and generate display content through Home Assistant scripts and automations.

When running PaperLink as a Home Assistant App, ensure that the direct integration API is enabled and its port is exposed in the App's network configuration.


## Repository layout

```text
repository.yaml             # Home Assistant app store metadata
README.md
paperlink/
  config.yaml               # App options, hardware access and ingress
  Dockerfile                # Shared standalone and HA image build
  ha/
    run.sh                  # Container entrypoint and HA process lifecycle
    options.sh              # Supervisor options -> OEPL environment variables
    nginx.conf              # Restricted Home Assistant ingress listener
  translations/en.yaml       # Configuration UI labels
  DOCS.md                   # App documentation
  CHANGELOG.md
  README.md                 # App store introduction
  APPLICATION.md            # Full standalone documentation and diagnostics
  compose.yaml
  pom.xml
  src/                      # Spring Boot server and regression tests
```

The app declares amd64 and aarch64. The current release uses an on-device source build
(no pre-published image or registry account is needed). For public distribution, publish
a multi-architecture image to your registry and add its repository name (without a tag)
to `paperlink/config.yaml` as `image`. Tag the image with the exact app version and
keep the app's metadata version and image release in sync. See the [official publishing
guide](https://contributors.home-assistant.io/apps/guides/publish/).

## Standalone Docker / Java

The original deployment method remains available from the `paperlink/` folder.
See the [application documentation](paperlink/APPLICATION.md).

## Development checks

From the `paperlink/` directory, run `mvn verify` for the server tests,
`bash ha/tests/test-options.sh` (requires jq), and
`python3 ha/tests/test_launcher.py` for stubbed launcher lifecycle checks.
The release has 18 passing Java regression tests, successful option mapping and
three successful launcher lifecycle tests. Docker/Supervisor and physical-radio
validation remain outstanding.

## Maintainers

Add your actual repository URL and maintainer metadata to `repository.yaml` and the
app URL to `paperlink/config.yaml` before public distribution. Only the repository
name is required for discovery. A project license has not yet been selected; review
the upstream licenses and add an appropriate LICENSE before publishing as open source.
