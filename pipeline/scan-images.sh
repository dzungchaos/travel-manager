#!/usr/bin/env bash
# Scans the pushed image of every app for CRITICAL vulnerabilities that have a fix.
#   scan-images.sh <commit-sha>
# Registry login: trivy reuses `docker login`, or TRIVY_USERNAME / TRIVY_PASSWORD.
. "$(dirname "$0")/lib.sh"

sha=${1:?usage: scan-images.sh <commit-sha>}
valid_sha "$sha" || fail "'$sha' is not a full commit SHA."
has trivy || missing_tool trivy

prefix=$(image_prefix)
apps=$(app_list)

while read -r name path; do
  [ -n "$name" ] || continue
  [ -f "$path/Dockerfile" ] || continue
  info "Scanning $prefix/$name:$sha"
  trivy image --severity CRITICAL --ignore-unfixed --exit-code 1 "$prefix/$name:$sha"
done <<<"$apps"
