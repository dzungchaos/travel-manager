#!/usr/bin/env bash
# Checks the structure of design docs (docs/superpowers/specs/) and ADRs (docs/adr/):
# - design docs have every section of docs/superpowers/specs/TEMPLATE.md and a valid Status; a
#   middle-lane doc ("Lane: Middle") has the sections of TEMPLATE-middle.md instead
# - an Approved design has no open questions, a named approver and a design-review verdict
#   (the verdict line is self-reported: this checks its text, not that a review ran; the human's
#   `Approved by:` and the pull/merge request checklist are what attest it). The verdict must be
#   APPROVE; a middle-lane doc has one review round, so APPROVE WITH CHANGES also passes there
#   when "Findings fixed:" says what was changed
# - an Approved design names a brief that exists ("Brief:"), or says "N/A: <reason>"; and when a
#   pull/merge request changes a brief, the Approved design written from it changes too
# - a design that replaces an earlier one names it ("Supersedes:"), and the earlier doc points
#   back ("Superseded by:", with "Status: Superseded" when nothing of it still holds)
# - ADRs have a Status and the Context / Options considered / Decision / Consequences sections
# - debt items (docs/debt/) have the Found, Where and Size lines and the sections of their template
# On pull/merge requests only the docs the change touches are checked; otherwise all of them.
. "$(dirname "$0")/lib.sh"

design_sections="Goal|Acceptance criteria|Assumptions|Open questions|Out of scope|Architecture|API|Data design|Cache design|Non-functional requirements|Failure modes|Security|Observability|Rollout|Test strategy|Design review"
middle_sections="Goal|Acceptance criteria|Assumptions|Open questions|Out of scope|Changes|Risks and rollback|Test strategy|Design review"
adr_sections="Context|Options considered|Decision|Consequences"
debt_sections="Problem|Impact|Suggested fix"

base=$(pr_merge_base)
if [ -n "$base" ]; then
  docs=$(git diff --name-only --diff-filter=AM "$base" HEAD -- 'docs/superpowers/specs/*.md' 'docs/adr/*.md' 'docs/debt/*.md')
else
  docs=$(git ls-files 'docs/superpowers/specs/*.md' 'docs/adr/*.md' 'docs/debt/*.md')
fi

problems=0
problem() { echo "  ✗ $1: $2"; problems=$((problems + 1)); }
# header <doc> <name>: the value of a "Name: value" line at the top of a doc.
header() { grep -m1 -E "^$2:" "$1" | sed "s/^$2:[[:space:]]*//" || true; }
# The design doc paths in a header's value.
doc_paths() { printf '%s\n' "$1" | grep -oE 'docs/superpowers/specs/[^ ,;()]+\.md' || true; }
# The brief a design names: empty for none, "N/A" and the template's placeholder.
brief_of() {
  local b
  b=$(header "$1" Brief)
  b=${b%%[[:space:]]*}
  case "$(lower "$b")" in '' | n/a* | none* | *'<'*) ;; *) printf '%s\n' "$b" ;; esac
}

checked=0
while IFS= read -r doc; do
  [ -n "$doc" ] || continue
  case "$(basename "$doc")" in TEMPLATE*.md | README.md) continue ;; esac
  checked=$((checked + 1))

  case "$doc" in
    docs/superpowers/specs/*)
      lane=$(grep -m1 -iE '^Lane:' "$doc" | sed 's/^[^:]*:[[:space:]]*//' || true)
      case "$(lower "$lane")" in
        '' | full*) lane=full wanted=$design_sections template=TEMPLATE.md ;;
        middle*) lane=middle wanted=$middle_sections template=TEMPLATE-middle.md ;;
        *)
          problem "$doc" "'Lane:' must be Full or Middle"
          lane=full wanted=$design_sections template=TEMPLATE.md
          ;;
      esac
      IFS='|' read -r -a sections <<<"$wanted"
      for s in "${sections[@]}"; do
        grep -qiE "^## +$s" "$doc" || problem "$doc" "missing section '## $s' (see docs/superpowers/specs/$template)"
      done
      status=$(header "$doc" Status)
      # Supersedes / Superseded by: both docs exist, and they point at each other.
      replaces=$(header "$doc" Supersedes)
      if [ -n "$replaces" ] && [ -z "$(doc_paths "$replaces")" ]; then
        problem "$doc" "'Supersedes:' must name a design doc in docs/superpowers/specs/ (or stay empty)"
      fi
      while IFS= read -r old; do
        [ -n "$old" ] || continue
        if [ ! -f "$old" ]; then
          problem "$doc" "'Supersedes:' names $old, which doesn't exist"
        elif [ "$old" = "$doc" ]; then
          problem "$doc" "'Supersedes:' names the doc itself"
        else
          case "$status" in
            Approved*)
              doc_paths "$(header "$old" "Superseded by")" | grep -qxF "$doc" ||
                problem "$doc" "supersedes $old, but that doc doesn't say 'Superseded by: $doc' (and 'Status: Superseded' if nothing of it still holds)"
              ;;
          esac
        fi
      done <<<"$(doc_paths "$replaces")"
      replaced_by=$(header "$doc" "Superseded by")
      while IFS= read -r new; do
        [ -n "$new" ] || continue
        [ -f "$new" ] || problem "$doc" "'Superseded by:' names $new, which doesn't exist"
      done <<<"$(doc_paths "$replaced_by")"
      case "$status" in
        Draft* | "In review"*) ;;
        Superseded*)
          [ -n "$(doc_paths "$replaced_by")" ] ||
            problem "$doc" "Status is Superseded but 'Superseded by:' doesn't name the design doc that replaces it"
          ;;
        Approved*)
          brief=$(header "$doc" Brief)
          case "$brief" in
            *'<'*) problem "$doc" "Status is Approved but 'Brief:' still has the template's placeholder: name the brief, or write 'N/A: <reason>'" ;;
          esac
          brief=$(brief_of "$doc")
          if [ -n "$brief" ] && [ ! -f "$brief" ]; then
            problem "$doc" "'Brief:' names $brief, which doesn't exist"
          fi
          approver=$(grep -m1 -E '^Approved by:' "$doc" | sed 's/^Approved by:[[:space:]]*//' || true)
          [ -n "$approver" ] || problem "$doc" "Status is Approved but 'Approved by:' is empty"
          oq=$(section_body "$doc" "Open questions" | grep -viE '^[[:space:]]*(none|n/a)\.?[[:space:]]*$' || true)
          [ -z "$oq" ] || problem "$doc" "Status is Approved but 'Open questions' is not 'None'"
          verdict=$(grep -m1 -E '^Design review verdict:' "$doc" | sed 's/^Design review verdict:[[:space:]]*//' || true)
          case "$lane:$verdict" in
            "middle:APPROVE WITH"*)
              fixed=$(grep -m1 -E '^Findings fixed:' "$doc" | sed 's/^Findings fixed:[[:space:]]*//' || true)
              [ -n "$fixed" ] || problem "$doc" "Status is Approved and the design review asked for changes, but 'Findings fixed:' is empty"
              ;;
            "full:APPROVE WITH"*) problem "$doc" "Status is Approved but the design review asked for changes: fix them and re-run the review until the verdict is APPROVE" ;;
            *:APPROVE*) ;;
            *) problem "$doc" "Status is Approved but 'Design review verdict:' is not APPROVE (run ai/agents/design-reviewer.md)" ;;
          esac
          ;;
        *) problem "$doc" "'Status:' must be Draft, In review, Approved or Superseded" ;;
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
    docs/debt/*)
      for s in Found Where; do
        value=$(header "$doc" "$s")
        case "$value" in
          '' | *'<'* | YYYY*) problem "$doc" "'$s:' is not filled in (see docs/debt/TEMPLATE.md)" ;;
        esac
      done
      grep -qE '^Size:[[:space:]]*[SML][[:space:]]*$' "$doc" || problem "$doc" "'Size:' must be S, M or L"
      IFS='|' read -r -a sections <<<"$debt_sections"
      for s in "${sections[@]}"; do
        grep -qiE "^## +$s" "$doc" || problem "$doc" "missing section '## $s' (see docs/debt/TEMPLATE.md)"
      done
      ;;
  esac
done <<<"$docs"

# A brief that changes after its design was approved: the acceptance criteria may no longer say
# what the business asked for. The approved design has to change with it.
if [ -n "$base" ]; then
  changed=$(git diff --name-only "$base" HEAD)
  while IFS= read -r brief; do
    [ -n "$brief" ] || continue
    case "$(basename "$brief")" in TEMPLATE*.md | README.md) continue ;; esac
    while IFS= read -r spec; do
      [ -n "$spec" ] && [ -f "$spec" ] || continue
      case "$(header "$spec" Status)" in Approved*) ;; *) continue ;; esac
      [ "$(brief_of "$spec")" = "$brief" ] || continue
      grep -qxF "$spec" <<<"$changed" ||
        problem "$spec" "its brief $brief changed in this pull/merge request, but the design did not: update its acceptance criteria to match the brief, or have the human who approved it confirm that they still match by renewing the date after 'Approved by:'"
    done <<<"$(git ls-files 'docs/superpowers/specs/*.md')"
  done <<<"$(git diff --name-only "$base" HEAD -- 'docs/briefs/*.md')"
fi

if [ "$problems" -gt 0 ]; then
  fail "$problems problem(s) in design docs, ADRs or debt items."
fi
info "Design docs, ADRs and debt items OK ($checked checked)."
