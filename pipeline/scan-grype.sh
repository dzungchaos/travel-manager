#!/usr/bin/env bash
# Second CVE scanner (Grype, Anchore's vulnerability database), next to Trivy. Two databases miss
# fewer CVEs than one. Fails on HIGH or CRITICAL vulnerabilities that have a fix.
# Accepted risks go in .grype.yaml (pipeline/baseline.sh writes it for existing projects).
#   scan-grype.sh           dependencies declared in the repository (lockfiles, pom.xml, Gradle files)
#   scan-grype.sh --built   the Java apps' built jars; run it after check-java.sh. Grype can't resolve
#                           transitive Maven/Gradle dependencies (e.g. Tomcat) from pom.xml alone.
. "$(dirname "$0")/lib.sh"

has grype || missing_tool grype

if [ "${1:-}" != --built ]; then
  info "Grype: scanning dependencies for HIGH/CRITICAL vulnerabilities"
  grype dir:. --fail-on high --only-fixed --exclude './**/node_modules/**'
  exit 0
fi

apps=$(app_list)
rc=0
while read -r name path; do
  [ -n "$name" ] || continue
  case "$(java_tool "$path")" in
    maven) out="$path/target" ;;
    gradle) out="$path/build/libs" ;;
    *) continue ;;
  esac
  [ -d "$out" ] || fail "$name: no build output in $out. Run pipeline/check-java.sh first."
  info "Grype: scanning $name's built jars ($out) for HIGH/CRITICAL vulnerabilities"
  grype "dir:$out" --fail-on high --only-fixed || rc=1
done <<<"$apps"
exit "$rc"
