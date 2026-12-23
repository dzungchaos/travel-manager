#!/usr/bin/env bash
# The check of an app in a language the pipeline has no built-in check for. Copy this file to the
# app's folder as pipeline-check.sh and replace the examples with the app's own commands.
# pipeline/check-custom.sh runs it in that folder, in CI and in check-all.sh, with the tools pinned
# in mise.toml (a human adds the language there).
#
# It must exit non-zero when the build, a lint rule or a test fails. Make it enforce what the
# built-in checks enforce for Java and Node apps: formatting and lint, tests with a line-coverage
# threshold (80%), and static analysis. A human approves every change to this file: never loosen
# it to make a build pass.
set -euo pipefail

# Examples (keep the line for your language):
#   Python (uv): uv sync --locked && uv run ruff check . && uv run ruff format --check . && uv run pytest --cov --cov-fail-under=80
#   Go:          test -z "$(gofmt -l .)" && go vet ./... && go test -cover ./...
#   Rust:        cargo fmt --check && cargo clippy -- -D warnings && cargo test
#   .NET:        dotnet format --verify-no-changes && dotnet test

echo "pipeline-check.sh: replace the examples with this app's build, lint and test commands." >&2
exit 1
