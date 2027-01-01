#!/usr/bin/env bash
# Shared helpers for the pipeline scripts. Source it; don't run it.
# Works with bash 3.2+ (macOS default), Linux, Git Bash on Windows, GitHub Actions and GitLab CI.
set -euo pipefail

PIPELINE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$PIPELINE_DIR/.." && pwd)"
cd "$REPO_ROOT"

# shellcheck source=pipeline/config.env
. "$PIPELINE_DIR/config.env"

if [ -n "${GITHUB_ACTIONS:-}" ]; then
  CI_PLATFORM=github
elif [ -n "${GITLAB_CI:-}" ]; then
  CI_PLATFORM=gitlab
else
  CI_PLATFORM=local
fi
export CI_PLATFORM

info() { printf '\033[1;34m==>\033[0m %s\n' "$*"; }
warn() {
  if [ "$CI_PLATFORM" = github ]; then echo "::warning::$*"; else printf '\033[1;33mWARNING:\033[0m %s\n' "$*"; fi
}
fail() {
  if [ "$CI_PLATFORM" = github ]; then echo "::error::$*"; else printf '\033[1;31mERROR:\033[0m %s\n' "$*" >&2; fi
  exit 1
}
has() { command -v "$1" >/dev/null 2>&1; }

# A missing optional tool: skip locally, fail in CI (CI must always run every gate).
missing_tool() {
  if [ "$CI_PLATFORM" = local ]; then
    warn "$1 is not installed: skipping. Run pipeline/bootstrap.sh (or .ps1) to install it."
    exit 0
  fi
  fail "$1 is not installed on this runner."
}

# Locally, run with the tool versions pinned in mise.toml, whatever else is on PATH. Otherwise a
# system-wide Node or JDK can win: on Windows the system PATH comes before mise's shims, and even
# `mise exec` keeps whatever comes before the shims in front. MISE_ACTIVATE_AGGRESSIVE puts mise's
# tools first; `mise env` also sets JAVA_HOME, which the Maven and Gradle wrappers use. Once per run
# (the scripts call each other). CI sets its tools up in the workflow; the git hook runs no tools.
if [ "$CI_PLATFORM" = local ] && [ -z "${PIPELINE_TOOLS_PINNED:-}" ] && [ -f mise.toml ]; then
  if has mise; then
    pinned_env=$(MISE_ACTIVATE_AGGRESSIVE=1 mise env -s bash) ||
      fail "mise couldn't load mise.toml (see its error above). Run 'mise trust' and 'mise install' in $REPO_ROOT."
    eval "$pinned_env"
    unset pinned_env
  else
    warn "mise is not installed, so the checks use the tools on your PATH, which may not be the versions in mise.toml. Run pipeline/bootstrap.sh (or .ps1)."
  fi
  export PIPELINE_TOOLS_PINNED=1
fi

valid_name() { printf '%s' "$1" | grep -Eq '^[a-z0-9][a-z0-9-]{0,40}$'; }
lower() { printf '%s' "$1" | tr '[:upper:]' '[:lower:]'; }

# Prints one "name path" line per app (see APPS in pipeline/config.env).
app_list() {
  local pair name path dir
  if [ -n "${APPS:-}" ]; then
    for pair in $APPS; do
      name=${pair%%=*}
      path=${pair#*=}
      valid_name "$name" || fail "Invalid app name '$name' in pipeline.env (lowercase, digits, dashes)."
      [ -d "$path" ] || fail "App '$name': folder '$path' does not exist."
      echo "$name $path"
    done
  else
    for dir in apps/*/; do
      [ -d "$dir" ] || continue
      name=$(basename "$dir")
      valid_name "$name" || fail "Invalid app folder 'apps/$name' (lowercase, digits, dashes)."
      echo "$name ${dir%/}"
    done
  fi
}

java_tool() {
  if [ -f "$1/pom.xml" ]; then
    echo maven
  elif [ -f "$1/build.gradle" ] || [ -f "$1/build.gradle.kts" ]; then
    echo gradle
  fi
  return 0
}
# Where a Java app's build puts its jars; empty for any other app.
java_out() {
  case "$(java_tool "$1")" in
    maven) echo "$1/target" ;;
    gradle) echo "$1/build/libs" ;;
  esac
  return 0
}

# Target branch of the current pull/merge request; empty when not in one.
# Locally, set BASE_BRANCH=main to compare against a branch.
pr_base_branch() {
  case "$CI_PLATFORM" in
    github)
      if [ "${GITHUB_EVENT_NAME:-}" = pull_request ]; then echo "${GITHUB_BASE_REF:-}"; fi
      ;;
    gitlab) echo "${CI_MERGE_REQUEST_TARGET_BRANCH_NAME:-}" ;;
    local) echo "${BASE_BRANCH:-}" ;;
  esac
  return 0
}

# Commit where the current branch left its PR/MR target; empty when not in a PR/MR.
pr_merge_base() {
  local branch
  branch=$(pr_base_branch)
  [ -n "$branch" ] || return 0
  if ! git rev-parse --verify -q "origin/$branch" >/dev/null; then
    git fetch -q origin "$branch:refs/remotes/origin/$branch" 2>/dev/null || true
  fi
  if git rev-parse --verify -q "origin/$branch" >/dev/null; then
    git merge-base "origin/$branch" HEAD 2>/dev/null || true
  fi
  return 0
}

# Labels on the current PR/MR, comma-separated. Locally, set PR_LABELS to try a check with labels.
pr_labels() {
  case "$CI_PLATFORM" in
    github) echo "${PR_LABELS:-}" ;; # set by the workflow
    gitlab) echo "${CI_MERGE_REQUEST_LABELS:-}" ;;
    local) echo "${PR_LABELS:-}" ;;
  esac
  return 0
}

# What happens after a label is added or removed, for a failure that a label can settle. GitHub runs
# the checks again by itself (ci.yml: labeled, unlabeled). GitLab doesn't, and a retried job keeps
# the labels its pipeline started with.
label_note() {
  case "$CI_PLATFORM" in
    github) echo " The checks run again by themselves when a label changes." ;;
    gitlab) echo " After changing a label, start a new pipeline for the merge request (its Pipelines tab, 'Run pipeline'): GitLab gives a pipeline the labels it started with, so retrying this job changes nothing." ;;
  esac
  return 0
}

image_prefix() {
  if [ -n "${IMAGE_PREFIX:-}" ]; then
    echo "$IMAGE_PREFIX"
  elif [ "$CI_PLATFORM" = github ]; then
    echo "ghcr.io/$(lower "${GITHUB_REPOSITORY:?}")"
  elif [ "$CI_PLATFORM" = gitlab ]; then
    echo "${CI_REGISTRY_IMAGE:?}"
  else
    echo "local/$(lower "$(basename "$REPO_ROOT")")"
  fi
}

valid_sha() { printf '%s' "$1" | grep -Eq '^[0-9a-f]{40}$'; }

# path_matches <file> <space-separated patterns>: "dir/" = folder prefix, "**/name" = file with
# that name anywhere, anything else = exact path. (read -a avoids shell globbing of the patterns.)
path_matches() {
  local file=$1 p name patterns
  read -r -a patterns <<<"$2"
  for p in ${patterns[@]+"${patterns[@]}"}; do
    case "$p" in
      '**/'*)
        name=${p#'**/'}
        case "$file" in "$name" | */"$name") return 0 ;; esac
        ;;
      */) case "$file" in "$p"*) return 0 ;; esac ;;
      *) [ "$file" = "$p" ] && return 0 ;;
    esac
  done
  return 1
}

# The apps this run builds and tests, as "name path" lines like app_list. On a pull/merge request
# (or locally with BASE_BRANCH set) these are the apps the change touches, unless
# CHANGED_APPS_ONLY is false. Every app is built when the change touches a file outside the app
# folders that can affect a build (the pipeline, CI files, tool versions, API contracts, anything
# in CHANGED_APPS_SHARED_PATHS), and on every other run, such as a push to the main branch.
# An app at the repo root holds every file, so it is built on every change. That says nothing about
# the other apps: a file outside their folders counts as shared, also when it is the root app's own.
selected_apps() {
  local apps base file name path hit all="" touched=" " skipped=""
  apps=$(app_list)
  base=""
  if [ "${CHANGED_APPS_ONLY:-true}" = true ] && [ -n "$apps" ]; then base=$(pr_merge_base); fi
  if [ -z "$base" ]; then
    [ -z "$apps" ] || printf '%s\n' "$apps"
    return 0
  fi
  while IFS= read -r file; do
    [ -n "$file" ] || continue
    if path_matches "$file" "${CHANGED_APPS_SHARED_PATHS:-}"; then all=$file; break; fi
    hit=""
    while read -r name path; do
      [ -n "$name" ] || continue
      case "$path" in
        .) touched="$touched$name " ;;
        *) case "$file" in "$path"/*) touched="$touched$name " hit=1 ;; esac ;;
      esac
    done <<<"$apps"
    [ -z "$hit" ] || continue
    # Files that no app's build or tests read.
    case "$file" in docs/* | ai/* | e2e/* | perf/* | k8s/* | *.md) ;; *) all=$file; break ;; esac
  done < <(git diff --name-only --no-renames "$base" HEAD)
  if [ -n "$all" ]; then
    info "This change touches $all, which can affect every app: all apps are checked." >&2
    printf '%s\n' "$apps"
    return 0
  fi
  while read -r name path; do
    [ -n "$name" ] || continue
    case "$touched" in
      *" $name "*) echo "$name $path" ;;
      *) skipped="$skipped $name" ;;
    esac
  done <<<"$apps"
  [ -z "$skipped" ] || info "Not changed here, so not checked in this run (CHANGED_APPS_ONLY):$skipped" >&2
  return 0
}

# section_body <file> <section name>: the text of that "## " section of a Markdown file, without
# <!-- comments --> and blank lines.
section_body() {
  awk -v want="$2" '
    {
      start_in_comment = c; line = $0; out = ""
      while (line != "") {
        if (c) { i = index(line, "-->"); if (!i) break; line = substr(line, i + 3); c = 0 }
        else { i = index(line, "<!--"); if (!i) { out = out line; break }
               out = out substr(line, 1, i - 1); line = substr(line, i + 4); c = 1 }
      }
      if (!start_in_comment && $0 ~ /^## /) { f = (tolower(substr($0, 4)) ~ "^ *" tolower(want)); next }
      if (f) print out
    }' "$1" | grep -v '^[[:space:]]*$' || true
}

# Installs a Node app's dependencies from its lockfile (run inside the app folder).
# Sets NODE_PM to npm, pnpm or yarn.
node_install() {
  if [ -f pnpm-lock.yaml ]; then
    NODE_PM=pnpm
    if ! has pnpm && has corepack; then corepack enable >/dev/null 2>&1 || true; fi
    has pnpm || fail "pnpm is required by $(pwd) but not installed. Add it to mise.toml."
    pnpm install --frozen-lockfile
  elif [ -f yarn.lock ]; then
    NODE_PM=yarn
    if ! has yarn && has corepack; then corepack enable >/dev/null 2>&1 || true; fi
    has yarn || fail "yarn is required by $(pwd) but not installed. Add it to mise.toml."
    yarn install --immutable 2>/dev/null || yarn install --frozen-lockfile
  elif [ -f package-lock.json ]; then
    NODE_PM=npm
    npm ci
  else
    fail "$(pwd) has no lockfile. Commit package-lock.json (or pnpm-lock.yaml / yarn.lock)."
  fi
}

# Runs a binary installed in the app's node_modules with the app's package manager.
node_bin() {
  case "$NODE_PM" in
    npm) npx --no-install "$@" ;;
    pnpm) pnpm exec "$@" ;;
    yarn) yarn "$@" ;;
  esac
}

# Reports a missing quality setup: fails (new projects) or warns (existing projects).
quality_gap() {
  if [ "${QUALITY_CONFIG_MISSING:-fail}" = warn ]; then warn "$*"; else fail "$*"; fi
}
