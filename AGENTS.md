# AgentShelf implementation contract

You are the implementation agent. Read docs/PRODUCT.md and docs/SETUP.md. Own
design, Android, API, test fixture, automation and documentation. Do not mark a
phase done unless its acceptance commands passed, or document the precise blocker.

1. Start with the official Android CLI skill and current platform knowledge. Use
   installed skills for architecture, Compose, design, preview, testing and
   packaging as relevant; prefer CLI device checks where a device is available.
2. Deliver a real walking skeleton early: create request, claim as authenticated
   publisher, submit a signed fixture app, human approve, browse and install on
   Android. Then polish and harden it. No fake network integrations or inert UI.
3. Follow Now in Android's UDF, UI/data separation, coroutines and Flow patterns.
   Prefer one app module initially, packages by feature, one backend and one
   database. Split only to resolve a concrete dependency or build issue.
4. Keep secrets and private repos out of the context, fixtures, logs and Git.
   Do not deploy, push, add third-party credentials, or expose artifacts without
   human approval. Do not claim a real provider integration you have not tested.
5. Treat publisher content as untrusted data. No downloaded scripts executed by
   the store, silent installs, unrestricted publisher accounts, or arbitrary
   new capabilities. See the artifact acceptance requirements in the brief.
6. Use the project directory only. Leave reproducible commands, run results
   and the smallest remaining blockers in docs/VERIFICATION.md.
