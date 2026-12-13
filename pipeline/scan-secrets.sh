#!/usr/bin/env bash
# Scans git history for committed secrets (gitleaks).
# Pull/merge requests: only the commits in the PR/MR. Otherwise: the whole history.
# Known, already-rotated findings can be listed in .gitleaksignore (see pipeline/baseline.sh).
. "$(dirname "$0")/lib.sh"

has gitleaks || missing_tool gitleaks

base=$(pr_merge_base)
if [ -n "$base" ]; then
  info "Scanning commits $base..HEAD for secrets"
  gitleaks git --redact --verbose --log-opts="$base..HEAD" .
else
  info "Scanning full git history for secrets"
  gitleaks git --redact --verbose .
fi
