#!/usr/bin/env bash
# Adds this pipeline to an EXISTING repository without overwriting anything.
# Run it from this starter folder:
#
#   bash pipeline/adopt.sh /path/to/existing-repo [--platform=github|gitlab|both]
#
# - Files that already exist in the target are never overwritten: the starter's version is
#   saved next to them as <file>.pipeline-new for you (or your AI) to merge.
# - Stages the starter's executable files (the git hook) as executable in git, which git on
#   Windows doesn't do by itself.
# - Detects your apps and writes them to pipeline.env, the project's settings (review it!), and
#   to .github/dependabot.yml, so Dependabot proposes their version updates.
# - Switches to "existing project" mode: only NEW findings fail the build, missing quality
#   tooling is a warning, and mutation testing starts off (turn it on per module when ready).
# - Records existing secrets/vulnerabilities as a baseline if the scanners are installed.
# - Says what is left to do by hand: apps that nothing checks, Java apps without a build wrapper,
#   the packages of a Node workspace, a linter that would now also read the pipeline's files.
set -euo pipefail

src="$(cd "$(dirname "$0")/.." && pwd)"
dst_arg=${1:?usage: adopt.sh /path/to/existing-repo [--platform=github|gitlab|both]}
platform=""
for arg in "${@:2}"; do
  case "$arg" in
    --platform=*) platform=${arg#*=} ;;
    *) echo "Unknown option: $arg"; exit 2 ;;
  esac
done

dst="$(cd "$dst_arg" && pwd)"
[ "$src" != "$dst" ] || { echo "Target must be a different folder than this starter."; exit 1; }
git -C "$dst" rev-parse --git-dir >/dev/null 2>&1 || { echo "$dst is not a git repository."; exit 1; }

if [ -z "$platform" ]; then
  remote=$(git -C "$dst" remote get-url origin 2>/dev/null || true)
  case "$remote" in
    *github.com*) platform=github ;;
    *gitlab*) platform=gitlab ;;
    *) platform=both ;;
  esac
fi
echo "Adopting the pipeline into $dst (platform: $platform)"

# Detect apps: every folder (up to 3 levels deep) with a build file: Java and Node, which the
# pipeline checks itself, and the usual files of other languages, whose apps are checked by their
# own pipeline-check.sh. A Java project inside another Java project is a module of it, not a
# separate app, and the same goes for the other languages and for the packages of a Node workspace.
# Test suites (e2e/) and the starter's own folders are not apps.
is_java_dir() { [ -f "$dst/$1/pom.xml" ] || [ -f "$dst/$1/build.gradle" ] || [ -f "$dst/$1/build.gradle.kts" ]; }
under() { # is $1 inside folder $2 ?
  [ "$1" != "$2" ] && { [ "$2" = "." ] || case "$1/" in "$2"/*) true ;; *) false ;; esac; }
}
# A Node workspace (npm, yarn or pnpm) has one lockfile, at its root. A package below it without a
# lockfile of its own can't be installed, so not checked, as an app: check-node.sh needs one.
is_workspace_root() {
  [ -f "$dst/$1/package.json" ] || return 1
  grep -Eq '"workspaces"[[:space:]]*:' "$dst/$1/package.json" || grep -qs '^packages:' "$dst/$1/pnpm-workspace.yaml"
}
has_lockfile() {
  local f
  for f in package-lock.json npm-shrinkwrap.json pnpm-lock.yaml yarn.lock; do
    [ ! -f "$dst/$1/$f" ] || return 0
  done
  return 1
}
apps=""
java_dirs=""
other_dirs=""
unchecked=""
workspaces=""
members=""
while IFS= read -r dir; do
  if is_java_dir "$dir"; then
    module=0
    for j in $java_dirs; do under "$dir" "$j" && module=1; done
    [ "$module" -eq 1 ] && continue
    java_dirs="$java_dirs $dir"
  elif [ -f "$dst/$dir/package.json" ]; then
    module=0
    for j in $workspaces; do under "$dir" "$j" && module=1; done
    if [ "$module" -eq 1 ] && ! has_lockfile "$dir"; then
      members="$members $dir"
      continue
    fi
  else
    module=0
    for j in $other_dirs; do under "$dir" "$j" && module=1; done
    [ "$module" -eq 1 ] && continue
    other_dirs="$other_dirs $dir"
    [ -f "$dst/$dir/pipeline-check.sh" ] || unchecked="$unchecked $dir"
  fi
  if is_workspace_root "$dir"; then workspaces="$workspaces $dir"; fi
  if [ "$dir" = "." ]; then base=$(basename "$dst"); else base=$(basename "$dir"); fi
  name=$(printf '%s' "$base" | tr '[:upper:]' '[:lower:]' | sed -e 's/[^a-z0-9-]/-/g' -e 's/^-*//' | cut -c1-40)
  apps="$apps $name=$dir"
done < <(find "$dst" -maxdepth 3 \( -name node_modules -o -name target -o -name build -o -name dist -o -name .git \
  -o -path "$dst/e2e" -o -path "$dst/perf" -o -path "$dst/templates" \) -prune -o \
  \( -name pom.xml -o -name build.gradle -o -name build.gradle.kts -o -name package.json \
  -o -name pipeline-check.sh -o -name pyproject.toml -o -name requirements.txt -o -name go.mod \
  -o -name Cargo.toml -o -name Gemfile -o -name composer.json -o -name '*.csproj' \
  -o -name platformio.ini \) -print |
  sed -e "s|^$dst/||" -e 's|^[^/]*$|.|' -e 's|/[^/]*$||' | sort -u)
apps=${apps# }

# Starter files filled in for this project: copy_file copies these instead.
custom=$(mktemp -d)
trap 'rm -rf "$custom"' EXIT
# dependabot.yml: the starter's commented-out entries assume apps/*. Below the pipeline's block,
# list the apps' folders instead, one entry per kind (Dependabot's package ecosystem).
has_kind() { # <ecosystem> <app folder>
  case "$1" in
    npm) [ -f "$dst/$2/package.json" ] ;;
    maven) [ -f "$dst/$2/pom.xml" ] ;;
    gradle) [ -f "$dst/$2/build.gradle" ] || [ -f "$dst/$2/build.gradle.kts" ] ;;
    docker) [ -f "$dst/$2/Dockerfile" ] ;;
    uv) [ -f "$dst/$2/uv.lock" ] ;;
    pip) [ ! -f "$dst/$2/uv.lock" ] && { [ -f "$dst/$2/pyproject.toml" ] || [ -f "$dst/$2/requirements.txt" ]; } ;;
    gomod) [ -f "$dst/$2/go.mod" ] ;;
    cargo) [ -f "$dst/$2/Cargo.toml" ] ;;
    bundler) [ -f "$dst/$2/Gemfile" ] ;;
    composer) [ -f "$dst/$2/composer.json" ] ;;
    nuget) ls "$dst/$2"/*.csproj >/dev/null 2>&1 ;;
  esac
}
if [ -n "$apps" ]; then
  dependabot="$custom/.github/dependabot.yml"
  mkdir -p "$custom/.github"
  sed '/ai-pipeline:end/q' "$src/.github/dependabot.yml" >"$dependabot"
  cat >>"$dependabot" <<'EOF'

  # This project's apps, found by pipeline/adopt.sh. When you add an app, add its folder to
  # the entry for its kind, or add an entry like these. Each entry's minor and patch updates
  # come in one pull request; a major update gets its own.
EOF
  for kind in npm maven gradle docker uv pip gomod cargo bundler composer nuget; do
    dirs=""
    for app in $apps; do
      dir=${app#*=}
      if has_kind "$kind" "$dir"; then
        if [ "$dir" = . ]; then dir=/; else dir=/$dir; fi
        dirs="$dirs      - $dir"$'\n'
      fi
    done
    [ -n "$dirs" ] || continue
    cat >>"$dependabot" <<EOF
  - package-ecosystem: $kind
    directories:
$dirs    schedule:
      interval: weekly
    cooldown:
      default-days: 14
    groups:
      minor-and-patch:
        patterns:
          - "*"
        update-types:
          - "minor"
          - "patch"
EOF
  done
fi

conflicts=""
copied=0
had_settings=0
[ ! -e "$dst/pipeline.env" ] || had_settings=1
# The starter's executable files, as git records them (Git Bash can't tell from the disk).
executables=$'\n'$(git -C "$src" ls-files -s 2>/dev/null | awk -F '\t' '/^100755 / { print $2 }' || true)$'\n'
staged=""
copy_file() { # relative path
  local rel=$1 from="$src/$1" to="$dst/$1"
  [ ! -e "$custom/$1" ] || from="$custom/$1"
  mkdir -p "$(dirname "$to")"
  if [ ! -e "$to" ]; then
    cp "$from" "$to"
    copied=$((copied + 1))
  elif ! cmp -s "$from" "$to"; then
    cp "$from" "$to.pipeline-new"
    conflicts="$conflicts  $rel  ->  $rel.pipeline-new"$'\n'
    return 0
  fi
  keep_executable "$rel"
}
# The target's copy of an executable file (e.g. the git hook, which git skips otherwise) is
# executable in git too: git on Windows (core.filemode=false) would commit it without the mode.
keep_executable() { # relative path
  case "$executables" in *$'\n'"$1"$'\n'*) ;; *) return 0 ;; esac
  [ "$(git -C "$dst" ls-files -s -- "$1" | cut -c1-6)" != 100755 ] || return 0
  chmod +x "$dst/$1"
  git -C "$dst" add --chmod=+x -- "$1"
  staged="$staged  $1"$'\n'
}
copy_tree() { # relative directory
  local f
  while IFS= read -r f; do copy_file "${f#"$src"/}"; done < <(find "$src/$1" -type f)
}

for f in AGENTS.md CLAUDE.md mise.toml .semgrepignore .gitattributes .aider.conf.yml \
  .gemini/settings.json .claude/settings.json .githooks/pre-commit docs/briefs/TEMPLATE.md docs/discovery/TEMPLATE.md .zap/README.md \
  docs/superpowers/specs/TEMPLATE.md docs/superpowers/specs/TEMPLATE-middle.md docs/adr/TEMPLATE.md docs/adr/README.md docs/debt/TEMPLATE.md docs/debt/README.md api/README.md .spectral.yaml .squawk.toml \
  pipeline.env; do
  copy_file "$f"
done
for d in .claude/agents ai pipeline templates; do copy_tree "$d"; done
# AGENTS.md wants an entry per feature in the root CHANGELOG.md. A project's own is never touched,
# and there is nothing to merge into it.
if [ ! -e "$dst/CHANGELOG.md" ]; then
  sed 's/^- Project created from the AI pipeline starter\.$/- The AI development pipeline was added to this project./' \
    "$src/CHANGELOG.md" >"$custom/CHANGELOG.md"
  copy_file CHANGELOG.md
fi
[ -d "$dst/e2e" ] || copy_tree e2e
[ -d "$dst/perf" ] || copy_tree perf

if [ "$platform" = github ] || [ "$platform" = both ]; then
  copy_tree .github
fi
if [ "$platform" = gitlab ] || [ "$platform" = both ]; then
  copy_file .gitlab-ci.yml
  copy_tree .gitlab
fi

if [ -d "$dst/k8s" ]; then
  echo "Note: $dst/k8s already exists, so the starter's k8s/ was not copied. Adapt pipeline/deploy.sh or keep your own deployment."
else
  copy_tree k8s
fi

# .gitignore: append the lines that are missing
touch "$dst/.gitignore"
added_ignores=0
while IFS= read -r line; do
  [ -n "$line" ] || continue
  case "$line" in \#*) continue ;; esac
  if ! grep -qxF "$line" "$dst/.gitignore"; then
    [ "$added_ignores" -eq 0 ] && printf '\n# Added by ai-pipeline adopt.sh\n' >>"$dst/.gitignore"
    echo "$line" >>"$dst/.gitignore"
    added_ignores=$((added_ignores + 1))
  fi
done <"$src/.gitignore"

# Project settings: the detected apps, and existing-project mode.
if [ "$had_settings" -eq 0 ]; then
  cat >>"$dst/pipeline.env" <<EOF

# Written by pipeline/adopt.sh: this project's apps, and "existing project" mode (only new
# findings fail, missing quality tooling is a warning, mutation testing off until you turn it on).
APPS="\${APPS:-$apps}"
NODE_MISSING_SCRIPT="\${NODE_MISSING_SCRIPT:-warn}"
SAST_NEW_FINDINGS_ONLY="\${SAST_NEW_FINDINGS_ONLY:-true}"
QUALITY_CONFIG_MISSING="\${QUALITY_CONFIG_MISSING:-warn}"
MUTATION_TESTING="\${MUTATION_TESTING:-false}"
EOF
fi

echo
echo "Copied $copied file(s); appended $added_ignores line(s) to .gitignore."
echo "Detected apps (edit APPS in pipeline.env if this is wrong):"
for a in $apps; do echo "  $a"; done
[ -n "$apps" ] || echo "  (none found: set APPS in pipeline.env)"
[ "$had_settings" -eq 0 ] || echo "pipeline.env already existed, so it wasn't changed: check that APPS lists these apps."
if [ -n "$unchecked" ]; then
  echo "The pipeline builds and tests Java and Node apps itself. These apps have no built-in check:"
  for d in $unchecked; do echo "  $d"; done
  echo "Give each one a pipeline-check.sh that builds, lints and tests it (copy"
  echo "templates/custom/pipeline-check.example.sh), and pin its language in mise.toml. Until then"
  echo "pipeline/check-quality-config.sh warns that nothing checks them."
fi
if [ -n "$members" ]; then
  echo "These packages belong to a workspace, so they are not apps: the workspace's root installs them, and"
  echo "the scripts in the root's package.json have to check them."
  for d in $members; do
    note=""
    [ ! -f "$dst/$d/Dockerfile" ] || note=" (its Dockerfile isn't built: the pipeline builds images for the apps in APPS)"
    echo "  $d$note"
  done
  echo "If the workspace doesn't list one of them, nothing checks it: give it a lockfile and add it to APPS."
fi
no_wrapper=""
for d in $java_dirs; do
  if [ -f "$dst/$d/pom.xml" ]; then
    wrapper=mvnw command="mvn wrapper:wrapper"
  else
    wrapper=gradlew command="gradle wrapper"
  fi
  [ -f "$dst/$d/$wrapper" ] || no_wrapper="$no_wrapper  $d: run '$command' there"$'\n'
done
if [ -n "$no_wrapper" ]; then
  echo "pipeline/check-java.sh builds with the project's own wrapper, which these apps don't have. Commit it"
  echo "in the pull/merge request that adds the pipeline, or before it:"
  printf '%s' "$no_wrapper"
fi
if [ -f "$dst/package.json" ]; then
  echo "The app at the repository root: a linter that runs on the whole folder (eslint ., biome check .)"
  echo "now also finds the pipeline's scripts, and a formatter (prettier --check .) all of its files. In"
  echo "the script in package.json name your own folders, or leave out what the pipeline added, such as"
  echo "pipeline/, templates/, e2e/ and perf/ (on GitLab also .mise/ and .npm/: CI puts them in the project)."
fi
if [ -n "$apps" ] && [ "$platform" != gitlab ]; then
  echo "Dependabot updates them: .github/dependabot.yml lists their folders below the pipeline's block."
fi
if [ -n "$staged" ]; then
  echo "Staged in git as executable, as in the starter:"
  printf '%s' "$staged"
fi
if [ -n "$conflicts" ]; then
  echo
  echo "These files already existed. Merge the starter's version by hand (or ask your AI), then delete the .pipeline-new file:"
  printf '%s' "$conflicts"
fi

echo
if command -v gitleaks >/dev/null && command -v trivy >/dev/null && command -v grype >/dev/null && command -v jq >/dev/null; then
  echo "Recording existing secrets and vulnerabilities as a baseline..."
  bash "$dst/pipeline/baseline.sh" || echo "Baseline failed: run 'bash pipeline/baseline.sh' in the target later."
else
  echo "Scanners not installed yet: after bootstrap, run 'bash pipeline/baseline.sh' in the target."
fi

java_step=""
n=4
if [ -n "$java_dirs" ]; then
  java_step="  4. Build the Java apps, then record what is in their jars (CI scans those too):
     bash pipeline/check-java.sh, then bash pipeline/baseline.sh, also if it ran just now.
"
  n=5
fi
cat <<EOF

Next steps in $dst:
  1. Run pipeline/bootstrap.sh (or bootstrap.ps1 on Windows).
  2. Fill in the project section of AGENTS.md: architecture, modules, build commands.
     Tip: in Claude Code, run /init and ask it to merge the result into AGENTS.md.
  3. Review APPS in pipeline.env yourself, then run: bash pipeline/discover-apps.sh
     AI agents may not edit it. Claude Code blocks them from the moment .claude/settings.json is in
     the project, also in the session that ran this script.
$java_step  $n. Run: bash pipeline/check-all.sh
  $((n + 1)). Commit on a branch (protected files need: PIPELINE_ALLOW_PROTECTED=1 git commit ...),
     open a pull/merge request, and add the '${APPROVAL_LABEL:-infra-approved}' label.
EOF
