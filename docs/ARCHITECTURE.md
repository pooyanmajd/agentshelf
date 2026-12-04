# Architecture

```mermaid
sequenceDiagram
    participant O as Owner (Compose app)
    participant A as AgentShelf API
    participant P as Publisher agent
    participant S as SQLite + private artifacts
    O->>A: Create request (owner token)
    P->>A: Claim request (scoped publisher token)
    P->>A: Submit signed APK + idempotency key
    A->>S: Validate package, signature, hash, versionCode
    A->>S: Store private artifact and submission
    O->>A: Review signer, permissions, digest and notes
    O->>A: Approve
    A->>S: Pin signer and create immutable release
    O->>A: Browse catalog / download artifact
    O->>O: PackageInstaller consent and result
```

## Boundaries

- `app` is the Android owner client. Compose screens collect immutable state from
  screen-specific ViewModels. `HttpAgentShelfRepository` is the single
  catalog/request/review source, backed by `LocalCache` for offline reads.
- `fixture` is a disposable signed Android app used to prove install, update and
  data preservation. Its launch count lives in SharedPreferences.
- `backend` is a dependency-free Python HTTP API over SQLite. Artifacts live
  outside the repository tree in `backend/data/artifacts` with owner-only
  permissions and are served only after authenticated owner authorization.
- APK validation uses Android SDK `aapt` and `apksigner` in a subprocess. The
  server never executes publisher code.

## Trust decisions

- Owner and publisher bearer tokens are hashed at rest. Publisher tokens are
  scoped and revocable.
- A request is visible only to its owner. A release artifact is downloadable only
  by that owner.
- The first approved release pins the package signer. Later releases must keep
  that signer and increase `versionCode`.
- Approval is an owner action. Publisher tokens cannot call review endpoints.
- Android's PackageInstaller displays the OS confirmation. The receiver reports
  the actual status; a download alone is never treated as an install.
