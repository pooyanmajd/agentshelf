# AgentShelf

AgentShelf turns a short brief into a small app made from native Android screens and controls. The local model returns a declarative definition, AgentShelf validates it, and Compose renders it inside the host. Saved mini apps and their values reopen offline.

## Developer entry point

The Android app is the product. Use an emulator and the existing local Ollama service while developing:

```bash
ollama serve
adb reverse tcp:11434 tcp:11434
./scripts/dev.sh
```

`./scripts/dev.sh` builds the debug APK, installs it on the selected emulator, and launches `com.agentshelf.app/.MainActivity`. Select an emulator first when more than one is available:

```bash
export ANDROID_SERIAL=emulator-5554
```

For checks without installing:

```bash
./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest
```

The model name is configurable under **Model settings**. The initial value is `qwen3.6:35b`, matching the preceding prototype. The app talks only to `http://127.0.0.1:11434/api/chat` through the development reverse tunnel, and no model credentials live in the Android client.

## Product behavior

- Describe an idea and follow generation progress until the mini app opens.
- Retry a failure without losing the brief.
- Navigate one or more generated screens.
- Use native text, score counters, checklists, and editable notes.
- Keep values isolated per mini app and reopen them after the host process is killed.
- Open saved apps without a model connection.
- Read definitions and values saved by the preceding prototype under the `mini-apps-v1` preferences name.

Definitions are limited to 64 KB, 6 screens, 12 components per screen, and 72 components overall. Unknown fields and component types are rejected before storage. The JSON schema sent to Ollama lives in [catalog.json](app/src/main/assets/catalog.json).

## Source layout

- `model/` contains the declarative mini-app types.
- `data/` owns strict validation, Ollama transport, and SharedPreferences storage.
- `ui/AgentShelfViewModel.kt` owns generation and shelf state.
- `ui/AgentShelfApp.kt` renders the responsive shelf and mini-app host.
- `ui/theme/` contains the Compose theme.

See [docs/PRODUCT.md](docs/PRODUCT.md) for the product brief and [docs/VERIFICATION.md](docs/VERIFICATION.md) for observed test evidence and host verification.

## Run Savant

Run `./scripts/run-savant.sh --check` to check the local model catalog. Start a build with `./scripts/run-savant.sh --build`, then follow `tail -f .runs/latest.log` in another terminal. Each build gets its own timestamped progress log. Supply the SubQ credential through the environment or the hidden prompt. The launcher uses ordinary shell tools, an isolated Codex configuration and high reasoning effort for builds. [SubQ coding-agent guide](https://docs.subq.ai/cookbook/coding-agents/)
