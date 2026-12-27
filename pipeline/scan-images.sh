#!/usr/bin/env bash
# Scans the pushed image of every app for CRITICAL vulnerabilities that have a fix. Every image is
# scanned, also after one has failed, so that one run shows all the findings.
#   scan-images.sh <commit-sha>
# Registry login: trivy reuses `docker login`, or TRIVY_USERNAME / TRIVY_PASSWORD.
. "$(dirname "$0")/lib.sh"

sha=${1:?usage: scan-images.sh <commit-sha>}
valid_sha "$sha" || fail "'$sha' is not a full commit SHA."
has trivy || missing_tool trivy

prefix=$(image_prefix)
apps=$(app_list)

failed=""
while read -r name path; do
  [ -n "$name" ] || continue
  [ -f "$path/Dockerfile" ] || continue
  info "Scanning $prefix/$name:$sha"
  trivy image --severity CRITICAL --ignore-unfixed --exit-code 1 "$prefix/$name:$sha" || failed="$failed $name"
done <<<"$apps"

[ -z "$failed" ] || fail "The image scan failed for:$failed. Trivy's output above says why. CRITICAL vulnerabilities that have a fix: update the base image or the dependency they name. An image that could not be found: images are built and pushed when a commit lands on the main branch, so check that run for this commit."
