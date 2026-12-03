#!/usr/bin/env bash
set -euo pipefail
umask 077
root="$(cd -- "$(dirname -- "$0")/.." && pwd)"
cd "$root"
command -v codex >/dev/null || { echo 'Install Codex CLI first.' >&2; exit 1; }
command -v python3 >/dev/null || { echo 'Install Python 3 first.' >&2; exit 1; }
tmp="$(mktemp -d)"
trap 'rm -rf -- "$tmp"; unset SUBQ_API_KEY' EXIT
codex debug models --bundled | python3 -c '
import json, sys
base=json.load(sys.stdin)["models"][0]
base.update(slug="subq-savant-1.4",display_name="SubQ Savant 1.4",
  context_window=4000000,max_context_window=4000000,
  default_reasoning_level="low",
  supported_reasoning_levels=[dict(effort=e,description=d) for e,d in
    [("low","Fastest"),("high","Deeper"),("max","Deepest")]],
  service_tiers=[],default_service_tier=None,supports_reasoning_summary=False,support_verbosity=False)
json.dump({"models":[base]},sys.stdout)
' >"$tmp/savant-models.json"
if [[ "${1:-}" == '--check' ]]; then
  python3 - "$tmp/savant-models.json" <<'PY'
import json,sys
model=json.load(open(sys.argv[1]))["models"][0]
assert model["slug"] == "subq-savant-1.4" and model["context_window"] == 4_000_000
print("Savant catalog and bundled model command verified; no API request made.")
PY
  exit 0
fi
if [[ -z "${SUBQ_API_KEY:-}" ]]; then
  [[ -t 0 ]] || { echo 'Set SUBQ_API_KEY via your secret manager.' >&2; exit 1; }
  IFS= read -r -s -p 'SubQ API key (hidden): ' SUBQ_API_KEY
  printf '\n' >&2
  [[ -n "$SUBQ_API_KEY" ]] || exit 1
  export SUBQ_API_KEY
fi
codex --sandbox workspace-write \
  -c 'model="subq-savant-1.4"' \
  -c 'model_provider="subq"' \
  -c "model_catalog_json=\"$tmp/savant-models.json\"" \
  -c 'model_providers.subq.name="SubQ"' \
  -c 'model_providers.subq.base_url="https://api.subq.ai/v1"' \
  -c 'model_providers.subq.env_key="SUBQ_API_KEY"' \
  -c 'model_providers.subq.wire_api="responses"' \
  -c 'shell_environment_policy.inherit="core"' \
  -c 'shell_environment_policy.exclude=["SUBQ_API_KEY","OPENAI_API_KEY","ANTHROPIC_API_KEY","GITHUB_TOKEN","GH_TOKEN"]' \
  "Implement AgentShelf end to end. Follow AGENTS.md and docs/PRODUCT.md. Make actual changes and verify the acceptance gates. Do not push or deploy."
