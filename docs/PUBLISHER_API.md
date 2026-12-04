# Publisher API

The local API is versioned under `/v1`. All protected calls use
`Authorization: Bearer <token>`. Local development seeds these dummy tokens:

| Role | Token |
| --- | --- |
| Owner | `owner-dev-token` |
| Builder workspace owner | `builder-owner-dev-token` |
| Scoped publisher | `publisher-dev-token` |

These are local fixtures, not deployable credentials.

Queued jobs are visible to a publisher only for owners explicitly assigned in
the local `publisher_owners` table. The development seed assigns `publisher-1`
to both seeded owners. There is not yet an owner-facing API for changing those
assignments, so deployment requires a real assignment and authorization model.

## Agent flow

The local seed authorizes its fixture publisher for the two demo owners. Other owners must explicitly grant publisher access in the `publisher_owners` table. A claim-scoped token lists queued jobs for its authorized owners and its own in-progress work.

Start the backend and list available jobs:

```sh
./scripts/run-backend.sh --seed-dev
curl -s -H 'Authorization: Bearer publisher-dev-token' \
  http://127.0.0.1:8787/v1/publisher/jobs
```

Claim a request. Repeating the call by the same publisher is idempotent:

```sh
curl -s -X POST -H 'Authorization: Bearer publisher-dev-token' \
  http://127.0.0.1:8787/v1/requests/REQ_ID/claim
```

Submit a signed APK with a stable idempotency key:

```sh
curl -s -X POST \
  -H 'Authorization: Bearer publisher-dev-token' \
  -H 'Idempotency-Key: build-42' \
  -F 'releaseNotes=Fixes the note editor' \
  -F 'sha256=OPTIONAL_DECLARED_SHA256' \
  -F 'apk=@fixture/build/outputs/apk/release/fixture-release.apk' \
  http://127.0.0.1:8787/v1/requests/REQ_ID/submissions
```

The API derives package, label, version, permissions and signer from the APK. It
rejects unsigned, malformed, wrong-package, digest-mismatched, duplicate,
non-monotonic, or unexpected-signer artifacts.

## Owner review

```sh
curl -s -H 'Authorization: Bearer owner-dev-token' \
  http://127.0.0.1:8787/v1/reviews/pending

curl -s -X POST -H 'Authorization: Bearer owner-dev-token' \
  -H 'Content-Type: application/json' \
  -d '{"decision":"approve","feedback":"Signer and permissions verified"}' \
  http://127.0.0.1:8787/v1/submissions/SUB_ID/review
```

Decisions are `approve`, `reject`, or `needs_changes`. Approval creates an
immutable release and publishes it into that owner's catalog. There is no
publisher auto-approval path.

## Token rotation

A builder owner can mint a narrower token and revoke it without exposing the
owner password:

```sh
curl -s -X POST -H 'Authorization: Bearer builder-owner-dev-token' \
  -H 'Content-Type: application/json' -d '{"scope":"submit"}' \
  http://127.0.0.1:8787/v1/publishers/publisher-1/tokens

curl -s -X DELETE -H 'Authorization: Bearer builder-owner-dev-token' \
  http://127.0.0.1:8787/v1/publisher/tokens/TOKEN_ID
```

The raw token is returned once. The database stores only its SHA-256 hash.
