#!/usr/bin/env bash
# Known vulnerabilities in dependencies (trivy reads pom.xml, Gradle and npm/pnpm/yarn lockfiles).
# Fails on HIGH or CRITICAL issues that have a fix. Accepted risks go in .trivyignore.
# --offline-scan: Trivy resolves pom.xml from the local Maven repository (~/.m2) instead of Maven
# Central, which rate-limits shared CI runners (HTTP 429 failed the whole scan). Dependencies missing
# from ~/.m2 are skipped here; scan-grype.sh --built still checks every built jar.
. "$(dirname "$0")/lib.sh"

has trivy || missing_tool trivy

info "Scanning dependencies for HIGH/CRITICAL vulnerabilities"
trivy fs \
  --scanners vuln \
  --offline-scan \
  --severity HIGH,CRITICAL \
  --ignore-unfixed \
  --skip-dirs '**/node_modules' \
  --exit-code 1 \
  .
