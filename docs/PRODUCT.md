# AgentShelf: the store for apps your agents build

## Product outcome

A user asks for an Android app in AgentShelf. A frontier coding agent they
control (Claude, Codex, or another tool) claims the job through a documented
publisher API, builds a real Android app and submits a signed release. The user
reviews the release, publishes it into their catalog, and can install or update
it through Android. Prove this end to end with a small, working fixture app,
not just a screen demo. A public source repository is not a public app catalog:
user requests, reviews and unpublished builds must be private by default.

## Experience and visual direction

- **Discover:** an editorial hero, clearly labeled app cards, categories, search,
  filters and release details. Use real fixture data, not mock-only UI.
- **Create:** a short natural-language brief with an optional category, followed
  by a request timeline: queued, claimed, submitted, needs changes, approved,
  released or failed. Show evidence the publisher supplied; make retry and
  cancellation explicit.
- **Library:** installed and available apps, version and update state, launch or
  install actions, release notes, and recoverable errors. Show Android's actual
  install outcome when observable; never claim success from a download alone.
- **Review:** show publisher identity, version, package, declared permissions,
  signer and changes from the previous accepted release. Approval publishes;
  rejection returns actionable feedback. No silent installs.
- Create a distinct visual identity: deep ink text, warm paper surfaces,
  restrained cobalt accents, readable type and strong hierarchy. Use a small
  reusable token set and Compose Material 3; add coherent dark mode, edge-to-edge
  handling, useful motion, non-color status cues, accessibility semantics and
  large-text adaptation. Validate on small phone and wider layouts. Include
  previews, screenshots and a brief UX review.

## Architecture and publishing

- Kotlin, Compose Material 3, screen-specific ViewModels, immutable UI state and
  unidirectional events. Local catalog/request cache, repository interfaces where
  meaningful, single source of truth and lifecycle-aware Flow collection. Treat
  Now in Android as a pattern reference, not a module-count target.
- One small API and data store, versioned contracts and minimal dependency
  injection. Local dev gets an isolated, reproducible stack and seeded owners
  and publishers. Define a hosted rollout path without deploying it.
- Implement owner authentication and per-owner authorization. Use scoped,
  revocable publisher tokens, idempotent job claims/submissions, immutable
  approved versions, and audit events. Document the curl/CLI publisher flow.
  An agent can participate without handing it a user password, GitHub PAT or
  unrelated repository access. A publisher never auto-approves its own release.
- Validate APK size, hash, signed package metadata, expected signer and
  monotonically increasing versionCode. Pin signer identity on the first
  explicitly approved release. Reject unsigned, wrong-package, digest-mismatched
  or unexpected-signer updates. Use isolated artifact processing; do not execute
  publisher APKs on the server. Use Android PackageInstaller with OS user consent,
  surface result codes and failures, and use targeted package visibility.
  Document any sideload permission and distribution-channel restrictions; don't
  claim Google Play review or automatic installation.
- Demo with two versions of one signed fixture app. Release assets must not
  be publicly readable before approval; a published public source repo does not
  override catalog ACLs. Use only a disposable fixture signer in tests.

## Acceptance gates

1. One documented local setup starts the backend and Android app. A scripted
   scenario exercises request → scoped claim → signed artifact upload → owner
   review/approval → catalog/download. It verifies cross-owner restrictions,
   duplicate submissions and wrong-signer/hash rejection.
2. Real device/emulator: install the approved fixture with system confirmation,
   launch it, publish v2, update without uninstalling, and verify app data stays.
   Capture install results, screenshot the storefront, and test offline and
   failure states. If no runtime/device is available, report the gate unverified.
3. Build, lint and unit tests pass. Exercise API and Android UI happy/error
   paths and include launch, empty, populated, loading and error previews.
   Add CI with least privilege, dummy test credentials, no release automation,
   and no repo secrets available to untrusted pull requests.
4. Leave a concise architecture diagram or sequence, exact commands, screenshots
   and a list of any unverified assumptions. Don't stop after writing a plan.
