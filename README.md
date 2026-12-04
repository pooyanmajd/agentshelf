# AgentShelf

AgentShelf turns a short brief into a small app made from native Android screens and controls. The local model returns a declarative definition, AgentShelf validates it, and Compose renders it inside the host. Saved mini apps and their values reopen offline.

[Welcome](docs/design/welcome.jpg) · [Shelf](docs/design/shelf.jpg) · [Dark settings](docs/design/settings-dark.jpg) · [All redesign checks](docs/VERIFICATION.md)

## Developer entry point

Start the local Ollama service if needed, select the emulator from `adb devices`, then run:

```bash
export ANDROID_SERIAL=emulator-5554
./scripts/dev.sh
```

The script connects the emulator to Ollama, builds AgentShelf, and opens the host.

On first launch, choose device credentials on a secured lock screen or continue as a local guest. The session, appearance, and Ollama model are managed under **Settings**. Saved mini apps and their values continue to use the legacy `mini-apps-v1` preferences keys.

For checks without installing:

```bash
./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest
```

The model name is configurable under **Model settings**. The initial value is `qwen3.6:35b`, matching the preceding prototype. For model generation, the app talks to `http://127.0.0.1:11434/api/chat` through the development reverse tunnel, and no model credentials live in the Android client.

## Product behavior

- Describe an idea and follow generation progress until the mini app opens.
- Retry a failure without losing the brief.
- Navigate one or more generated screens.
- Use native headings, lists, articles, fixtures, scores, stats, tables, timelines, progress, single-choice input, counters, checklists, editable notes, and bundled topic images.
- Edit a saved mini app with AI, review the proposed structure, then apply or discard it without changing the app before confirmation.
- Reopen per-app revision history, including the instruction that produced each revision, after a restart.
- Load sports or general headlines on demand from the two host-owned news source IDs, with saved headlines available offline.
- Schedule or cancel a local reminder from a mini app after granting Android notification permission.
- Keep values isolated per mini app and reopen them after the host process is killed. Checkbox, counter, note, progress and single-choice values follow exact matching controls across inserts, moves and removals.
- Open saved apps without a model connection.
- Read definitions and values saved by the preceding prototype under the `mini-apps-v1` preferences name.

Definitions are limited to 64 KB, 6 screens, 12 components per screen, and 72 components overall. Unknown fields and component types are rejected before storage. The JSON schema sent to Ollama lives in [catalog.json](app/src/main/assets/catalog.json).

Covers and inline images can use the bundled `stadium`, `botanical`, `newsroom`, `mountains`, `ocean`, `city`, `library`, `kitchen` and `space` sources. The image control can also generate an original vector poster with the selected local model. See the [studio guide](docs/STUDIO.md). AI editing requires the configured local Ollama model. A generated edit is validated and shown as a preview before it can be applied. Revision history is capped at 50 entries and is read-only. During an AI edit, validated origin references preserve values when a control is renamed or duplicate labels are reordered. Without an origin, only an exact unique match can preserve a value, so ambiguous controls start empty. Legacy positional values are migrated once and their indexed keys are erased in the same atomic write. A scheduled reminder is kept only when its reminder control remains at the same position with the same identity. Moved or removed reminders are cancelled rather than reassigned.

## Source layout

- `model/` contains the declarative mini-app types.
- `data/` owns strict validation, Ollama transport, curated news fetching and caching, local reminder scheduling, and SharedPreferences storage.
- `ui/AgentShelfViewModel.kt` owns generation and shelf state.
- `ui/AgentShelfApp.kt` renders the responsive shelf and mini-app host.
- `ui/theme/` contains the Compose theme.

See [docs/PRODUCT.md](docs/PRODUCT.md) for the product brief and [docs/VERIFICATION.md](docs/VERIFICATION.md) for observed test evidence and host verification.

## Run Savant

Run `./scripts/run-savant.sh --check` to check the local model catalog. Start a build with `./scripts/run-savant.sh --build`, then follow `tail -f .runs/latest.log` in another terminal. Each build gets its own timestamped progress log. Supply the SubQ credential through the environment or the hidden prompt. The launcher uses ordinary shell tools, an isolated Codex configuration and high reasoning effort for builds. [SubQ coding-agent guide](https://docs.subq.ai/cookbook/coding-agents/)
