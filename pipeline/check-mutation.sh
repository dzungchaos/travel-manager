#!/usr/bin/env bash
# Mutation testing: makes small changes to the code ("mutants") and checks that the tests notice.
# Catches tests that run code without really checking it (common in AI-written tests).
#   Java: PIT (pitest-maven / gradle-pitest-plugin), threshold in the build file
#   Node: Stryker (stryker.config.json), thresholds.break
# Stryker runs incrementally: unchanged code reuses earlier results (CI caches them).
# PIT analyses the whole app: since PIT 1.23.0, incremental runs need a separate plugin.
. "$(dirname "$0")/lib.sh"

if [ "${MUTATION_TESTING:-true}" != true ]; then
  info "Mutation testing is off (MUTATION_TESTING in pipeline.env)."
  exit 0
fi

only=${1:-}
apps=$(app_list)

while read -r name path; do
  [ -n "$name" ] || continue
  if [ -n "$only" ] && [ "$name" != "$only" ]; then continue; fi
  tool=$(java_tool "$path")

  if [ "$tool" = maven ]; then
    if grep -q '<artifactId>pitest-maven</artifactId>' "$path/pom.xml"; then
      info "PIT mutation testing: $name"
      (
        cd "$path" || exit 1
        chmod +x mvnw 2>/dev/null || true
        ./mvnw -B -ntp test-compile org.pitest:pitest-maven:mutationCoverage
      )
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
