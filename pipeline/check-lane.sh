#!/usr/bin/env bash
# Lane guard. A label on the pull/merge request names its lane (AGENTS.md, "Choose the lane"):
#   FAST_LANE_LABEL    the change skipped the design steps, so it must stay small and low-risk:
#     - at most FAST_LANE_MAX_FILES changed files and FAST_LANE_MAX_LINES changed lines, not
#       counting tests and Markdown docs
#     - no API contracts, DB migrations, design docs, plans, dependency manifests, build wrappers,
#       or anything the middle lane refuses
#   MIDDLE_LANE_LABEL  the change had a short design doc and one design review, so it must stay
#     contained:
#     - at most MIDDLE_LANE_MAX_FILES files and MIDDLE_LANE_MAX_LINES lines, counted the same way
#     - no ADRs, Dockerfiles, Kubernetes files, protected paths or human-owned rule files, and no
#       breaking API change (API_BREAKING_LABEL)
#   Both: at least one changed test (the one that proves the change), unless only docs changed.
#   No lane label      the full workflow.
# Middle lane and full workflow: a change to app code or an API contract comes with its design:
#     - the request adds or changes a design doc in docs/superpowers/specs/ with Status: Approved
#       (full workflow: a full design doc, not a "Lane: Middle" one)
#     - a test that the request adds or changes names every acceptance criterion of that doc
#       ("AC-3" in its name or a comment), except the criteria the doc marks "(manual)"
#   Tests, docs, dependency manifests, build wrappers, Dockerfiles, protected paths and files
#   outside the apps need no design doc. A project names test files with other names in
#   EXTRA_TEST_PATHS (pipeline.env). DESIGN_DOC_MISSING=warn turns these two checks into warnings.
# Locally: PR_LABELS=fast-lane bash pipeline/check-lane.sh
. "$(dirname "$0")/lib.sh"

base=$(pr_merge_base)
if [ -z "$base" ]; then
  info "Not a pull/merge request: nothing to check."
  exit 0
fi

labels=",$(pr_labels),"
lane=full
case "$labels" in *",$FAST_LANE_LABEL,"*) lane=fast ;; esac
case "$labels" in
  *",$MIDDLE_LANE_LABEL,"*)
    [ "$lane" = full ] || fail "This pull/merge request has both the '$FAST_LANE_LABEL' and the '$MIDDLE_LANE_LABEL' label: keep one."
    lane=middle
    ;;
esac
case "$lane" in
  fast)
    label=$FAST_LANE_LABEL max_files=$FAST_LANE_MAX_FILES max_lines=$FAST_LANE_MAX_LINES
    next="the middle lane (short design doc, one design review) or the full workflow"
    ;;
  middle)
    label=$MIDDLE_LANE_LABEL max_files=$MIDDLE_LANE_MAX_FILES max_lines=$MIDDLE_LANE_MAX_LINES
    next="the full workflow (full design doc, design review until APPROVE, plan)"
    ;;
esac

is_test() {
  if path_matches "$1" "$EXTRA_TEST_PATHS"; then return 0; fi
  case "$1" in
    src/test/* | */src/test/* | test/* | */test/* | tests/* | */tests/* | __tests__/* | */__tests__/* | e2e/*) return 0 ;;
    *.test.* | *.spec.* | *Test.java | *Tests.java | *IT.java) return 0 ;;
    *_test.* | test_*.py | */test_*.py | *_spec.rb | *Test.kt | *Tests.kt | *Test.cs | *Tests.cs) return 0 ;;
  esac
  return 1
}
is_doc() { case "$1" in *.md) return 0 ;; esac; return 1; }
is_manifest() {
  # The build wrappers that check-java.sh asks for ('mvn wrapper:wrapper', 'gradle wrapper').
  case "/$1" in
    */mvnw | */mvnw.cmd | */.mvn/wrapper/* | */gradlew | */gradlew.bat | */gradle/wrapper/*) return 0 ;;
  esac
  case "$(basename "$1")" in
    package.json | package-lock.json | npm-shrinkwrap.json | pnpm-lock.yaml | yarn.lock | \
      pom.xml | build.gradle | build.gradle.kts | settings.gradle | settings.gradle.kts | gradle.properties | \
      pyproject.toml | requirements*.txt | uv.lock | poetry.lock | Pipfile | Pipfile.lock | go.mod | go.sum | \
      Cargo.toml | Cargo.lock | Gemfile | Gemfile.lock | composer.json | composer.lock | *.csproj | packages.lock.json)
      return 0 ;;
  esac
  return 1
}
is_dockerfile() { case "$(basename "$1")" in Dockerfile | Dockerfile.* | *.dockerfile) return 0 ;; esac; return 1; }
is_guarded() { path_matches "$1" "$PROTECTED_PATHS $HUMAN_REVIEWED_PATHS"; }
beyond_middle() { # prints why a file needs the full workflow
  case "$1" in
    docs/adr/*) echo "ADR (a decision that is costly to reverse)" ;;
    k8s/*) echo "Kubernetes manifest" ;;
    *)
      if is_dockerfile "$1"; then
        echo "container image"
      elif is_guarded "$1"; then
        echo "protected path or human-owned rule file"
      fi
      ;;
  esac
  return 0
}
beyond_fast() { # prints why a file needs at least the middle lane
  case "$1" in
    api/*) echo "API contract" ;;
    db/migration/* | */db/migration/*) echo "database migration" ;;
    docs/superpowers/specs/* | docs/superpowers/plans/*) echo "design doc or plan" ;;
    *) is_manifest "$1" && echo "dependencies or build setup" ;;
  esac
  return 0
}

app_paths=$(app_list | cut -d' ' -f2)
in_app() {
  local p
  for p in $app_paths; do
    if [ "$p" = . ]; then # an app at the repo root: everything but dot-files and what the pipeline ships
      case "$1" in .* | ai/* | templates/* | docs/* | e2e/* | perf/* | k8s/*) ;; *) return 0 ;; esac
    else
      case "$1" in "$p"/*) return 0 ;; esac
    fi
  done
  return 1
}
# App code and API contracts: what a design doc has to cover. Dependency update bots change
# manifests and Dockerfiles, and guarded paths have their own label, so those don't count.
needs_design() {
  if is_doc "$1" || is_test "$1"; then return 1; fi
  case "$1" in api/*) return 0 ;; esac
  if is_manifest "$1" || is_dockerfile "$1" || is_guarded "$1"; then return 1; fi
  in_app "$1"
}

files=0
lines=0
tests=0
code=0
problems=""
test_files=""
specs=""
designed=""
while IFS=$'\t' read -r added deleted file; do
  [ -n "$file" ] || continue
  if [ -f "$file" ]; then
    if is_test "$file"; then test_files="$test_files$file"$'\n'; fi
    case "$file" in
      docs/superpowers/specs/TEMPLATE*.md | docs/superpowers/specs/README.md) ;;
      docs/superpowers/specs/*.md) specs="$specs$file"$'\n' ;;
    esac
  fi
  if [ -z "$designed" ] && needs_design "$file"; then designed=$file; fi
  [ "$lane" != full ] || continue

  why=$(beyond_middle "$file")
  if [ -z "$why" ] && [ "$lane" = fast ]; then why=$(beyond_fast "$file"); fi
  if [ -n "$why" ]; then
    problems="$problems  ✗ $file: $why"$'\n'
    continue
  fi
  if is_test "$file"; then
    tests=$((tests + 1))
    continue
  fi
  is_doc "$file" && continue
  code=1
  files=$((files + 1))
  # Binary files show "-" in --numstat: count them as one line.
  case "$added" in '' | *[!0-9]*) added=1 ;; esac
  case "$deleted" in '' | *[!0-9]*) deleted=0 ;; esac
  lines=$((lines + added + deleted))
done < <(git diff --numstat --no-renames "$base" HEAD)

if [ "$lane" != full ]; then
  info "The $lane lane: $files file(s) and $lines line(s) changed outside tests and docs (limits: $max_files files, $max_lines lines); $tests test file(s) changed."
  [ "$files" -le "$max_files" ] || problems="$problems  ✗ $files files changed (limit $max_files)"$'\n'
  [ "$lines" -le "$max_lines" ] || problems="$problems  ✗ $lines lines changed (limit $max_lines)"$'\n'
  if [ "$code" -eq 1 ] && [ "$tests" -eq 0 ]; then
    problems="$problems  ✗ no test changed: add the test that fails without this change"$'\n'
  fi
fi
if [ "$lane" = middle ]; then
  case "$labels" in
    *",$API_BREAKING_LABEL,"*) problems="$problems  ✗ breaking API change ('$API_BREAKING_LABEL' label)"$'\n' ;;
  esac
fi

# ---------------------------------------------------------------------------
# The design doc and its acceptance criteria (middle lane and full workflow).
naming_tests() { # <AC id>: the changed tests that name it, each as "file:line" of its first mention
  local f n
  while IFS= read -r f; do
    [ -n "$f" ] || continue
    n=$(grep -anE -m1 "$1([^0-9]|\$)" "$f" | cut -d: -f1 || true)
    [ -z "$n" ] || echo "$f:$n"
  done <<<"$test_files"
}
# The criteria of a design doc with the tests that name them, for the human who reviews the
# request: in the log, and on GitHub also in the run's summary.
coverage_table() { # <design doc> <rows: id, criterion and tests, separated by $sep>
  local id text tests
  echo "  Criteria and the tests that name them:"
  while IFS=$sep read -r id text tests; do
    [ -n "$id" ] || continue
    printf '    %s  %s\n          %s\n' "$id" "$text" "$tests"
  done <<<"$2"
  [ -n "${GITHUB_STEP_SUMMARY:-}" ] || return 0
  {
    printf '### Acceptance criteria and their tests\n\n%s\n\n| Criterion | Tests |\n|---|---|\n' "\`$1\`"
    while IFS=$sep read -r id text tests; do
      [ -n "$id" ] || continue
      printf '| **%s** %s | %s |\n' "$id" "${text//|/\\|}" "${tests//|/\\|}"
    done <<<"$2"
    echo
  } >>"$GITHUB_STEP_SUMMARY"
}

sep=$'\037' # the unit separator: not whitespace, so an empty field stays a field
gaps=""
if [ "$lane" != fast ] && [ -n "$designed" ]; then
  approved=""
  while IFS= read -r spec; do
    [ -n "$spec" ] || continue
    case "$(grep -m1 -E '^Status:' "$spec" | sed 's/^Status:[[:space:]]*//' || true)" in Approved*) ;; *) continue ;; esac
    # An earlier design that a later one replaces, in part or in whole, is not this change's design.
    if grep -qE '^Superseded by:[[:space:]]*[^[:space:]]' "$spec"; then continue; fi
    doc_lane=$(lower "$(grep -m1 -iE '^Lane:' "$spec" | sed 's/^[^:]*:[[:space:]]*//' || true)")
    case "$lane:$doc_lane" in
      full:middle*)
        gaps="$gaps  ✗ $spec is a middle-lane design doc: add the '$MIDDLE_LANE_LABEL' label, or write the full design doc"$'\n'
        continue
        ;;
    esac
    approved="$approved$spec"$'\n'
    named=0
    manual=""
    rows=""
    while IFS= read -r line; do
      id=$(printf '%s\n' "$line" | grep -oE 'AC-[0-9]+' | sed -n 1p || true)
      [ -n "$id" ] || continue
      # The criterion's own words: the line without its list mark, its id and the (manual) mark.
      text=${line#*"$id"}
      text=$(printf '%s\n' "$text" | sed -E 's/^[*_:.) ]*//; s/^\([Mm][Aa][Nn][Uu][Aa][Ll]\)[*_:. ]*//' || true)
      if printf '%s\n' "$line" | grep -qiE "${id}[*_]*[[:space:]]*\(manual\)"; then
        manual="$manual $id"
        found="checked by hand: the result goes in the pull/merge request"
      else
        found=$(naming_tests "$id" | tr '\n' ' ' | sed 's/ $//' || true)
        if [ -n "$found" ]; then
          named=$((named + 1))
        else
          gaps="$gaps  ✗ $spec: no test in this pull/merge request names $id"$'\n'
          found="✗ no test"
        fi
      fi
      rows="$rows$id$sep$text$sep$found"$'\n'
    done < <(section_body "$spec" "Acceptance criteria")
    if [ "$named" -eq 0 ] && [ -z "$manual" ]; then
      gaps="$gaps  ✗ $spec: no acceptance criteria found (write them as AC-1, AC-2, ...)"$'\n'
    fi
    info "Design doc $spec: $named acceptance criteria named in tests${manual:+; checked by hand, so put the results in the pull/merge request:$manual}."
    [ -z "$rows" ] || coverage_table "$spec" "$rows"
  done <<<"$specs"
  if [ -z "$approved" ] && [ -z "$gaps" ]; then
    gaps="  ✗ $designed changed, but this pull/merge request has no design doc with 'Status: Approved' in docs/superpowers/specs/"$'\n'
  fi
elif [ "$lane" = full ]; then
  info "No app code or API contract changed: no design doc needed."
fi

printf '%s%s' "$problems" "$gaps"
if [ -n "$problems" ]; then
  fail "This change doesn't fit the $lane lane. Remove the '$label' label and use $next, or make the change smaller.$(label_note)"
fi
if [ -n "$gaps" ]; then
  message="A change to app code or an API contract needs its approved design doc, and a changed test must name each acceptance criterion (AC-n in the test's name or a comment; a criterion that can only be checked by hand is marked '(manual)' in the doc). A small change can use the fast lane ('$FAST_LANE_LABEL' label).$(label_note)"
  if [ "${DESIGN_DOC_MISSING:-fail}" = warn ]; then warn "$message"; else fail "$message"; fi
fi
if [ "$lane" != full ]; then info "Fits the $lane lane."; fi
