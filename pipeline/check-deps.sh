#!/usr/bin/env bash
# On pull/merge requests: checks that newly added npm packages and Maven artifacts (pom.xml,
# Gradle build files and version catalogs) exist and are established: a guard against
# hallucinated or typo-squatted names.
# Locally: BASE_BRANCH=main bash pipeline/check-deps.sh
. "$(dirname "$0")/lib.sh"

base=$(pr_merge_base)
if [ -z "$base" ]; then
  info "Not a pull/merge request (or base branch not found): nothing to compare. Skipping."
  exit 0
fi
has node || missing_tool node

export MIN_AGE_DAYS MIN_WEEKLY_DOWNLOADS
node "$PIPELINE_DIR/check-new-deps.mjs" "$base"
