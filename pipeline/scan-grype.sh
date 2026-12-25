#!/usr/bin/env bash
# Second CVE scanner (Grype, Anchore's vulnerability database), next to Trivy. Two databases miss
# fewer CVEs than one. Fails on HIGH or CRITICAL vulnerabilities that have a fix.
# Accepted risks go in .grype.yaml (pipeline/baseline.sh writes it for existing projects). An entry
# whose first line ends in "# exp:YYYY-MM-DD" stops counting after that day, as in .trivyignore:
# Grype has no expiry of its own, so it then reads a copy of the file without the expired entries.
#   scan-grype.sh           dependencies declared in the repository (lockfiles, pom.xml, Gradle files)
#   scan-grype.sh --built   the Java apps' built jars; run it after check-java.sh. Grype can't resolve
#                           transitive Maven/Gradle dependencies (e.g. Tomcat) from pom.xml alone.
. "$(dirname "$0")/lib.sh"

has grype || missing_tool grype

grype_config=""
if [ -f .grype.yaml ] && grep -qE '#[[:space:]]*exp:[0-9]{4}-[0-9]{2}-[0-9]{2}' .grype.yaml; then
  tmp=$(mktemp -d)
  trap 'rm -rf "$tmp"' EXIT
  awk -v today="$(date +%Y-%m-%d)" -v expired="$tmp/expired" '
    /^[[:space:]]*-[[:space:]]/ { # the first line of an entry
      skip = 0
      if (match($0, /#[[:space:]]*exp:[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]/) &&
        substr($0, RSTART + RLENGTH - 10, 10) "" < today "") {
        skip = 1
        print > expired
      }
    }
    /^[^[:space:]#-]/ { skip = 0 } # the next top-level key
    !skip' .grype.yaml >"$tmp/grype.yaml"
  if [ -s "$tmp/expired" ]; then
    warn "$(grep -c . "$tmp/expired") accepted vulnerability(ies) in .grype.yaml are past their exp: date and count again. Fix them, or have a human renew the date:"
    sed 's/^[[:space:]]*-[[:space:]]*/    /' "$tmp/expired"
    grype_config="$tmp/grype.yaml"
  fi
fi

if [ "${1:-}" != --built ]; then
  info "Grype: scanning dependencies for HIGH/CRITICAL vulnerabilities"
  # Left out: node_modules (the lockfile is scanned), and the folders in which .gitlab-ci.yml keeps
  # the pipeline's own tools and the CI caches inside the project. Those are not the project's
  # dependencies; the Maven ones are scanned in the built jars (--built).
  grype dir:. --fail-on high --only-fixed --exclude './**/node_modules/**' \
    --exclude './.mise/**' --exclude './.m2/**' --exclude './.npm/**' --exclude './.grype-db/**' \
    ${grype_config:+-c "$grype_config"}
  exit 0
fi

apps=$(selected_apps)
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
  grype "dir:$out" --fail-on high --only-fixed ${grype_config:+-c "$grype_config"} || rc=1
done <<<"$apps"
exit "$rc"
