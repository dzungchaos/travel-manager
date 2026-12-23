#!/usr/bin/env bash
# One-time GitHub configuration. Run from the repo root after `gh auth login` and the first push:
#   bash pipeline/setup-github.sh
# Safe to re-run.
set -euo pipefail
cd "$(dirname "$0")/.."
# shellcheck source=pipeline/config.env
. pipeline/config.env

command -v gh >/dev/null || { echo "GitHub CLI not found. Run pipeline/bootstrap first."; exit 1; }
REPO=$(gh repo view --json nameWithOwner -q .nameWithOwner)
echo "Configuring $REPO"

echo
echo "1) Workflow token: read-only by default"
gh api -X PUT "repos/$REPO/actions/permissions/workflow" \
  -f default_workflow_permissions=read -F can_approve_pull_request_reviews=false >/dev/null && echo "   done"

echo "2) Dependabot alerts and security updates"
gh api -X PUT "repos/$REPO/vulnerability-alerts" >/dev/null 2>&1 && echo "   alerts on" || echo "   could not enable alerts (skipped)"
gh api -X PUT "repos/$REPO/automated-security-fixes" >/dev/null 2>&1 && echo "   security updates on" || echo "   could not enable security updates (skipped)"

echo "3) Labels: $APPROVAL_LABEL, $API_BREAKING_LABEL, $FAST_LANE_LABEL, $MIDDLE_LANE_LABEL"
gh label create "$APPROVAL_LABEL" --color B60205 --description "A human reviewed changes to protected pipeline files" --force >/dev/null && echo "   done"
gh label create "$API_BREAKING_LABEL" --color D93F0B --description "A human accepted a breaking API change (with a versioning plan)" --force >/dev/null && echo "   $API_BREAKING_LABEL done"
gh label create "$FAST_LANE_LABEL" --color 0E8A16 --description "Small change that skipped the design steps; CI checks it stays small" --force >/dev/null && echo "   $FAST_LANE_LABEL done"
gh label create "$MIDDLE_LANE_LABEL" --color 1D76DB --description "Contained change with a short design doc and one design review; CI checks it stays contained" --force >/dev/null && echo "   $MIDDLE_LANE_LABEL done"

echo "4) Protect main: PR required, 'All checks passed' required, no force-push or deletion"
ruleset=$(mktemp)
cat >"$ruleset" <<'JSON'
{
  "name": "Protect main",
  "target": "branch",
  "enforcement": "active",
  "conditions": { "ref_name": { "include": ["~DEFAULT_BRANCH"], "exclude": [] } },
  "rules": [
    { "type": "deletion" },
    { "type": "non_fast_forward" },
    { "type": "pull_request", "parameters": {
        "required_approving_review_count": 0, "dismiss_stale_reviews_on_push": true,
        "require_code_owner_review": false, "require_last_push_approval": false,
        "required_review_thread_resolution": true } },
    { "type": "required_status_checks", "parameters": {
        "strict_required_status_checks_policy": true,
        "required_status_checks": [{ "context": "All checks passed" }] } }
  ]
}
JSON
existing=$(gh api "repos/$REPO/rulesets" --jq '.[] | select(.name=="Protect main") | .id' 2>/dev/null || true)
if [ -n "$existing" ]; then method=PUT; path="repos/$REPO/rulesets/$existing"; else method=POST; path="repos/$REPO/rulesets"; fi
if gh api -X "$method" "$path" --input "$ruleset" >/dev/null 2>&1; then
  echo "   done (approvals = 0 because you can't approve your own PR; raise it when teammates join)"
else
  echo "   FAILED: rulesets on PRIVATE repos need GitHub Pro or Team. Always merge through PRs anyway."
fi
rm -f "$ruleset"

echo
echo "5) Kubernetes credentials (repository secrets). Use a kubeconfig that can only deploy to one namespace."
for target in STAGING PRODUCTION; do
  read -r -p "   Path to the $target kubeconfig file (Enter to skip): " kc
  if [ -n "$kc" ] && [ -f "$kc" ]; then
    base64 <"$kc" | tr -d '\n' | gh secret set "KUBE_CONFIG_$target" --repo "$REPO" && echo "   KUBE_CONFIG_$target saved"
  fi
done

echo
echo "6) Smoke-test URLs (repository variables), checked after each deploy"
for target in STAGING PRODUCTION; do
  read -r -p "   Space-separated $target health URLs (Enter to skip): " urls
  if [ -n "$urls" ]; then gh variable set "${target}_SMOKE_URLS" --repo "$REPO" --body "$urls" && echo "   saved"; fi
done

read -r -p "   Staging base URL for end-to-end tests and the ZAP scan, e.g. https://staging.example.com (Enter to skip): " surl
if [ -n "$surl" ]; then gh variable set STAGING_URL --repo "$REPO" --body "$surl" && echo "   STAGING_URL saved"; fi

echo
echo "7) Optional: SonarQube quality gate"
echo "   Create one project per app with key <repo-name>-<app> (SonarQube Cloud: free for up to 50k lines of private code)."
read -r -p "   SonarQube token (Enter to skip): " stoken
if [ -n "$stoken" ]; then
  printf '%s' "$stoken" | gh secret set SONAR_TOKEN --repo "$REPO" && echo "   SONAR_TOKEN saved"
  read -r -p "   SonarQube Cloud organization key (Enter if self-hosted): " sorg
  if [ -n "$sorg" ]; then gh variable set SONAR_ORGANIZATION --repo "$REPO" --body "$sorg" && echo "   saved"; fi
  read -r -p "   SonarQube URL (Enter for https://sonarcloud.io): " shost
  if [ -n "$shost" ]; then gh variable set SONAR_HOST_URL --repo "$REPO" --body "$shost" && echo "   saved"; fi
fi

echo
echo "8) Optional: AI agent in GitHub (@claude in issues and PRs)"
echo "   In Claude Code run /install-github-app, then: gh variable set ENABLE_CLAUDE_AGENT --body true"
echo
echo "Done. Check Settings > Rules and Settings > Secrets and variables > Actions."
