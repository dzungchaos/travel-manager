#!/usr/bin/env bash
# SonarQube quality gate: bugs, code smells, duplication, complexity, security hotspots.
# Run right after the build (it reuses compiled classes and coverage reports):
#   scan-sonar.sh java   after check-java.sh
#   scan-sonar.sh node   after check-node.sh
# Skipped when SONAR_TOKEN is not set. Fails when the project's quality gate fails.
# One SonarQube project per app, key "<SONAR_PROJECT_PREFIX>-<app>" (create them first).
. "$(dirname "$0")/lib.sh"

kind=${1:-all}
if [ -z "${SONAR_TOKEN:-}" ]; then
  info "SONAR_TOKEN is not set: SonarQube analysis skipped (see README, 'SonarQube')."
  exit 0
fi
export SONAR_TOKEN

prefix=${SONAR_PROJECT_PREFIX:-$(lower "$(basename "$REPO_ROOT")")}
common=("-Dsonar.host.url=${SONAR_HOST_URL:-https://sonarcloud.io}" "-Dsonar.qualitygate.wait=true")
if [ -n "${SONAR_ORGANIZATION:-}" ]; then common+=("-Dsonar.organization=$SONAR_ORGANIZATION"); fi

apps=$(selected_apps)
while read -r name path; do
  [ -n "$name" ] || continue
  key="$prefix-$name"
  tool=$(java_tool "$path")

  if [ "$tool" = maven ] && { [ "$kind" = java ] || [ "$kind" = all ]; }; then
    info "SonarQube: $key (Maven)"
    (cd "$path" && ./mvnw -B -ntp org.sonarsource.scanner.maven:sonar-maven-plugin:sonar \
      "-Dsonar.projectKey=$key" "${common[@]}")
  elif [ "$tool" = gradle ] && { [ "$kind" = java ] || [ "$kind" = all ]; }; then
    if grep -qs 'org.sonarqube' "$path"/build.gradle*; then
      info "SonarQube: $key (Gradle)"
      (cd "$path" && ./gradlew sonar --no-daemon "-Dsonar.projectKey=$key" "${common[@]}")
    else
      warn "$name: add the org.sonarqube Gradle plugin to analyze it with SonarQube."
    fi
  fi

  if [ -f "$path/package.json" ] && [ -z "$tool" ] && { [ "$kind" = node ] || [ "$kind" = all ]; }; then
    info "SonarQube: $key (JavaScript/TypeScript)"
    lcov=()
    if [ -f "$path/coverage/lcov.info" ]; then lcov=("-Dsonar.javascript.lcov.reportPaths=coverage/lcov.info"); fi
    (cd "$path" && npx --yes @sonar/scan@5.1.0 "-Dsonar.projectKey=$key" -Dsonar.sources=. \
      "-Dsonar.exclusions=node_modules/**,dist/**,coverage/**,reports/**" ${lcov[@]+"${lcov[@]}"} "${common[@]}")
  fi
done <<<"$apps"
