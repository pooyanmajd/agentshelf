# AgentShelf

A native Android store for apps built on demand by the agents you already use.
This repository is a working local implementation, not a shipped public store.
No real accounts, keys, user submissions, or publisher repositories are included.

## What is implemented

- Compose storefront with Discover, Create, Library and Review flows, offline
  cache, adaptive navigation, dark mode, previews and install result handling.
- Python `/v1` API with owner isolation, scoped/revocable publisher tokens,
  idempotent claims and submissions, private artifacts, signer pinning,
  monotonic versions, immutable releases and audit events.
- A signed Java fixture app with v1/v2 builds that preserves SharedPreferences
  across updates.
- Scripted HTTP and direct-store acceptance scenarios, backend tests, Android
  unit tests and least-privilege CI.

## Quick start

```sh
./scripts/dev.sh
```

That starts the local API and installs/launches the Android app when an
authorized device or emulator is connected. With no device it keeps the backend
running and prints the install command.

Build signed fixture APKs and exercise the artifact/review rules without a
network listener:

```sh
./scripts/build-fixtures.sh
PYTHONPATH=backend python3 scripts/backend_store_scenario.py
```

Full HTTP scenario:

```sh
./scripts/verify-backend.sh
```

## Tests

```sh
PYTHONPATH=backend python3 -m unittest discover -s backend/tests -v
./gradlew :app:assembleDebug :fixture:assembleRelease :app:lintDebug :app:testDebugUnitTest
```

## Documentation

- [Product and delivery brief](docs/PRODUCT.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Publisher API](docs/PUBLISHER_API.md)
- [UX review](docs/UX_REVIEW.md)
- [Hosted rollout path](docs/HOSTED_ROLLOUT.md)
- [Verification and known blockers](docs/VERIFICATION.md)
- [Developer setup](docs/SETUP.md)
