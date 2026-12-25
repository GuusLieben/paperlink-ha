# Changelog

## 0.6.0

- Add Home Assistant Apps repository and app configuration.
- Expose radio profile, device, channel, baud rate, flow control, enabled state and AP MAC.
- Permit choosing Supervisor-managed radio settings or persisted dashboard settings.
- Add an ingress-only dashboard and optional direct integration API.
- Keep SQLite in Supervisor's persistent storage and enable cold backups.
- Preserve standalone Docker and Java deployment.
- Add regression tests for managed configuration and relative dashboard URLs.

SONOFF and generic OpenThread RCP support remains experimental. HA OS installation
and physical hardware validation are still required.
