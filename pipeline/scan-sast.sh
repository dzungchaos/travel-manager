#!/usr/bin/env bash
# Static analysis for security bugs (semgrep, community rules, no account needed).
# With SAST_NEW_FINDINGS_ONLY=true (existing projects): PR/MR scans fail only on findings
# the change introduces; scans on main are report-only.
. "$(dirname "$0")/lib.sh"

has semgrep || missing_tool semgrep

# Semgrep installs on native Windows but crashes there (exit code 2). On a developer's machine that
# is a skipped scan, like a missing tool: CI runs it. Findings are exit code 1 and always count.
run_semgrep() {
  local rc=0
  semgrep "$@" || rc=$?
  if [ "$rc" -eq 2 ] && [ "$CI_PLATFORM" = local ]; then
    case "$(uname -s)" in
      MINGW* | MSYS* | CYGWIN*)
        warn "Semgrep crashed (exit code 2), as it does on native Windows: skipping this scan. CI runs it."
        return 0
        ;;
    esac
  fi
  return "$rc"
}

args=(scan --config p/default --metrics=off)
base=$(pr_merge_base)

if [ "$SAST_NEW_FINDINGS_ONLY" = true ]; then
  if [ -n "$base" ]; then
    info "Semgrep: failing only on findings new since $base"
    run_semgrep "${args[@]}" --error --baseline-commit "$base"
  else
    info "Semgrep: full scan, report-only (SAST_NEW_FINDINGS_ONLY=true)"
    run_semgrep "${args[@]}"
  fi
else
  info "Semgrep: full scan, every finding fails"
  run_semgrep "${args[@]}" --error
fi
