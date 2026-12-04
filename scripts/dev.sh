#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "$0")/.." && pwd)"
cd "$root"
backend_pid=''
cleanup() {
  if [[ -n "$backend_pid" ]]; then kill "$backend_pid" 2>/dev/null || true; fi
}
trap cleanup EXIT INT TERM
./scripts/run-backend.sh --host 127.0.0.1 --port 8787 --data backend/data --seed-dev &
backend_pid=$!
for _ in {1..30}; do
  kill -0 "$backend_pid" 2>/dev/null || break
  if curl -fsS http://127.0.0.1:8787/health >/dev/null 2>&1; then break; fi
  sleep 0.2
done
kill -0 "$backend_pid" 2>/dev/null || { echo "Backend failed to start on port 8787." >&2; exit 1; }
curl -fsS http://127.0.0.1:8787/health >/dev/null
adb_bin="$(command -v adb || true)"
if [[ -z "$adb_bin" ]]; then
  sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
  if [[ -z "$sdk" && -f local.properties ]]; then sdk="$(sed -n 's/^sdk.dir=//p' local.properties)"; fi
  adb_bin="$sdk/platform-tools/adb"
fi
if [[ -x "$adb_bin" ]] && [[ "$("$adb_bin" get-state 2>/dev/null || true)" == device ]]; then
  "$adb_bin" reverse tcp:8787 tcp:8787
  ./gradlew --no-watch-fs :app:assembleDebug
  "$adb_bin" install -r app/build/outputs/apk/debug/app-debug.apk
  "$adb_bin" shell am start -n com.agentshelf.app/.MainActivity
else
  echo "For a connected emulator or device, set ANDROID_SERIAL and rerun this script."
fi
echo "Backend is running at http://127.0.0.1:8787. Press Ctrl-C to stop."
wait "$backend_pid"
