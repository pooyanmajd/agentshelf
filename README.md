# AgentShelf

Describe a task. AgentShelf generates a mini app from its own native screens and controls, opens it inside the Android host, and saves it for later.

## Build handoff

Start with [the product brief](docs/PRODUCT.md) and [the implementation instructions](AGENTS.md). This branch begins with the Android build scaffold. Savant owns the implementation and tests.

Run `./scripts/run-savant.sh --check` to check the model catalog locally. Run `./scripts/run-savant.sh --build` to start the builder. Follow `tail -f .runs/latest.log` from this directory for timestamped progress. The launcher reads the SubQ key from the environment or a hidden terminal prompt.

The launcher uses the [SubQ coding-agent guide](https://docs.subq.ai/cookbook/coding-agents/) with a per-run Codex configuration, the Responses endpoint and ordinary shell tools. The build run requests high reasoning effort. Ollama supplies the separate model used by the Android app during local development.
