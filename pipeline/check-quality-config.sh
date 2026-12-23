#!/usr/bin/env bash
# Checks that every app actually has the quality tooling AGENTS.md requires, so a gate can't be
# skipped just by not configuring it. QUALITY_CONFIG_MISSING=fail (new) or warn (existing projects).
#   Java (Maven):  Spotless, JaCoCo, SpotBugs + Find Security Bugs, PMD, PIT (+ JUnit 5 plugin), ArchUnit test
#   Java (Gradle): the same tools, by plugin id
#   Node:          ESLint or oxlint, Stryker (+ config file), dependency-cruiser (+ config file)
#   Other apps:    a pipeline-check.sh (their own build, lint and tests), or nothing checks them
. "$(dirname "$0")/lib.sh"

apps=$(app_list)
count=0

while read -r name path; do
  [ -n "$name" ] || continue
  tool=$(java_tool "$path")

  if [ "$tool" = maven ]; then
    count=$((count + 1))
    for artifact in spotless-maven-plugin jacoco-maven-plugin spotbugs-maven-plugin findsecbugs-plugin \
      maven-pmd-plugin pitest-maven pitest-junit5-plugin archunit-junit5; do
      grep -q "<artifactId>$artifact</artifactId>" "$path/pom.xml" ||
        quality_gap "$name: pom.xml has no $artifact (copy it from templates/java/pom-quality.xml)."
    done
  elif [ "$tool" = gradle ]; then
    count=$((count + 1))
    build=$(cat "$path"/build.gradle* 2>/dev/null)
    for marker in com.diffplug.spotless jacoco com.github.spotbugs findsecbugs pmd info.solidsoft.pitest archunit; do
      printf '%s' "$build" | grep -q "$marker" ||
        quality_gap "$name: build.gradle has no '$marker' (same tools as templates/java/pom-quality.xml)."
    done
  fi
  if [ -n "$tool" ] && [ -d "$path/src/test" ]; then
    grep -rqs "com.tngtech.archunit" "$path/src/test" ||
      quality_gap "$name: no ArchUnit test found (copy templates/java/ArchitectureTest.java)."
  fi

  if [ -f "$path/package.json" ]; then
    count=$((count + 1))
    grep -qE '"(eslint|oxlint)"' "$path/package.json" ||
      quality_gap "$name: package.json has no linter (eslint or oxlint) dependency."
    grep -q '"@stryker-mutator/core"' "$path/package.json" ||
      quality_gap "$name: package.json has no @stryker-mutator/core (see templates/node/stryker.config.json)."
    ls "$path"/stryker.conf* "$path"/stryker.config.* >/dev/null 2>&1 ||
      quality_gap "$name: no Stryker config (copy templates/node/stryker.config.json)."
    grep -q '"dependency-cruiser"' "$path/package.json" ||
      quality_gap "$name: package.json has no dependency-cruiser (architecture rules)."
    ls "$path"/.dependency-cruiser.* >/dev/null 2>&1 ||
      quality_gap "$name: no dependency-cruiser config (copy templates/node/.dependency-cruiser.cjs)."
  elif [ -z "$tool" ] && [ -f "$path/pipeline-check.sh" ]; then
    count=$((count + 1))
  elif [ -z "$tool" ]; then
    quality_gap "$name: nothing checks this app. It has no pom.xml, build.gradle or package.json: give it a pipeline-check.sh that builds and tests it (copy templates/custom/pipeline-check.example.sh)."
  fi
done <<<"$apps"

if [ "$count" -eq 0 ]; then info "No apps found."; else info "Quality configuration checked for $count app build(s)."; fi
