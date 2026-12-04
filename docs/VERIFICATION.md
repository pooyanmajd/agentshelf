# Verification

Verified on 4 December 2026.

## Passed in this environment

- Kotlin 2.4.21 direct compilation of every Android source file succeeded with the Compose compiler plugin, JVM target 17, and cached AndroidX/Compose artifacts. This checks Kotlin and Compose APIs but does not replace AGP resource processing or packaging.
- 16 focused JUnit tests passed through a direct Kotlin/JUnit run:
  - football and unrelated non-sports definitions parse
  - malformed JSON is rejected
  - oversized definitions are rejected before JSON parsing
  - unsupported component types and unknown fields are rejected
  - screen-count and label-size limits are enforced
  - saved definitions reopen from the legacy `app.*` keys
  - legacy `state.app.*` values remain readable
  - values stay independent across mini apps
  - corrupt saved definitions are skipped instead of crashing the shelf
  - Ollama message content is extracted, while unreadable and empty responses fail cleanly

## Independent host checks

The host ran the checks requiring local sockets after Savant completed the implementation.

```sh
./gradlew --offline --no-watch-fs :app:assembleDebug :app:assembleRelease :app:testDebugUnitTest :app:lintDebug
```

Debug and release assembly passed, all 16 unit tests passed, and debug lint reported zero errors and three warnings.

On an API 34 Pixel 7 emulator, local Ollama generated Football Scoreboard with Match and Notes screens. The operator increased Home Goals to one, checked Ready, and entered “Great match”. All three values were saved. A separate idea generated Garden Watering Checklist with checks for tomatoes and basil and an editable journal.

After disconnecting Ollama and force-stopping AgentShelf, the football mini app reopened with its score and note intact. Attempting to generate a reading journal offline preserved the brief and offered Retry. The wide layout displayed the shelf beside the selected mini app. Physical-device behavior and TalkBack traversal remain unverified.

[Football mini app](football.png) · [Wide layout](wide.png)
