"""Summarize Codex JSONL events for a live, line-buffered build log."""
import datetime
import json
import os
import sys

def emit(message):
    stamp = datetime.datetime.now().astimezone().isoformat(timespec="seconds")
    key = os.environ.get("SUBQ_API_KEY")
    if key:
        message = message.replace(key, "[redacted]")
    print(f"{stamp}  {message}", flush=True)

emit("Savant build started")
for line in sys.stdin:
    try:
        event = json.loads(line)
    except ValueError:
        continue
    kind = event.get("type")
    item = event.get("item", {})
    if item.get("type") == "command_execution":
        cmd = item.get("command", "").splitlines()
        if kind == "item.started" and cmd:
            emit("Running " + cmd[0][:200])
        elif kind == "item.completed":
            emit(f"Command finished (exit {item.get('exit_code')})")
    elif item.get("type") == "agent_message" and kind == "item.completed":
        emit(item.get("text", "").strip())
    elif item.get("type") == "file_change" and kind == "item.completed":
        emit("Edited " + ", ".join(c.get("path", "") for c in item.get("changes", [])))
    elif kind in {"error", "turn.failed", "turn.completed"}:
        emit(json.dumps(event, ensure_ascii=False))
