# Hosted rollout path

This repository does not include a deployment. A production rollout would keep
the same `/v1` contract and Android trust boundary while replacing local-only
pieces:

1. Put the API behind TLS and an authenticated reverse proxy. Replace seeded
   bearer tokens with OIDC-backed owner sessions and short-lived, scoped
   publisher tokens.
2. Migrate SQLite to a transactional relational database with per-owner row
   authorization. Keep audit events append-only.
3. Move APK objects to private encrypted storage with short-lived,
   owner-authorized download URLs. Run APK validation in an isolated worker that
   never executes publisher code.
4. Pin signer identity in durable approval records. Require a second owner
   action for signer rotation and retain every immutable release.
5. Point the Android client at the hosted API with certificate validation and
   remove cleartext traffic. Keep PackageInstaller confirmation and result codes.
6. Choose a distribution channel. Direct APK installation requires the user to
   grant install permission and confirm each session. Google Play distribution
   would add that store's review and update rules; this project does not claim
   either review or automatic installation.

No hosted environment, credentials, deployment automation, or release pipeline
is included.
