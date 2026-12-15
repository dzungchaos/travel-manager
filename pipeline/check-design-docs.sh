#!/usr/bin/env bash
# Checks the structure of design docs (docs/superpowers/specs/) and ADRs (docs/adr/):
# - design docs have every section of docs/superpowers/specs/TEMPLATE.md and a valid Status
# - an Approved design has no open questions, a named approver and a design-review verdict
#   (the verdict line is self-reported: this checks its text, not that a review ran; the human's
#   `Approved by:` and the pull/merge request checklist are what attest it)
# - ADRs have a Status and the Context / Options considered / Decision / Consequences sections
# On pull/merge requests only the docs the change touches are checked; otherwise all of them.
. "$(dirname "$0")/lib.sh"

design_sections="Goal|Acceptance criteria|Assumptions|Open questions|Out of scope|Architecture|API|Data design|Cache design|Non-functional requirements|Failure modes|Security|Observability|Rollout|Test strategy|Design review"
adr_sections="Context|Options considered|Decision|Consequences"

base=$(pr_merge_base)
if [ -n "$base" ]; then
  docs=$(git diff --name-only --diff-filter=AM "$base" HEAD -- 'docs/superpowers/specs/*.md' 'docs/adr/*.md')
else
  docs=$(git ls-files 'docs/superpowers/specs/*.md' 'docs/adr/*.md')
fi

problems=0
problem() { echo "  ✗ $1: $2"; problems=$((problems + 1)); }

section_body() { # <file> <section name>: text of that "## " section, without <!-- comments --> and blank lines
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

checked=0
while IFS= read -r doc; do
  [ -n "$doc" ] || continue
  case "$(basename "$doc")" in TEMPLATE.md | README.md) continue ;; esac
  checked=$((checked + 1))

  case "$doc" in
    docs/superpowers/specs/*)
      IFS='|' read -r -a sections <<<"$design_sections"
      for s in "${sections[@]}"; do
        grep -qiE "^## +$s" "$doc" || problem "$doc" "missing section '## $s' (see docs/superpowers/specs/TEMPLATE.md)"
      done
      status=$(grep -m1 -E '^Status:' "$doc" | sed 's/^Status:[[:space:]]*//' || true)
      case "$status" in
        Draft* | "In review"*) ;;
        Approved*)
          approver=$(grep -m1 -E '^Approved by:' "$doc" | sed 's/^Approved by:[[:space:]]*//' || true)
          [ -n "$approver" ] || problem "$doc" "Status is Approved but 'Approved by:' is empty"
          oq=$(section_body "$doc" "Open questions" | grep -viE '^[[:space:]]*(none|n/a)\.?[[:space:]]*$' || true)
          [ -z "$oq" ] || problem "$doc" "Status is Approved but 'Open questions' is not 'None'"
          verdict=$(grep -m1 -E '^Design review verdict:' "$doc" | sed 's/^Design review verdict:[[:space:]]*//' || true)
          case "$verdict" in
            "APPROVE WITH"*) problem "$doc" "Status is Approved but the design review asked for changes: fix them and re-run the review until the verdict is APPROVE" ;;
            APPROVE*) ;;
            *) problem "$doc" "Status is Approved but 'Design review verdict:' is not APPROVE (run ai/agents/design-reviewer.md)" ;;
          esac
          ;;
        *) problem "$doc" "'Status:' must be Draft, In review or Approved" ;;
      esac
      ;;
    docs/adr/*)
      grep -qE '^Status: *(Proposed|Accepted|Deprecated|Superseded)' "$doc" ||
        problem "$doc" "needs 'Status: Proposed|Accepted|Deprecated|Superseded'"
      IFS='|' read -r -a sections <<<"$adr_sections"
      for s in "${sections[@]}"; do
        grep -qiE "^## +$s" "$doc" || problem "$doc" "missing section '## $s' (see docs/adr/TEMPLATE.md)"
      done
      ;;
  esac
done <<<"$docs"

if [ "$problems" -gt 0 ]; then
  fail "$problems problem(s) in design docs / ADRs."
fi
info "Design docs and ADRs OK ($checked checked)."
