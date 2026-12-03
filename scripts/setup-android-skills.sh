#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "$0")/.." && pwd)"
command -v android >/dev/null || { echo 'Install the official Android CLI first.' >&2; exit 1; }
for skill in android-cli adaptive edge-to-edge navigation-3 testing-setup jetpack-compose-performance android-intent-security android-permissions-security play-policy-insights; do
  android --no-metrics skills add "$skill" --project="$root"
done
