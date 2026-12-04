#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "$0")/.." && pwd)"
cd "$root"
if [[ ! -f backend/data/fixtures/shelf-notes-v1.apk ||
      ! -f backend/data/fixtures/shelf-notes-v2.apk ||
      ! -f backend/data/fixtures/shelf-notes-v2-wrong-signer.apk ]]; then
  ./scripts/build-fixtures.sh
fi
data_dir="$(mktemp -d)"
backend_pid=''
cleanup() {
  if [[ -n "$backend_pid" ]]; then kill "$backend_pid" 2>/dev/null || true; wait "$backend_pid" 2>/dev/null || true; fi
  rm -rf -- "$data_dir"
}
trap cleanup EXIT INT TERM
./scripts/run-backend.sh --host 127.0.0.1 --port 18787 --data "$data_dir" --quiet --seed-dev &
backend_pid=$!
for _ in {1..30}; do
  kill -0 "$backend_pid" 2>/dev/null || break
  if curl -fsS http://127.0.0.1:18787/health >/dev/null 2>&1; then break; fi
  sleep 0.2
done
kill -0 "$backend_pid" 2>/dev/null || { echo "Backend failed to start on port 18787." >&2; exit 1; }
curl -fsS http://127.0.0.1:18787/health >/dev/null
python3 scripts/backend_scenario.py --base http://127.0.0.1:18787 \
  --v1 backend/data/fixtures/shelf-notes-v1.apk \
  --v2 backend/data/fixtures/shelf-notes-v2.apk \
  --wrong-signer backend/data/fixtures/shelf-notes-v2-wrong-signer.apk
