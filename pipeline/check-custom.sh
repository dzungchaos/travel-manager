#!/usr/bin/env bash
# Runs the own check of every app that has one (or of one app: check-custom.sh <app-name>).
# The pipeline builds and tests Java and Node apps itself. An app in another language (Python, Go,
# Rust, .NET, ...) has a pipeline-check.sh in its folder instead: it builds the app, runs its lint
# and its tests, and exits non-zero when one of them fails (start from
# templates/custom/pipeline-check.example.sh). It runs in the app's folder, with the tools pinned in
# mise.toml. A Java or Node app may have one too, for checks on top of the built-in ones.
# pipeline-check.sh is a human-owned rule file (HUMAN_REVIEWED_PATHS): a change to it needs a human's label.
. "$(dirname "$0")/lib.sh"

only=${1:-}
if [ -n "$only" ]; then apps=$(app_list); else apps=$(selected_apps); fi
count=0

while read -r name path; do
  [ -n "$name" ] || continue
  if [ -n "$only" ] && [ "$name" != "$only" ]; then continue; fi
  [ -f "$path/pipeline-check.sh" ] || continue
  count=$((count + 1))
  info "App '$name' in $path: pipeline-check.sh"
  (cd "$path" && bash pipeline-check.sh) || fail "$name: pipeline-check.sh failed."
done <<<"$apps"

[ "$count" -gt 0 ] || info "No apps with a pipeline-check.sh to check."
