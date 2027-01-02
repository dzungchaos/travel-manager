#!/usr/bin/env bash
# For EXISTING projects: records the secrets and vulnerabilities that are already there, so
# CI fails only on new ones. Run once when adopting the pipeline, then fix the backlog over time.
#   bash pipeline/baseline.sh
# With Java apps, build them (pipeline/check-java.sh) and run it again: the libraries inside a jar are
# seen only once the jar exists. A second run adds only what the files below don't accept yet.
# Writes .gitleaksignore, .trivyignore and .grype.yaml (protected files: review them, then
# commit with PIPELINE_ALLOW_PROTECTED=1).
. "$(dirname "$0")/lib.sh"

for tool in gitleaks trivy grype jq; do
  has "$tool" || fail "$tool is required. Run pipeline/bootstrap.sh (or .ps1) first."
done

apps=$(app_list)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
today=$(date +%Y-%m-%d)
# Accepted vulnerabilities expire after 90 days, so CI fails again until each is fixed or re-approved.
expiry=""
if has node; then
  expiry="exp:$(node -e 'console.log(new Date(Date.now()+90*864e5).toISOString().slice(0,10))')"
fi

# --- Secrets -----------------------------------------------------------------
info "Scanning git history for existing secrets"
gitleaks git --redact --report-format json --report-path "$tmp/leaks.json" --exit-code 0 . >/dev/null
leaks=$(jq 'length' "$tmp/leaks.json")
if [ "$leaks" -gt 0 ]; then
  {
    echo "# Added by pipeline/baseline.sh on $today: $leaks secret(s) already in git history."
    echo "# ROTATE each of these secrets (they are public to anyone with repo access), then delete its line."
    jq -r '.[].Fingerprint' "$tmp/leaks.json"
  } >>.gitleaksignore
  warn "$leaks existing secret(s) recorded in .gitleaksignore. Rotate them!"
else
  info "No secrets found in history."
fi

# --- Vulnerabilities ------------------------------------------------------------
info "Scanning dependencies for existing HIGH/CRITICAL vulnerabilities"
trivy fs --scanners vuln --severity HIGH,CRITICAL --ignore-unfixed --skip-dirs '**/node_modules' \
  --format json --output "$tmp/vulns.json" --exit-code 0 . >/dev/null
jq -r '[.Results[]?.Vulnerabilities[]?.VulnerabilityID] | unique | .[]' "$tmp/vulns.json" >"$tmp/ids.txt"
vulns=$(grep -c . "$tmp/ids.txt" || true)
if [ "$vulns" -gt 0 ]; then
  {
    echo "# Added by pipeline/baseline.sh on $today: $vulns known vulnerability(ies) at adoption."
    echo "# Each entry expires after 90 days, so CI fails again until it is fixed or re-approved."
    sed "s/\$/${expiry:+ $expiry}/" "$tmp/ids.txt"
  } >>.trivyignore
  warn "$vulns existing vulnerability(ies) recorded in .trivyignore (expire in 90 days)."
else
  info "No HIGH/CRITICAL vulnerabilities with fixes found."
fi

# --- Vulnerabilities, second database (Grype) -------------------------------------
info "Scanning dependencies with Grype for existing HIGH/CRITICAL vulnerabilities"
grype dir:. --only-fixed --exclude './**/node_modules/**' -o json >"$tmp/grype.json" 2>/dev/null || true
jq -r '[.matches[]? | select(.vulnerability.severity == "High" or .vulnerability.severity == "Critical") | .vulnerability.id] | unique | .[]' \
  "$tmp/grype.json" >"$tmp/grype-ids.txt"
gvulns=$(grep -c . "$tmp/grype-ids.txt" || true)
if [ "$gvulns" -gt 0 ]; then
  [ -f .grype.yaml ] || echo "ignore:" >.grype.yaml
  {
    echo "  # Added by pipeline/baseline.sh on $today: known at adoption. Fix them, then delete these lines."
    echo "  # Each entry expires after its exp: date (pipeline/scan-grype.sh), so CI fails again until"
    echo "  # it is fixed or re-approved."
    sed -e 's/^/  - vulnerability: /' -e "s/\$/${expiry:+ # $expiry}/" "$tmp/grype-ids.txt"
  } >>.grype.yaml
  warn "$gvulns existing vulnerability(ies) recorded in .grype.yaml (expire in 90 days)."
else
  info "Grype found no HIGH/CRITICAL vulnerabilities with fixes."
fi

# CI also scans the built jars (scan-grype.sh --built), so what is in them belongs in the baseline.
unbuilt=""
while read -r name path; do
  [ -n "$name" ] || continue
  out=$(java_out "$path")
  if [ -n "$out" ] && [ ! -d "$out" ]; then unbuilt="$unbuilt $name"; fi
done <<<"$apps"
[ -z "$unbuilt" ] ||
  warn "Not built yet, so the libraries inside their jars are not in this baseline:$unbuilt. CI scans those jars. Run 'bash pipeline/check-java.sh', then this script again: it adds only what is new."

info "Done. Review .gitleaksignore, .trivyignore and .grype.yaml, then commit them."
