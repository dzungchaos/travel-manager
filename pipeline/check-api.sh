#!/usr/bin/env bash
# API contracts in api/ (OpenAPI):
# - Spectral lints every contract with .spectral.yaml (fails on errors)
# - on pull/merge requests, oasdiff fails on breaking changes against the target branch,
#   unless a human added the API_BREAKING_LABEL
. "$(dirname "$0")/lib.sh"

specs=()
while IFS= read -r f; do [ -n "$f" ] && specs+=("$f"); done < <(ls api/*.yaml api/*.yml api/*.json 2>/dev/null || true)
if [ "${#specs[@]}" -eq 0 ]; then
  info "No API contracts in api/: skipped."
  exit 0
fi
has node || missing_tool node

info "Spectral: linting ${#specs[@]} contract(s)"
npx --yes @stoplight/spectral-cli@6.17.1 lint --ruleset .spectral.yaml --fail-severity=error "${specs[@]}"

base=$(pr_merge_base)
if [ -z "$base" ]; then
  info "Not a pull/merge request: breaking-change check skipped."
  exit 0
fi
has oasdiff || missing_tool oasdiff

tmp=$(mktemp -d)
git worktree add --detach -q "$tmp/base" "$base"
trap 'git worktree remove --force "$tmp/base" >/dev/null 2>&1; rm -rf "$tmp"' EXIT

breaking=""
for spec in "${specs[@]}"; do
  if [ ! -f "$tmp/base/$spec" ]; then
    info "$spec is new: nothing to compare."
    continue
  fi
  info "oasdiff: breaking changes in $spec"
  if ! oasdiff breaking --fail-on ERR "$tmp/base/$spec" "$spec"; then
    breaking="$breaking $spec"
  fi
done

if [ -n "$breaking" ]; then
  case ",$(pr_labels)," in
    *",$API_BREAKING_LABEL,"*) warn "Breaking API changes in$breaking, approved with the '$API_BREAKING_LABEL' label." ;;
    *)
      if [ "$CI_PLATFORM" = local ]; then
        warn "Breaking API changes in$breaking. In CI this needs the '$API_BREAKING_LABEL' label."
      else
        fail "Breaking API changes in$breaking. Make the change compatible, or a human adds the '$API_BREAKING_LABEL' label (with a versioning plan).$(label_note)"
      fi
      ;;
  esac
fi
