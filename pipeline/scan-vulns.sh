#!/usr/bin/env bash
# Known vulnerabilities in dependencies (trivy reads pom.xml, Gradle and npm/pnpm/yarn lockfiles).
# Fails on HIGH or CRITICAL issues that have a fix. Accepted risks go in .trivyignore.
# --offline-scan: Trivy resolves pom.xml from the local Maven repository (~/.m2) instead of Maven
# Central, which rate-limits shared CI runners (HTTP 429 failed the whole scan). Dependencies missing
# from ~/.m2 are skipped, and Trivy still passes.
#   scan-vulns.sh           the whole repository
#   scan-vulns.sh --maven   the Maven apps; run it after check-java.sh, whose build has just put all
#                           their dependencies in the local repository. In CI an empty one fails.
. "$(dirname "$0")/lib.sh"

has trivy || missing_tool trivy

if [ "${1:-}" = --maven ]; then
  apps=$(selected_apps)
  paths=()
  while read -r name path; do
    [ -n "$name" ] || continue
    [ "$(java_tool "$path")" != maven ] || paths+=("$path")
  done <<<"$apps"
  if [ "${#paths[@]}" -eq 0 ]; then
    info "No Maven apps to scan."
    exit 0
  fi

  # Maven takes another repository folder from MAVEN_OPTS (GitLab CI); Trivy only from a settings.xml.
  repo="$HOME/.m2/repository"
  read -r -a opts <<<"${MAVEN_OPTS:-}"
  for opt in ${opts[@]+"${opts[@]}"}; do
    case "$opt" in -Dmaven.repo.local=*) repo=${opt#*=} ;; esac
  done
  if [ "$repo" != "$HOME/.m2/repository" ]; then
    maven_home=$(mktemp -d)
    trap 'rm -rf "$maven_home"' EXIT
    mkdir "$maven_home/conf"
    echo "<settings><localRepository>$repo</localRepository></settings>" >"$maven_home/conf/settings.xml"
    export MAVEN_HOME="$maven_home"
  fi

  if [ -z "$(find "$repo" -name '*.pom' -print -quit 2>/dev/null)" ]; then
    empty="The Maven repository $repo is empty, so Trivy can't see the Maven apps' dependencies. Run pipeline/check-java.sh first; if the build uses another folder, name it in MAVEN_OPTS (-Dmaven.repo.local=<folder>)."
    if [ "$CI_PLATFORM" = local ]; then warn "$empty"; else fail "$empty"; fi
  fi

  rc=0
  for path in "${paths[@]}"; do
    info "Trivy: scanning $path's Maven dependencies for HIGH/CRITICAL vulnerabilities"
    trivy fs --scanners vuln --offline-scan --severity HIGH,CRITICAL --ignore-unfixed \
      --skip-dirs '**/node_modules' --exit-code 1 "$path" || rc=1
  done
  exit "$rc"
fi

info "Scanning dependencies for HIGH/CRITICAL vulnerabilities"
trivy fs \
  --scanners vuln \
  --offline-scan \
  --severity HIGH,CRITICAL \
  --ignore-unfixed \
  --skip-dirs '**/node_modules' \
  --exit-code 1 \
  .
