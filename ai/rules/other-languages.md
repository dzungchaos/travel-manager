# Apps in other languages (Python, Go, Rust, .NET, …)

Part of the rules in `AGENTS.md`. Read it before you write or change code in an app that is neither Java nor Node.

The pipeline builds and tests Java and Node apps itself. Every other app is checked by the
`pipeline-check.sh` in its folder: `pipeline/check-custom.sh` runs it in CI and in
`pipeline/check-all.sh`, in the app's folder, with the tools pinned in `mise.toml`.

- `pipeline-check.sh` builds the app and runs its formatter check, its linter and its tests, and
  exits non-zero when one of them fails. It enforces at least 80% line coverage for new apps, as
  the built-in checks do. Start from `templates/custom/pipeline-check.example.sh`.
- It is a human-owned rule file, like `ArchitectureTest.java`: you may create it for a new app, but a
  pull/merge request that changes it needs a human's approval label. Never loosen it (rule 5).
- The language itself is pinned in `mise.toml`, which is protected: ask the human to add it. Pin
  library versions and commit the lockfile (`uv.lock`, `go.sum`, `Cargo.lock`, …).
- Use the language's standard tools and layout, and what the app already uses. Verify every
  command, flag and library against the version this project pins (rule 2).
- Name the acceptance criterion in each test that proves it (`AC-3`), in the form the language's
  test runner allows: the test's name or a comment.
- Services: `GET /healthz` and `GET /readyz`, port 8080, as for the other apps.

What the pipeline still does for these apps: the lanes and the design-doc check, the secret scan,
Semgrep on the code, Trivy and Grype on the lockfiles, image builds and scans, deploys, and the
staging tests.
What it doesn't do: mutation testing, SonarQube, and the check of new dependencies (npm and Maven only). Say
so in the pull/merge request when a change adds a dependency: the human checks it.
