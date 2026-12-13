#!/usr/bin/env bash
# On pull/merge requests: fails if the change touches a protected path (PROTECTED_PATHS) or a
# human-reviewed rule file (HUMAN_REVIEWED_PATHS) unless a human added the approval label.
# Works the same whatever AI tool, or person, made the change.
# Also fails while a <file>.pipeline-new from a pipeline update is committed: merge it first.
. "$(dirname "$0")/lib.sh"

leftovers=$(git ls-files '*.pipeline-new')
if [ -n "$leftovers" ]; then
  printf '%s\n' "$leftovers" | sed 's/^/  /'
  fail "A pipeline update left these new versions: merge each into the file next to it, then delete the .pipeline-new file."
fi

base=$(pr_merge_base)
if [ -z "$base" ]; then
  info "Not a pull/merge request: nothing to check."
  exit 0
fi

hits=""
while IFS= read -r file; do
  [ -n "$file" ] || continue
  if path_matches "$file" "$PROTECTED_PATHS $HUMAN_REVIEWED_PATHS"; then
    hits="$hits  $file"$'\n'
  fi
done < <(git diff --name-only "$base" HEAD)

if [ -z "$hits" ]; then
  info "No protected paths or rule files changed."
  exit 0
fi

echo "This change touches protected paths or human-owned rule files:"
printf '%s' "$hits"
if [ "$CI_PLATFORM" = local ]; then
  warn "In CI, this needs a human-added '$APPROVAL_LABEL' label on the pull/merge request."
  exit 0
fi
case ",$(pr_labels)," in
  *",$APPROVAL_LABEL,"*)
    info "Approved: the '$APPROVAL_LABEL' label is present."
    ;;
  *)
    fail "A human must review these files and add the '$APPROVAL_LABEL' label to the pull/merge request, then re-run the pipeline."
    ;;
esac
