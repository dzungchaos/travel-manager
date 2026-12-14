#!/usr/bin/env bash
# Runs every quality gate on this machine: the same scripts CI runs.
#   bash pipeline/check-all.sh
# PR-only checks compare your branch with origin/main (override: BASE_BRANCH=develop).
# Fast-lane change: PR_LABELS=fast-lane bash pipeline/check-all.sh
# Uses the tool versions in mise.toml (through mise), whatever else is on your PATH.
# Tools that are not installed are skipped with a warning; CI never skips.
# SonarQube runs only if SONAR_TOKEN is set. E2E, performance and DAST need a running system:
#   bash pipeline/test-e2e.sh http://localhost:8080   /   bash pipeline/test-performance.sh <url>
#   bash pipeline/scan-dast.sh <staging-url>
. "$(dirname "$0")/lib.sh"

export BASE_BRANCH="${BASE_BRANCH:-main}"
steps="check-design-docs check-api check-migrations check-quality-config check-java check-node check-mutation check-deps check-protected-paths check-fast-lane scan-secrets scan-sast scan-vulns scan-grype scan-sonar"
summary=""
failed=0

for step in $steps; do
  echo
  info "-------- $step"
  if bash "$PIPELINE_DIR/$step.sh"; then
    summary="$summary$(printf '  %-24s ok' "$step")"$'\n'
  else
    summary="$summary$(printf '  %-24s FAILED' "$step")"$'\n'
    failed=1
  fi
done

echo
info "Summary"
printf '%s' "$summary"
if [ "$failed" -ne 0 ]; then
  fail "Some checks failed. Fix them before opening a pull/merge request."
fi
info "All checks passed."
