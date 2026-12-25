#!/usr/bin/env bash
set -euo pipefail

app_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
java_command=(java --enable-native-access=ALL-UNNAMED -Djava.awt.headless=true -jar "$app_dir/paperlink.jar")

if [[ "${OEPL_HA_APP:-false}" != true ]]; then
    exec "${java_command[@]}" "$@"
fi

source "$app_dir/ha/options.sh" "${OEPL_HA_OPTIONS_FILE:-/data/options.json}"

# Run the two processes together. If either fails, stop its peer and exit so
# Supervisor can observe the failure. Forward SIGTERM and wait for Java to close
# its radio and database resources cleanly.
nginx -t -c "$app_dir/ha/nginx.conf"
pids=()
stop() {
    trap '' TERM INT
    if (( ${#pids[@]} > 0 )); then
        kill -TERM "${pids[@]}" 2>/dev/null || true
        wait "${pids[@]}" 2>/dev/null || true
    fi
}
trap 'exit 0' TERM INT
trap stop EXIT

"${java_command[@]}" "$@" &
pids+=("$!")
nginx -c "$app_dir/ha/nginx.conf" -g 'daemon off;' &
pids+=("$!")
status=0
wait -n "${pids[@]}" || status=$?
# A clean exit of either long-running service is unexpected as well.
if (( status == 0 )); then status=1; fi
exit "$status"
