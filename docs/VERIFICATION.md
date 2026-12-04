# Verification

The review and host verification ran on 4 December 2026.

## Passed

### Backend unit and acceptance-rule tests

```sh
PYTHONPATH=backend python3 -m unittest discover -s backend/tests -v
```

Result: 10 tests passed. Coverage includes owner isolation, publisher-owner job
visibility, cancel/auth, claim and review serialization, approval-time version
rechecks, idempotency-key binding, duplicate artifacts, multipart parsing,
private data/artifact modes, publisher token rotation/revocation without token
hash disclosure, signer pinning and owner-scoped release migration.

### Signed fixture and direct-store artifact flow

```sh
./scripts/build-fixtures.sh
PYTHONPATH=backend python3 scripts/backend_store_scenario.py
```

Result: v1, v2 and wrong-signer v2 APKs were rebuilt and `apksigner` verified
each. The direct store scenario passed real `aapt`/`apksigner` metadata
validation, idempotent submission, duplicate rejection, cross-owner review and
download isolation, wrong-signer rejection and a monotonic v2 release.

### Static and Android unit checks

```sh
python3 -m compileall -q backend scripts/backend_scenario.py scripts/backend_store_scenario.py
for script in scripts/*.sh; do bash -n "$script"; done
git diff --check
```

All passed. The Android manifest XML also parses. The complete Android `main`
and unit-test source sets compiled with cached Kotlin 2.4.21 and the Compose
compiler plugin against Android API 37.1. Five JUnit tests passed, including
download hash/package/size validation, signer-aware installed-app state and the
existing Discover filtering tests.

## Host verification

The host ran the checks requiring loopback networking after the sandboxed review.

```sh
./scripts/verify-backend.sh
./gradlew --no-watch-fs :app:assembleDebug :app:assembleRelease :fixture:assembleRelease :app:lintDebug :app:testDebugUnitTest
```

The HTTP acceptance scenario passed all 22 checks. Gradle built the storefront debug and unsigned release variants and the fixture release. Five Android unit tests passed. Debug lint reported zero errors and six warnings.

On a disposable API 34 Pixel 7 emulator, AgentShelf opened the install-source settings, requested Android install confirmation and launched Shelf Notes v1. After approval of v2, Library offered an update. Android displayed its update dialog and Shelf Notes v2 opened with a launch count of two, preserving the count from v1. The developer launcher also installed and opened the storefront, and the API continued serving requests after launch.

The [storefront](screenshots/discover-api34.png), [updated fixture](screenshots/fixture-updated-api34.png) and [wide offline catalog](screenshots/offline-wide-api34.png) screenshots are from the preceding build. Offline and wide layouts were last exercised on that build. Physical devices and TalkBack remain unverified.

## Outstanding product limits

- Publisher access to queued requests is governed by seeded local
  `publisher_owners` assignments; there is no owner-facing assignment API yet.
- Hosted authentication, TLS deployment and external publisher integration are
  documented rollout work, not implemented or tested integrations.
