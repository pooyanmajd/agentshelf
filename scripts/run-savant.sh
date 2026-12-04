#!/usr/bin/env bash
set -euo pipefail
umask 077
case "${1:-}" in
  ''|--probe|--check|--build|--review|--design|--components|--studio) ;;
  *) echo "Usage: $0 [--check|--probe|--build|--review|--design|--components|--studio]" >&2; exit 2 ;;
esac
if (( $# > 1 )); then
  echo "Expected at most one mode." >&2
  exit 2
fi
root="$(cd -- "$(dirname -- "$0")/.." && pwd)"
cd "$root"
command -v codex >/dev/null || { echo 'Install Codex CLI first.' >&2; exit 1; }
command -v python3 >/dev/null || { echo 'Install Python 3 first.' >&2; exit 1; }
tmp="$(mktemp -d)"
trap 'rm -rf -- "$tmp"; unset SUBQ_API_KEY' EXIT
export CODEX_HOME="$tmp/codex"
mkdir -p "$CODEX_HOME"
codex debug models --bundled | python3 -c '
import json, sys
base=json.load(sys.stdin)["models"][0]
base.update(slug="subq-savant-1.4",display_name="SubQ Savant 1.4",
  context_window=4000000,max_context_window=4000000,
  default_reasoning_level="low",
  supported_reasoning_levels=[dict(effort=e,description=d) for e,d in
    [("low","Fastest"),("high","Deeper"),("max","Deepest")]],
  tool_mode=None,apply_patch_tool_type=None,additional_speed_tiers=[],
  experimental_supported_tools=[],use_responses_lite=False,
  service_tiers=[],default_service_tier=None,supports_reasoning_summary_parameter=False,support_verbosity=False)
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
prompt="Implement AgentShelf end to end. Start by reading AGENTS.md and README.md with the shell tool. Make actual changes and verify the acceptance gates. Do not push or deploy."
args=(--sandbox workspace-write)
if [[ "${1:-}" == '--probe' ]]; then
  args=(exec --json --sandbox read-only)
  prompt="Use the shell to run git rev-parse HEAD. Return the hash from the command."
elif [[ "${1:-}" == '--review' ]]; then
  args=(exec --json --sandbox workspace-write)
  prompt="Review the complete AgentShelf working tree including all new files. Read the product contract. Find and fix concrete correctness, security and usability issues in the implementation, development scripts and CI. Add regression coverage for important fixes and remove obsolete task artifacts. Keep changes focused. Run available verification. Do not commit, push or deploy. Report fixes and outstanding issues."
elif [[ "${1:-}" == '--build' || "${1:-}" == '--design' || "${1:-}" == '--components' || "${1:-}" == '--studio' ]]; then
  if [[ "$1" == '--design' ]]; then
    prompt="Implement the full UI redesign in docs/DESIGN.md. Use one shell tool call per step. Ensure each successful command returns visible text (after a silent edit, print the changed filenames). Implement and verify the screens, theme, and session behavior. The host supervisor handles Gradle and emulator verification. Read AGENTS.md and inspect the current screens, implement the design in this checkout, run the available tests, and report progress to the live log. Leave commit and push to the supervisor."
  fi
  if [[ "$1" == '--studio' ]]; then
    prompt="Implement docs/STUDIO.md in this checkout. Make actual changes. Use one shell tool per step and visible stdout after edits. Supervisor runs Gradle and device verification. Do not commit or push."
  fi
  if [[ "$1" == '--components' ]]; then
    prompt="Implement docs/COMPONENTS.md in this checkout. Use one shell tool call per step with visible output after each edit. Make actual edits. Host supervisor handles Gradle and emulator checks. Do not commit or push."
  fi
  args=(exec --json --sandbox workspace-write -c 'model_reasoning_effort="high"')
  mkdir -p .runs
  logfile="$(mktemp ".runs/build-$(date +%Y%m%d-%H%M%S)-XXXXXX")"
  ln -sfn "$(basename "$logfile")" .runs/latest.log
  echo "Live log: $root/.runs/latest.log"
fi
run_codex() {
  codex "${args[@]}" \
  -c 'model="subq-savant-1.4"' \
  -c 'model_provider="subq"' \
  -c "model_catalog_json=\"$tmp/savant-models.json\"" \
  -c 'model_providers.subq.name="SubQ"' \
  -c 'model_providers.subq.base_url="https://api.subq.ai/v1"' \
  -c 'model_providers.subq.env_key="SUBQ_API_KEY"' \
  -c 'model_providers.subq.wire_api="responses"' \
  -c 'shell_environment_policy.inherit="core"' \
  -c 'shell_environment_policy.exclude=["SUBQ_API_KEY","OPENAI_API_KEY","ANTHROPIC_API_KEY","GITHUB_TOKEN","GH_TOKEN"]' \
  "$prompt"
}
if [[ "${1:-}" == '--build' || "${1:-}" == '--design' || "${1:-}" == '--components' || "${1:-}" == '--studio' ]]; then
  run_codex | python3 -u scripts/savant-log.py | tee -a "$logfile"
else
  run_codex
fi
