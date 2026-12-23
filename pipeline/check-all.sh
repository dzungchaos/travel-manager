#!/usr/bin/env bash
# Runs every quality gate on this machine: the same scripts CI runs.
#   bash pipeline/check-all.sh
#   bash pipeline/check-all.sh --quiet   one line per check; the full output of each goes to
#                                        .pipeline-logs/<check>.log (for AI agents: it keeps
#                                        thousands of build and scanner lines out of their context)
# PR-only checks compare your branch with origin/main (override: BASE_BRANCH=develop).
# Fast-lane or middle-lane change: PR_LABELS=fast-lane (or middle-lane) bash pipeline/check-all.sh
# Uses the tool versions in mise.toml (through mise), whatever else is on your PATH.
# Tools that are not installed are skipped with a warning; CI never skips.
# SonarQube runs only if SONAR_TOKEN is set. E2E, performance and DAST need a running system:
#   bash pipeline/test-e2e.sh http://localhost:8080   /   bash pipeline/test-performance.sh <url>
#   bash pipeline/scan-dast.sh <staging-url>
. "$(dirname "$0")/lib.sh"

quiet=0
for arg in "$@"; do
  case "$arg" in
    --quiet) quiet=1 ;;
    -h | --help) sed -n '2,13p' "$0"; exit 0 ;;
    *) fail "Unknown option '$arg'. Usage: check-all.sh [--quiet]" ;;
  esac
done

export BASE_BRANCH="${BASE_BRANCH:-main}"
steps="check-design-docs check-api check-migrations check-quality-config check-java check-node check-custom check-mutation check-deps check-protected-paths check-lane scan-secrets scan-sast scan-vulns scan-grype scan-sonar"
summary=""
failed=0

# --quiet: what a failed check shows of its log, and how the warnings of lib.sh's warn() look
# there (a skipped tool or a missing quality setup must stay visible).
log_dir=.pipeline-logs
tail_lines=40
esc=$(printf '\033')
warning_mark="${esc}[1;33mWARNING:${esc}[0m"
plain() { sed "s/${esc}\[[0-9;]*m//g"; } # without colour codes

if [ "$quiet" -eq 1 ]; then
  mkdir -p "$log_dir"
  rm -f "$log_dir"/*.log # the checks' logs of the last run; a saved review (ai-review.sh) stays
  info "Running ${steps// /, }"
fi

for step in $steps; do
  if [ "$quiet" -eq 1 ]; then
    log="$log_dir/$step.log"
    if bash "$PIPELINE_DIR/$step.sh" >"$log" 2>&1; then
      printf '  %-24s ok\n' "$step"
      grep -F -- "$warning_mark" "$log" | plain | sed 's/^/      /' || true
    else
      failed=1
      printf '  %-24s FAILED: the last %s lines of %s:\n' "$step" "$tail_lines" "$log"
      tail -n "$tail_lines" "$log" | plain | sed 's/^/      | /'
    fi
    continue
  fi
  echo
  info "-------- $step"
  if bash "$PIPELINE_DIR/$step.sh"; then
    summary="$summary$(printf '  %-24s ok' "$step")"$'\n'
  else
    summary="$summary$(printf '  %-24s FAILED' "$step")"$'\n'
    failed=1
  fi
done

if [ "$quiet" -eq 0 ]; then
  echo
  info "Summary"
  printf '%s' "$summary"
fi
if [ "$failed" -ne 0 ]; then
  if [ "$quiet" -eq 1 ]; then
    fail "Some checks failed. Their full output is in $log_dir/<check>.log. Fix them before opening a pull/merge request."
  fi
  fail "Some checks failed. Fix them before opening a pull/merge request."
fi
info "All checks passed."
