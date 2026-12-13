#!/usr/bin/env bash
# Performance check (k6) against a running environment, with the targets in perf/thresholds.json.
#   test-performance.sh <base-url>     CI runs it after each staging deploy.
# k6 exits with an error when a threshold (error rate, p95, p99 latency) is missed.
. "$(dirname "$0")/lib.sh"

url=${1:-}
if [ -z "$url" ]; then
  info "No base URL given (set STAGING_URL in CI): performance tests skipped."
  exit 0
fi
scripts=$(ls perf/*.js 2>/dev/null || true)
if [ -z "$scripts" ]; then
  info "No k6 scripts in perf/: skipped."
  exit 0
fi
has k6 || missing_tool k6
export K6_NO_USAGE_REPORT=true

for script in $scripts; do
  info "k6: $script against $url"
  k6 run -e BASE_URL="$url" "$script"
done
