#!/usr/bin/env bash
# Updates this project to a newer release of the AI pipeline, without overwriting what the
# project owns (pipeline/ownership.txt says how each file is treated). Start on a clean working tree.
#
#   bash pipeline/update.sh                  update to the latest release
#   bash pipeline/update.sh --to v3.1.0      update to that release
#   bash pipeline/update.sh --from <repo>    take releases from another clone or URL than PIPELINE_REPO
#   bash pipeline/update.sh --open-request   in CI: commit the update on a branch, open a pull/merge request
#
# Without --open-request the update is staged for you to review (git diff --cached) and commit.
# Files this project changed are merged; where the changes clash, the project's file is kept and
# the new version saved next to it as <file>.pipeline-new.
#
# Projects adopted from the v2 starter don't have this script yet. Run it from a clone of the
# pipeline repository, with the project's folder:
#   bash /path/to/ai-dev-pipeline/template/pipeline/update.sh /path/to/project
#
# A private pipeline repository needs PIPELINE_REPO_TOKEN in CI (locally your own git login works).
# See README, "Pipeline updates".
# shellcheck disable=SC2016 # "${...}" in single quotes is written to pipeline.env as is
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
to="" from="" open_request="" project="" apply=""
while [ $# -gt 0 ]; do
  case "$1" in
    --to) to=${2:?--to needs a version}; shift 2 ;;
    --from) from=${2:?--from needs a repository}; shift 2 ;;
    --open-request) open_request=1; shift ;;
    # Internal: a release's own update.sh applying that release. Older releases call it like this,
    # so keep it stable: --apply <work dir> <current tag> <new tag> <project dir>
    --apply) apply=1 work=$2 old=$3 new=$4 project=$5; shift 5 ;;
    -*) echo "Unknown option: $1" >&2; exit 2 ;;
    *) project=$1; shift ;;
  esac
done
project=$(cd "${project:-$here/..}" && pwd)
if [ -n "$from" ] && [ -d "$from" ]; then from=$(cd "$from" && pwd); fi
# shellcheck source=pipeline/lib.sh
. "$here/lib.sh"

# Runs git with a user name and token for HTTPS, without putting the token in a URL or on the
# command line. Without a token, git uses its usual credentials.
git_auth() {
  local user=$1 token=$2
  shift 2
  if [ -z "$token" ]; then
    git "$@"
    return
  fi
  GIT_AUTH_USER=$user GIT_AUTH_TOKEN=$token git -c credential.helper= \
    -c 'credential.helper=!f() { if [ "$1" = get ]; then printf "username=%s\npassword=%s\n" "$GIT_AUTH_USER" "$GIT_AUTH_TOKEN"; fi; }; f' "$@"
}
src() { git -C "$work/source" "$@"; }
# Releases from v3.0.0 on keep the project's files in template/; the v2 starter had them at the root.
prefix() { if src cat-file -e "$1:template" 2>/dev/null; then echo template/; fi; }

# ---------------------------------------------------------------------------
# Step 1, run by the project's update.sh: fetch the release, then hand over to that release's own
# update.sh, so a newer release can update projects in ways an older script doesn't know about.
fetch() {
  local source=${from:-$PIPELINE_REPO} current top
  has git || fail "git is not installed."
  has node || fail "node is not installed: run pipeline/bootstrap.sh (or .ps1)."
  top=$(git -C "$project" rev-parse --show-toplevel 2>/dev/null || true)
  if [ -z "$top" ] || [ "$(cd "$top" && pwd)" != "$project" ]; then
    fail "$project is not the root of a git repository."
  fi
  [ -z "$(git -C "$project" status --porcelain --untracked-files=no)" ] ||
    fail "$project has uncommitted changes: commit or stash them first."
  if [ -n "$open_request" ]; then request_target; fi

  work=$(mktemp -d)
  trap 'rm -rf "$work"' EXIT
  info "Fetching the pipeline from $source"
  git_auth "${PIPELINE_REPO_USER:-x-access-token}" "${PIPELINE_REPO_TOKEN:-}" \
    clone --quiet --no-checkout "$source" "$work/source" ||
    fail "Couldn't fetch $source. If it's private, CI needs PIPELINE_REPO_TOKEN (README, \"Pipeline updates\")."
  if [ -z "$to" ]; then
    to=$(src tag -l 'v*' --sort=-v:refname | grep -E '^v[0-9]+\.[0-9]+\.[0-9]+$' | sed -n 1p || true)
    [ -n "$to" ] || fail "$source has no releases (tags vX.Y.Z)."
  fi
  to=v${to#v}
  current=""
  if [ -f "$project/pipeline/VERSION" ]; then current=$(tr -d ' \r\n' <"$project/pipeline/VERSION"); fi
  old=v${current:-2.0.0} # projects adopted from the v2 starter have no pipeline/VERSION
  for tag in "$old" "$to"; do
    src rev-parse -q --verify "refs/tags/$tag" >/dev/null || fail "$source has no release $tag."
  done
  if [ "$old" = "$to" ]; then
    info "Already on $to."
    exit 0
  fi
  [ "$(src tag -l --sort=-v:refname "$old" "$to" | sed -n 1p)" = "$to" ] ||
    fail "$to is older than this project's pipeline ($old)."

  mkdir "$work/new"
  top=$(prefix "$to")
  src archive --format=tar "$to:${top%/}" | tar -xf - -C "$work/new"
  [ "v$(tr -d ' \r\n' <"$work/new/pipeline/VERSION")" = "$to" ] ||
    fail "Release $to says '$(cat "$work/new/pipeline/VERSION")' in pipeline/VERSION."
  trap - EXIT
  if [ -n "$open_request" ]; then
    exec bash "$work/new/pipeline/update.sh" --apply "$work" "$old" "$to" "$project" --open-request
  fi
  exec bash "$work/new/pipeline/update.sh" --apply "$work" "$old" "$to" "$project"
}

# ---------------------------------------------------------------------------
# Step 2, run by the new release's update.sh: update the project's files.
blob() { src rev-parse -q --verify "$1:$2" 2>/dev/null || true; } # <tag> <path> → blob id, or nothing
executable() { [ "$(src ls-tree "$1" -- "$2" | cut -c1-6)" = 100755 ]; } # <tag> <path>
phash() { git -C "$project" hash-object -- "$1"; }                  # the project's file, as git stores it
note() { printf '%s\n' "$2" >>"$work/list.$1"; }
touched() { printf '%s\n' "$1" >>"$work/touched"; }

mode_of() {
  local mode pattern
  while read -r mode pattern; do
    case "$mode" in '' | \#*) continue ;; esac
    if path_matches "$1" "$pattern"; then
      echo "$mode"
      return
    fi
  done <"$here/ownership.txt"
  echo replace
}

# install <path> <blob> [<as>]: writes the release's file into the project (as <as> if given).
install() {
  local as=${3:-$1}
  mkdir -p "$(dirname "$project/$as")"
  src cat-file blob "$2" >"$project/$as"
  if executable "$new" "$np$1"; then
    chmod +x "$project/$as"
    printf '%s\n' "$as" >>"$work/executables"
  fi
}

# The release made <path> executable (e.g. the git hook, which git skips otherwise): so does the project.
fix_mode() {
  if ! executable "$new" "$np$1" || [ "$(git -C "$project" ls-files -s -- "$1" | cut -c1-6)" = 100755 ]; then
    return 0
  fi
  chmod +x "$project/$1"
  printf '%s\n' "$1" >>"$work/executables"
  touched "$1"
  note updated "$1"
}

# Files for a CI platform the project doesn't use are left out (adopt.sh --platform).
wanted() {
  case "$1" in
    .github/*) [ -e "$project/.github/workflows/ci.yml" ] ;;
    .gitlab-ci.yml | .gitlab/*) [ -e "$project/.gitlab-ci.yml" ] ;;
  esac
}

# merge <mode> <path> <old blob> <new blob>: 0 if merged into the project's file, 1 if not possible.
merge() {
  local old_file=- rc=0
  if [ -n "$3" ]; then
    old_file="$work/merge.old"
    src cat-file blob "$3" >"$old_file"
  fi
  src cat-file blob "$4" >"$work/merge.new"
  node "$here/update-merge.mjs" "$1" "$old_file" "$project/$2" "$work/merge.new" "$work/merge.out" || rc=$?
  case "$rc" in
    0) ;;
    3) return 1 ;;
    *) fail "Merging $2 failed (update-merge.mjs exited with $rc)." ;;
  esac
  cp "$work/merge.out" "$project/$2"
}

# merge_text <path> <old blob> <new blob>: combines the project's and the release's changes line by
# line, like git merge. 0 if they don't clash.
merge_text() {
  [ -n "$2" ] || return 1
  src cat-file blob "$2" >"$work/merge.old"
  src cat-file blob "$3" >"$work/merge.new"
  git merge-file -q -p "$project/$1" "$work/merge.old" "$work/merge.new" >"$work/merge.out" 2>/dev/null || return 1
  cp "$work/merge.out" "$project/$1"
}

add_lines() { # <path> <blob>: appends the release's lines the project's file doesn't have
  local file="$project/$1" line added=0
  while IFS= read -r line; do
    case "$line" in '' | \#*) continue ;; esac
    if grep -qxF -- "$line" "$file"; then continue; fi
    if [ "$added" -eq 0 ]; then printf '\n# Added by pipeline/update.sh (%s)\n' "$new" >>"$file"; fi
    printf '%s\n' "$line" >>"$file"
    added=$((added + 1))
  done < <(src cat-file blob "$2")
  if [ "$added" -gt 0 ]; then
    touched "$1"
    note updated "$1"
  fi
}

update_file() {
  local p=$1 ob nb mode ph
  case "$done_paths" in *"|$p|"*) return 0 ;; esac
  ob=$(blob "$old" "$op$p")
  nb=$(blob "$new" "$np$p")
  mode=$(mode_of "$p")

  if [ -z "$nb" ]; then # no longer part of the pipeline
    if [ ! -e "$project/$p" ] || [ "$mode" = seed ] || [ "$mode" = lines ]; then return 0; fi
    if [ "$(phash "$p")" = "$ob" ]; then
      rm -f "$project/$p"
      touched "$p"
      note removed "$p"
    else
      note kept "$p"
    fi
    return 0
  fi
  if [ ! -e "$project/$p" ]; then
    # Shipped before too: the project deleted it or never took it (e.g. the other CI platform).
    if [ -n "$ob" ] || ! wanted "$p"; then return 0; fi
    install "$p" "$nb"
    touched "$p"
    note added "$p"
    return 0
  fi
  ph=$(phash "$p")
  if [ "$ob" = "$nb" ] || [ "$ph" = "$nb" ]; then # unchanged in this release, or already the new version
    fix_mode "$p"
    return 0
  fi
  case "$mode" in
    seed) ;;
    lines) add_lines "$p" "$nb" ;;
    replace | blocks | json)
      if [ "$ph" = "$ob" ]; then
        install "$p" "$nb"
        touched "$p"
        note updated "$p"
      elif { [ "$mode" != replace ] && merge "$mode" "$p" "$ob" "$nb"; } ||
        { [ "$mode" != json ] && merge_text "$p" "$ob" "$nb"; }; then
        touched "$p"
        note merged "$p"
      else
        install "$p" "$nb" "$p.pipeline-new"
        note conflict "$p"
      fi
      ;;
    *) fail "pipeline/ownership.txt: unknown mode '$mode' for $p." ;;
  esac
}

# The v2 starter kept the project's settings in pipeline/config.env. Move the values this project
# changed to pipeline.env, so that config.env (now only the pipeline's defaults) can be replaced.
migrate_settings() {
  local ob settings
  if [ -e "$project/pipeline.env" ] || [ ! -f "$project/pipeline/config.env" ]; then return 0; fi
  settings=$(blob "$new" "${np}pipeline.env")
  ob=$(blob "$old" "${op}pipeline/config.env")
  if [ -z "$settings" ] || [ -z "$ob" ] || [ "$(phash pipeline/config.env)" = "$ob" ]; then return 0; fi
  src cat-file blob "$ob" >"$work/old-config.env"
  settings_of "$work/old-config.env" >"$work/old.settings"
  settings_of "$project/pipeline/config.env" >"$work/project.settings"
  install pipeline.env "$settings"
  {
    printf '\n# Moved here from pipeline/config.env by pipeline/update.sh (%s to %s).\n' "$old" "$new"
    changed_settings
  } >>"$project/pipeline.env"
  install pipeline/config.env "$(blob "$new" "${np}pipeline/config.env")"
  touched pipeline.env
  touched pipeline/config.env
  note added pipeline.env
  note updated pipeline/config.env
  done_paths="$done_paths|pipeline.env|pipeline/config.env|"
}

settings_of() { # prints "KEY<tab>value" for every setting in a config.env
  env -i PATH="$PATH" bash -c 'set -a; . "$1" >/dev/null 2>&1 || true
    for k in $(grep -oE "^[A-Z_]+=" "$1" | tr -d =); do printf "%s\t%s\n" "$k" "${!k-}"; done' _ "$1"
}

changed_settings() {
  local k v was extra gone
  while IFS=$'\t' read -r k v <&3; do
    was=$(awk -F'\t' -v k="$k" '$1 == k { print $2 }' "$work/old.settings")
    if [ "$v" = "$was" ]; then continue; fi
    case "$k" in
      PROTECTED_PATHS | HUMAN_REVIEWED_PATHS)
        extra=$(words_not_in "$v" "$was")
        gone=$(words_not_in "$was" "$v")
        if [ -n "$extra" ]; then printf 'EXTRA_%s="${EXTRA_%s:-%s}"\n' "$k" "$k" "$extra"; fi
        if [ -n "$gone" ]; then
          note warning "$k: this project had removed $gone. pipeline.env can only add to the list, so they are protected again."
        fi
        ;;
      *) printf '%s="${%s:-%s}"\n' "$k" "$k" "$(printf '%s' "$v" | sed 's/[\\"$`]/\\&/g')" ;;
    esac
  done 3<"$work/project.settings"
}

words_not_in() { # <words> <list>: the words that aren't in the list
  local w out="" words
  read -r -a words <<<"$1"
  for w in ${words[@]+"${words[@]}"}; do
    case " $2 " in *" $w "*) ;; *) out="$out${out:+ }$w" ;; esac
  done
  printf '%s' "$out"
}

release_files() { # <tag> <prefix>: the files a release ships
  src ls-tree -r --name-only "$1:${2%/}" |
    awk -v prefix="$2" 'prefix != "" || ($0 != "README.md" && $0 != ".shellcheckrc")' # the v2 repo's own
}

stage() {
  if [ -s "$work/touched" ]; then
    sort -u "$work/touched" | tr '\n' '\0' | xargs -0 git -C "$project" add -A --
  fi
  if [ -s "$work/executables" ]; then
    grep -v '\.pipeline-new$' "$work/executables" | tr '\n' '\0' | xargs -0 git -C "$project" update-index --chmod=+x -- || true
  fi
}

list() { # <list> <title> <intro>
  [ -s "$work/list.$1" ] || return 0
  printf '### %s\n\n' "$2"
  if [ -n "$3" ]; then printf '%s\n\n' "$3"; fi
  if [ "$1" = warning ]; then sed 's/^/- /' "$work/list.$1"; else sed 's/^/- `/; s/$/`/' "$work/list.$1"; fi
  echo
}

write_report() {
  {
    echo "Updates the AI pipeline from $old to $new (pipeline/update.sh). It changes protected"
    echo "files: review it, then add the approval label (\`infra-approved\` unless pipeline.env changes it)."
    if [ -e "$project/.gitlab-ci.yml" ]; then
      echo "On GitLab, start a new pipeline for the merge request after adding the label (its Pipelines"
      echo "tab, \"Run pipeline\"): a pipeline keeps the labels it started with."
    fi
    echo
    list conflict "To merge by hand" "This project had changed these files, so they were kept. The new version is next to each one as \`<file>.pipeline-new\`: merge it in, then delete the \`.pipeline-new\` file (CI fails while one is committed)."
    list warning "To check" ""
    list kept "No longer part of the pipeline" "This project had changed them, so they were kept. Delete them if you don't need them."
    list updated "Updated" ""
    list merged "Merged" "This project had changed them: its changes were kept and the release's merged in. Check them in the diff."
    list added "Added" ""
    list removed "Removed" "No longer part of the pipeline."
    echo "### Release notes"
    echo
    src show "$new:CHANGELOG.md" 2>/dev/null | awk -v stop="## [${old#v}]" '
      index($0, stop) == 1 { exit }
      /^## \[Unreleased\]/ { on = 0; next }
      /^## \[/ { on = 1 }
      on' | sed 's/^#/###/' || true
  } >"$work/report.md"
}

# Where --open-request pushes: sets url, base, user and token, or fails before anything changes.
request_target() {
  case "$CI_PLATFORM" in
    github)
      [ -n "${GH_TOKEN:-}" ] || fail "The PIPELINE_UPDATE_TOKEN secret is missing (README, \"Pipeline updates\")."
      url="${GITHUB_SERVER_URL:-https://github.com}/$GITHUB_REPOSITORY.git" base=$GITHUB_REF_NAME
      user=x-access-token token=$GH_TOKEN
      ;;
    gitlab)
      [ -n "${PIPELINE_UPDATE_TOKEN:-}" ] || fail "The PIPELINE_UPDATE_TOKEN variable is missing (README, \"Pipeline updates\")."
      url="$CI_SERVER_URL/$CI_PROJECT_PATH.git" base=$CI_DEFAULT_BRANCH
      user=${PIPELINE_UPDATE_USER:-oauth2} token=$PIPELINE_UPDATE_TOKEN
      ;;
    *) fail "--open-request runs in GitHub Actions or GitLab CI. Locally, run without it, then commit the staged update." ;;
  esac
}

# Closes the open requests for earlier releases: the new one replaces them. Their branches stay,
# for anything a person merged by hand there. A request that can't be closed is only a warning.
close_older_requests() { # <branch of the new request> <its address, if known>
  local keep=$1 note n older
  note="Replaced by the update to $new${2:+: $2}. If you merged files by hand on this branch, do it again on the new one."
  if [ "$CI_PLATFORM" = github ]; then
    if ! older=$(gh pr list --repo "$GITHUB_REPOSITORY" --state open --json number,headRefName \
      --jq ".[] | select(.headRefName | startswith(\"pipeline-update/\")) | select(.headRefName != \"$keep\") | .number" 2>/dev/null); then
      warn "Couldn't list the open update requests: close the older ones by hand."
      return 0
    fi
    for n in $older; do
      if gh pr close "$n" --repo "$GITHUB_REPOSITORY" --comment "$note" >/dev/null; then
        info "Closed the older update request #$n."
      else
        warn "Couldn't close the older update request #$n: close it by hand."
      fi
    done
  elif [ -n "${CI_API_V4_URL:-}" ] && has node; then
    # GitLab: its API, with the same token (it needs the "api" scope for this).
    node -e '
      const [api, project, token, keep, note] = process.argv.slice(1);
      const call = async (method, path, body) => {
        const r = await fetch(api + "/projects/" + project + path, { method, body: body && JSON.stringify(body),
          headers: { "PRIVATE-TOKEN": token, "Content-Type": "application/json" } });
        if (!r.ok) throw new Error(method + " " + path.split("?")[0] + ": HTTP " + r.status);
        return r.json();
      };
      (async () => {
        const open = await call("GET", "/merge_requests?state=opened&per_page=100");
        for (const mr of open.filter((m) => m.source_branch.startsWith("pipeline-update/") && m.source_branch !== keep)) {
          await call("POST", "/merge_requests/" + mr.iid + "/notes", { body: note });
          await call("PUT", "/merge_requests/" + mr.iid, { state_event: "close" });
          console.log("Closed the older update request !" + mr.iid + ".");
        }
      })().catch((e) => { console.error(e.message); process.exit(1); });
    ' "$CI_API_V4_URL" "$CI_PROJECT_ID" "$PIPELINE_UPDATE_TOKEN" "$keep" "$note" ||
      warn "Couldn't close the older update requests (PIPELINE_UPDATE_TOKEN needs the 'api' scope for that): close them by hand."
  fi
  return 0
}

open_request() {
  local branch="pipeline-update/$new" title="Update the AI pipeline to $new" url base user token request=""
  request_target
  if git_auth "$user" "$token" ls-remote --exit-code --heads "$url" "$branch" >/dev/null 2>&1; then
    info "Branch $branch already exists: the request for $new was opened before."
    return 0
  fi
  if [ -s "$work/list.conflict" ]; then
    sed 's/$/.pipeline-new/' "$work/list.conflict" | tr '\n' '\0' | xargs -0 git -C "$project" add -f --
  fi
  git -C "$project" checkout -q -b "$branch"
  { echo "$title"; echo; cat "$work/report.md"; } >"$work/message"
  PIPELINE_ALLOW_PROTECTED=1 git -C "$project" -c user.name="AI pipeline update" \
    -c user.email="ai-pipeline-update@noreply.invalid" commit -q -F "$work/message"
  if [ "$CI_PLATFORM" = github ]; then
    git_auth "$user" "$token" -C "$project" push -q "$url" "HEAD:refs/heads/$branch"
    request=$(gh pr create --repo "$GITHUB_REPOSITORY" --base "$base" --head "$branch" --title "$title" --body-file "$work/report.md")
    [ -z "$request" ] || echo "$request"
  else
    git_auth "$user" "$token" -C "$project" push -q \
      -o merge_request.create -o "merge_request.target=$base" -o "merge_request.title=$title" \
      -o "merge_request.description=The commit message lists what changed and what to merge by hand." \
      "$url" "HEAD:refs/heads/$branch"
  fi
  info "Opened the request for $new from branch $branch."
  close_older_requests "$branch" "$request"
}

apply_release() {
  trap 'cd / && rm -rf "$work"' EXIT
  op=$(prefix "$old")
  np=$(prefix "$new")
  done_paths="|"
  : >"$work/touched"
  : >"$work/executables"
  info "Updating the pipeline from $old to $new"
  migrate_settings
  { release_files "$old" "$op"; release_files "$new" "$np"; } | sort -u >"$work/paths"
  while IFS= read -r p <&3; do update_file "$p"; done 3<"$work/paths"
  stage
  write_report

  local kind
  for kind in updated merged added removed kept; do
    if [ -s "$work/list.$kind" ]; then echo "  $kind: $(wc -l <"$work/list.$kind" | tr -d ' ') file(s)"; fi
  done
  if [ -s "$work/list.warning" ]; then
    while IFS= read -r line; do warn "$line"; done <"$work/list.warning"
  fi
  if [ -s "$work/list.conflict" ]; then
    warn "This project had changed these files. Merge the new version (<file>.pipeline-new) into each:"
    sed 's/^/    /' "$work/list.conflict"
  fi

  if [ -n "$open_request" ]; then
    open_request
    return
  fi
  cp "$work/report.md" "$(git -C "$project" rev-parse --absolute-git-dir)/pipeline-update.md"
  cat <<EOF

The update is staged: review it with 'git diff --cached'. Then:
  1. Merge each <file>.pipeline-new into its file and delete the .pipeline-new file.
  2. Commit on a branch. It changes protected files, so the hook needs:
       PIPELINE_ALLOW_PROTECTED=1 git commit -m "Update the AI pipeline to $new"
  3. Open a pull/merge request with .git/pipeline-update.md as its description, and add the
     approval label once a human has reviewed it.
EOF
}

if [ -n "$apply" ]; then apply_release; else fetch; fi
