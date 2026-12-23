#!/usr/bin/env bash
# Mutation testing: makes small changes to the code ("mutants") and checks that the tests notice.
# Catches tests that run code without really checking it (common in AI-written tests).
#   Java: PIT (pitest-maven / gradle-pitest-plugin), threshold in the build file
#   Node: Stryker (stryker.config.json), thresholds.break
# Stryker runs incrementally: unchanged code reuses earlier results (CI caches them).
# PIT has no incremental mode of its own (since 1.23.0 that needs a separate plugin), so on a
# pull/merge request a Maven app is mutated only in the classes the change touches
# (-DtargetClasses), with every test of the app. The threshold then applies to those classes. The
# whole app is mutated when that could hide a weaker test suite: the change modifies or removes a
# test, or touches anything else in the app (the build file, resources). Also on every other run
# (the main branch), with MUTATION_SCOPE=all, for Gradle apps (the plugin takes no such option
# from the command line), and when pom.xml sets targetClasses itself.
# Apps the change doesn't touch are left out (selected_apps in lib.sh).
. "$(dirname "$0")/lib.sh"

if [ "${MUTATION_TESTING:-true}" != true ]; then
  info "Mutation testing is off (MUTATION_TESTING in pipeline.env)."
  exit 0
fi

only=${1:-}
if [ -n "$only" ]; then apps=$(app_list); else apps=$(selected_apps); fi

base=""
if [ "${MUTATION_SCOPE:-changed}" = changed ]; then base=$(pr_merge_base); fi

# pit_scope <app path>: sets pit_classes to the globs of the changed classes ("" when none), or
# pit_whole to the reason the whole app has to be mutated.
pit_scope() {
  local status file rel
  pit_classes="" pit_whole=""
  if [ -z "$base" ]; then
    pit_whole="not a pull/merge request, or MUTATION_SCOPE=all"
    return 0
  fi
  if grep -q '<targetClasses>' "$1/pom.xml"; then
    pit_whole="pom.xml sets targetClasses"
    return 0
  fi
  while IFS=$'\t' read -r status file; do
    [ -n "$file" ] || continue
    case "/$file" in
      *.md) ;;
      */src/test/*)
        case "$status" in
          A*) ;;
          *) pit_whole="$file, a test, was changed or removed"; return 0 ;;
        esac
        ;;
      */src/main/java/*.java | */src/main/kotlin/*.kt)
        case "$status" in D*) continue ;; esac
        rel=${file##*src/main/java/}
        rel=${rel##*src/main/kotlin/}
        rel=${rel%.*}
        pit_classes="$pit_classes${pit_classes:+,}${rel//\//.}*"
        ;;
      *) pit_whole="$file changed"; return 0 ;;
    esac
  done < <(git diff --name-status --no-renames "$base" HEAD -- "$1")
  return 0
}

while read -r name path; do
  [ -n "$name" ] || continue
  if [ -n "$only" ] && [ "$name" != "$only" ]; then continue; fi
  tool=$(java_tool "$path")

  if [ "$tool" = maven ]; then
    if grep -q '<artifactId>pitest-maven</artifactId>' "$path/pom.xml"; then
      pit_scope "$path"
      pit_run=true
      if [ -n "$pit_whole" ]; then
        info "PIT mutation testing: $name (the whole app: $pit_whole)"
        pit_args=()
      elif [ -z "$pit_classes" ]; then
        info "PIT mutation testing: $name has no changed class to mutate."
        pit_run=false
        pit_args=()
      else
        info "PIT mutation testing: $name (the changed classes: $pit_classes)"
        pit_args=("-DtargetClasses=$pit_classes" -DfailWhenNoMutations=false)
      fi
      if [ "$pit_run" = true ]; then
        (
          cd "$path" || exit 1
          chmod +x mvnw 2>/dev/null || true
          ./mvnw -B -ntp test-compile org.pitest:pitest-maven:mutationCoverage ${pit_args[@]+"${pit_args[@]}"}
        )
      fi
    else
      quality_gap "$name: PIT is not configured (templates/java/pom-quality.xml)."
    fi
  elif [ "$tool" = gradle ]; then
    if grep -qs 'info.solidsoft.pitest' "$path"/build.gradle*; then
      info "PIT mutation testing: $name"
      (
        cd "$path" || exit 1
        chmod +x gradlew 2>/dev/null || true
        ./gradlew pitest --no-daemon
      )
    else
      quality_gap "$name: gradle-pitest-plugin (info.solidsoft.pitest) is not configured."
    fi
  fi

  if [ -f "$path/package.json" ]; then
    if ls "$path"/stryker.conf* "$path"/stryker.config.* >/dev/null 2>&1; then
      info "Stryker mutation testing: $name"
      (
        cd "$path" || exit 1
        node_install
        node_bin stryker run
      )
    else
      quality_gap "$name: Stryker is not configured (templates/node/stryker.config.json)."
    fi
  fi
done <<<"$apps"
