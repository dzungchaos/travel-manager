#!/usr/bin/env bash
# Dynamic security scan (OWASP ZAP baseline) of a RUNNING environment: missing security headers,
# cookie flags, information leaks, and similar. Passive scan only: it doesn't attack the app.
#   scan-dast.sh <base-url>     STAGING ONLY. Never point it at production.
# Report: zap/zap-report.html. Fails on rules set to FAIL in .zap/rules.tsv; warnings don't fail.
. "$(dirname "$0")/lib.sh"

url=${1:-}
if [ -z "$url" ]; then
  info "No URL given (set STAGING_URL in CI): DAST skipped."
  exit 0
fi
mkdir -p zap
chmod 777 zap # the ZAP container runs as a non-root user
config=()
if [ -f .zap/rules.tsv ]; then
  cp .zap/rules.tsv zap/rules.tsv
  config=(-c rules.tsv)
fi
args=(-t "$url" -r zap-report.html -J zap-report.json ${config[@]+"${config[@]}"})

info "OWASP ZAP baseline scan of $url"
rc=0
if has zap-baseline.py; then
  # Already inside the ZAP image (GitLab job): ZAP reads and writes files in /zap/wrk.
  mkdir -p /zap/wrk
  cp zap/* /zap/wrk/ 2>/dev/null || true
  zap-baseline.py "${args[@]}" || rc=$?
  cp /zap/wrk/zap-report.* zap/ 2>/dev/null || true
elif has docker; then
  docker run --rm -v "$PWD/zap:/zap/wrk:rw" ghcr.io/zaproxy/zaproxy:stable zap-baseline.py "${args[@]}" || rc=$?
else
  missing_tool docker
fi

if [ "$rc" -ne 0 ] && [ ! -f zap/zap-report.html ]; then
  fail "ZAP could not complete the scan (exit $rc, no report). Is Docker running and is $url reachable?"
fi
case "$rc" in
  0) info "ZAP: no issues." ;;
  2) warn "ZAP found warnings: see zap/zap-report.html. Promote important rules to FAIL in .zap/rules.tsv." ;;
  1) fail "ZAP found issues set to FAIL: see zap/zap-report.html." ;;
  *) fail "ZAP could not complete the scan (exit $rc)." ;;
esac
