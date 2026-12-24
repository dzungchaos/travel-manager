#!/usr/bin/env bash
# Lists the apps the pipeline will build, and what kind each one is.
#   bash pipeline/discover-apps.sh                  human-readable table
#   bash pipeline/discover-apps.sh --github-output  has_java/has_node/has_custom/has_docker for GitHub Actions
# On a pull/merge request the has_* outputs cover only the apps the change touches (selected_apps
# in lib.sh), so the jobs of the other kinds don't start; the table marks the apps left out.
# Kinds: java (pom.xml or build.gradle), node (package.json), custom (pipeline-check.sh: an app in
# any other language, checked by its own script), docker (Dockerfile). An app can be several.
. "$(dirname "$0")/lib.sh"

apps=$(app_list)
selected=$(selected_apps 2>/dev/null)
is_selected() { printf '%s\n' "$selected" | grep -q "^$1 "; }
has_java=false has_node=false has_custom=false has_docker=false
rows=""

while read -r name path; do
  [ -n "$name" ] || continue
  kinds=""
  tool=$(java_tool "$path")
  if [ -n "$tool" ]; then kinds="$kinds java($tool)"; fi
  if [ -f "$path/package.json" ]; then kinds="$kinds node"; fi
  if [ -f "$path/pipeline-check.sh" ]; then kinds="$kinds custom"; fi
  if [ -f "$path/Dockerfile" ]; then kinds="$kinds docker"; has_docker=true; fi
  if is_selected "$name"; then
    case "$kinds" in *java*) has_java=true ;; esac
    case "$kinds" in *node*) has_node=true ;; esac
    case "$kinds" in *custom*) has_custom=true ;; esac
  else
    kinds="$kinds (not changed: not checked in this run)"
  fi
  rows="$rows$(printf '%-20s %-30s %s' "$name" "$path" "${kinds# }")"$'\n'
done <<<"$apps"

if [ "${1:-}" = "--github-output" ]; then
  {
    echo "has_java=$has_java"
    echo "has_node=$has_node"
    echo "has_custom=$has_custom"
    echo "has_docker=$has_docker"
  } >>"${GITHUB_OUTPUT:?}"
fi

if [ -z "$rows" ]; then
  info "No apps found. Add folders under apps/ or set APPS in pipeline.env."
else
  printf '%-20s %-30s %s\n' "APP" "PATH" "KINDS"
  printf '%s' "$rows"
fi
