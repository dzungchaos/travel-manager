#!/usr/bin/env bash
# Builds and tests every Java app (or one: check-java.sh <app-name>). On a pull/merge request:
# the apps the change touches (selected_apps in lib.sh).
# Runs the project's own build, so tests, coverage rules and format checks configured
# in pom.xml / build.gradle all apply.
. "$(dirname "$0")/lib.sh"

only=${1:-}
if [ -n "$only" ]; then apps=$(app_list); else apps=$(selected_apps); fi
count=0

while read -r name path; do
  [ -n "$name" ] || continue
  if [ -n "$only" ] && [ "$name" != "$only" ]; then continue; fi
  tool=$(java_tool "$path")
  [ -n "$tool" ] || continue
  count=$((count + 1))
  info "Java app '$name' ($tool) in $path"
  (
    cd "$path" || exit 1
    if [ -n "$JAVA_CHECK_CMD" ]; then
      bash -c "$JAVA_CHECK_CMD"
    elif [ "$tool" = maven ]; then
      [ -f mvnw ] || fail "$path has no Maven wrapper. Run 'mvn wrapper:wrapper' there and commit it."
      chmod +x mvnw 2>/dev/null || true
      ./mvnw -B -ntp verify
    else
      [ -f gradlew ] || fail "$path has no Gradle wrapper. Run 'gradle wrapper' there and commit it."
      chmod +x gradlew 2>/dev/null || true
      ./gradlew build --no-daemon
    fi
  )
done <<<"$apps"

[ "$count" -gt 0 ] || info "No Java apps to check."
