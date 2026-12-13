#!/usr/bin/env bash
# Static analysis for security bugs (semgrep, community rules, no account needed).
# With SAST_NEW_FINDINGS_ONLY=true (existing projects): PR/MR scans fail only on findings
# the change introduces; scans on main are report-only.
. "$(dirname "$0")/lib.sh"

has semgrep || missing_tool semgrep

args=(scan --config p/default --metrics=off)
base=$(pr_merge_base)

if [ "$SAST_NEW_FINDINGS_ONLY" = true ]; then
  if [ -n "$base" ]; then
    info "Semgrep: failing only on findings new since $base"
    semgrep "${args[@]}" --error --baseline-commit "$base"
  else
    info "Semgrep: full scan, report-only (SAST_NEW_FINDINGS_ONLY=true)"
    semgrep "${args[@]}"
  fi
else
  info "Semgrep: full scan, every finding fails"
  semgrep "${args[@]}" --error
fi
