#!/usr/bin/env bash
# End-to-end tests (Playwright, in e2e/) against a running environment.
#   test-e2e.sh <base-url>        e.g. test-e2e.sh https://staging.example.com
# CI runs it after each staging deploy. Locally: bash pipeline/test-e2e.sh http://localhost:8080
. "$(dirname "$0")/lib.sh"

url=${1:-}
if [ -z "$url" ]; then
  info "No base URL given (set STAGING_URL in CI): end-to-end tests skipped."
  exit 0
fi
if [ ! -f e2e/package.json ]; then
  info "No e2e/ project: end-to-end tests skipped."
  exit 0
fi
has node || missing_tool node

cd e2e || exit 1
npm ci
if [ "$CI_PLATFORM" = local ]; then
  npx --no-install playwright install chromium
else
  npx --no-install playwright install --with-deps chromium
fi
info "Playwright: running end-to-end tests against $url"
BASE_URL="$url" npx --no-install playwright test
