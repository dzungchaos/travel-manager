#!/usr/bin/env bash
# Fast-lane guard. A pull/merge request with the FAST_LANE_LABEL skipped the design steps
# (AGENTS.md, "Choose the lane"), so it must stay small and low-risk:
#   - at most FAST_LANE_MAX_FILES changed files and FAST_LANE_MAX_LINES changed lines, not
#     counting tests and Markdown docs
#   - no API contracts, DB migrations, design docs, plans, ADRs, dependency manifests,
#     Dockerfiles, Kubernetes files, protected paths or human-owned rule files
#   - at least one changed test (the one that proves the fix), unless only docs changed
# Without the label there is nothing to check: the full workflow applies.
# Locally: PR_LABELS=fast-lane bash pipeline/check-fast-lane.sh
. "$(dirname "$0")/lib.sh"

case ",$(pr_labels)," in
  *",$FAST_LANE_LABEL,"*) ;;
  *)
    info "No '$FAST_LANE_LABEL' label: full workflow, nothing to check."
    exit 0
    ;;
esac

base=$(pr_merge_base)
if [ -z "$base" ]; then
  info "Not a pull/merge request: nothing to check."
  exit 0
fi

is_test() {
  case "$1" in
    src/test/* | */src/test/* | test/* | */test/* | tests/* | */tests/* | __tests__/* | */__tests__/* | e2e/*) return 0 ;;
    *.test.* | *.spec.* | *Test.java | *Tests.java | *IT.java) return 0 ;;
  esac
  return 1
}
is_doc() { case "$1" in *.md) return 0 ;; esac; return 1; }
needs_full_workflow() { # prints why a file can't go through the fast lane
  case "$1" in
    api/*) echo "API contract" ;;
    db/migration/* | */db/migration/*) echo "database migration" ;;
    docs/superpowers/specs/* | docs/superpowers/plans/* | docs/adr/*) echo "design doc, plan or ADR" ;;
    k8s/*) echo "Kubernetes manifest" ;;
    *)
      case "$(basename "$1")" in
        package.json | package-lock.json | npm-shrinkwrap.json | pnpm-lock.yaml | yarn.lock | \
          pom.xml | build.gradle | build.gradle.kts | settings.gradle | settings.gradle.kts | gradle.properties)
          echo "dependencies or build setup" ;;
        Dockerfile | Dockerfile.* | *.dockerfile) echo "container image" ;;
        *) path_matches "$1" "$PROTECTED_PATHS $HUMAN_REVIEWED_PATHS" && echo "protected path or human-owned rule file" ;;
      esac
      ;;
  esac
  return 0
}

files=0
lines=0
tests=0
code=0
problems=""
while IFS=$'\t' read -r added deleted file; do
  [ -n "$file" ] || continue
  why=$(needs_full_workflow "$file")
  if [ -n "$why" ]; then
    problems="$problems  ✗ $file: $why"$'\n'
    continue
  fi
  if is_test "$file"; then
    tests=$((tests + 1))
    continue
  fi
  is_doc "$file" && continue
  code=1
  files=$((files + 1))
  # Binary files show "-" in --numstat: count them as one line.
  case "$added" in '' | *[!0-9]*) added=1 ;; esac
  case "$deleted" in '' | *[!0-9]*) deleted=0 ;; esac
  lines=$((lines + added + deleted))
done < <(git diff --numstat --no-renames "$base" HEAD)

info "Fast lane: $files file(s) and $lines line(s) changed outside tests and docs (limits: $FAST_LANE_MAX_FILES files, $FAST_LANE_MAX_LINES lines); $tests test file(s) changed."
[ "$files" -le "$FAST_LANE_MAX_FILES" ] || problems="$problems  ✗ $files files changed (limit $FAST_LANE_MAX_FILES)"$'\n'
[ "$lines" -le "$FAST_LANE_MAX_LINES" ] || problems="$problems  ✗ $lines lines changed (limit $FAST_LANE_MAX_LINES)"$'\n'
if [ "$code" -eq 1 ] && [ "$tests" -eq 0 ]; then
  problems="$problems  ✗ no test changed: add the test that fails without this change"$'\n'
fi

if [ -n "$problems" ]; then
  printf '%s' "$problems"
  fail "This change doesn't fit the fast lane. Remove the '$FAST_LANE_LABEL' label and use the full workflow (design doc, design review, plan), or make the change smaller."
fi
info "Fits the fast lane."
