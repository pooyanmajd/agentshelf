#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "$0")/.." && pwd)"
cd "$root"
export PYTHONPATH="$root/backend${PYTHONPATH:+:$PYTHONPATH}"
exec python3 -m agentshelf "$@"
