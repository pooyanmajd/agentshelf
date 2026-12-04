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

## UI redesign pass

Verified on 4 December 2026 in the agent workspace.

- Kotlin 2.4.21 direct compilation with the Compose compiler plugin succeeded for all 13 Android source files, JVM target 17, using the exact dependency versions recorded by the preceding build.
- 20 focused JUnit tests passed. The four new shell-store tests cover default state, guest/device session persistence, appearance persistence, sign-out without losing appearance, and unknown stored values. Existing generator, validator, and legacy storage regressions remain green.
- All Android resource and manifest XML files passed `xmllint --noout`.
- `git diff --check` passed.

### Independent redesign checks

Debug and release builds passed. All 20 Gradle unit tests passed, and debug lint reported zero errors and three warnings.

On a disposable API 34 Pixel 7 emulator, the welcome page offered guest access with no screen lock configured. With a test PIN configured, Android presented its system credential challenge. Successful authentication opened the shelf. Settings displayed the device session. Dark appearance and the session survived a cold launch. Sign-out returned to welcome, where guest entry reopened the local shelf.

The Create screen generated Football Match Tracker through local Ollama. Its reader opened with editable Match Setup, Live Score and Match Notes pages. The shelf also opened on the wider layout. Create and Settings were navigable at 135% font scale with system animations disabled. Physical-device frame pacing and TalkBack traversal remain unmeasured.

[Welcome](design/welcome.jpg) · [Shelf](design/shelf.jpg) · [Create](design/create.jpg) · [Reader](design/reader.jpg) · [Dark settings](design/settings-dark.jpg) · [Wide shelf](design/wide.jpg)
