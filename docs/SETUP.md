# Developer setup

Install Java, Git, Python 3, Codex CLI, and the official
[Android CLI](https://developer.android.com/tools/agents/android-cli).
Install platform tools, API 36 for the fixture, API 37.1 for the storefront, and build tools 36.0.0 for fixture signing.

```sh
android --no-metrics init
android --no-metrics sdk install 'platforms;android-36' 'platforms;android-37.1' 'build-tools;36.0.0' platform-tools
android --no-metrics skills list
./scripts/setup-android-skills.sh
```

Read the matching files under skills/ when the CLI installs them there. Use the Android CLI to install the current relevant design, Compose and testing
skills when available. Do not commit installed skill packages or tool caches.

## Savant as builder

The launcher uses the Responses API configuration documented in the
[SubQ coding-agent guide](https://docs.subq.ai/cookbook/coding-agents/), with a
per-launch Codex config outside the repo and pinned `subq-savant-1.4`.
Use the rotated key from your password manager. The launcher takes a shell
environment value or prompts for it without echoing. Don't pass the value as a
command argument, paste it into chat, or add it to project configuration.

```sh
git switch -c savant/build
./scripts/run-savant.sh
```

For a noninteractive implementation review, including untracked source files, run `./scripts/run-savant.sh --review`. Savant can edit the checkout and run tests. Review and publish the resulting diff yourself.

To validate the local harness without using the network or a key:

```sh
./scripts/run-savant.sh --check
```

Use an isolated checkout without other repositories or credentials. Approve
needed dependency downloads and tool actions as they arise. Review the diff
before publishing. An agent can run tests and edit here; it is not authorized
to push, deploy, install arbitrary apps or act on unrelated repos. The local
harness does not supply GitHub credentials or give SubQ persistent GitHub access.
The provider receives the prompts and tool results chosen by the harness; only
use the public project and synthetic fixture data. Before depending on it,
verify the selected provider, API compatibility and a small read-only API call.
