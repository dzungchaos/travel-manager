#!/usr/bin/env bash
# Lists the apps the pipeline will build, and what kind each one is.
#   bash pipeline/discover-apps.sh                  human-readable table
#   bash pipeline/discover-apps.sh --github-output  has_java/has_node/has_docker for GitHub Actions
. "$(dirname "$0")/lib.sh"

apps=$(app_list)
has_java=false has_node=false has_docker=false
rows=""

while read -r name path; do
  [ -n "$name" ] || continue
  kinds=""
  tool=$(java_tool "$path")
  if [ -n "$tool" ]; then kinds="$kinds java($tool)"; has_java=true; fi
  if [ -f "$path/package.json" ]; then kinds="$kinds node"; has_node=true; fi
  if [ -f "$path/Dockerfile" ]; then kinds="$kinds docker"; has_docker=true; fi
  rows="$rows$(printf '%-20s %-30s %s' "$name" "$path" "${kinds# }")"$'\n'
done <<<"$apps"

if [ "${1:-}" = "--github-output" ]; then
  {
    echo "has_java=$has_java"
    echo "has_node=$has_node"
    echo "has_docker=$has_docker"
  } >>"${GITHUB_OUTPUT:?}"
fi

if [ -z "$rows" ]; then
  info "No apps found. Add folders under apps/ or set APPS in pipeline.env."
else
  printf '%-20s %-30s %s\n' "APP" "PATH" "KINDS"
  printf '%s' "$rows"
fi
