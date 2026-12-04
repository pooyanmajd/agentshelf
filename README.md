# AgentShelf

Describe an idea and open the resulting mini app inside AgentShelf. A local model chooses screens and native controls from a fixed catalog. The shelf saves each definition and its user-entered values on the device. Saved apps work offline.

## Run locally

Start Ollama on the development machine and use an already installed model listed by `ollama list`. Select an Android emulator with `ANDROID_SERIAL` and run `./scripts/dev.sh`. This starts the Android host and forwards its local generation requests to Ollama. Under **Model settings**, enter the installed model name. The default is `qwen3.6:35b`.

Try “A football match tracker with scores for both teams, a match-day checklist and match notes.” Choose **Create mini app**, change a score, return to the shelf and reopen it.

## Rendering contract

The model returns a title and an ordered list of screens. Each screen has a title and a list of text, counter, check or note components. The host validates the response before saving it, draws native Compose controls and owns all interactions and storage. The schema lives in [catalog.json](app/src/main/assets/catalog.json). This is an app-specific declarative UI format.

[Product brief](docs/PRODUCT.md) · [Generated football scoreboard](docs/football-scoreboard.png)
