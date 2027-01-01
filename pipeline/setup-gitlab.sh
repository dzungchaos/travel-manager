#!/usr/bin/env bash
# One-time GitLab configuration. Run from the repo root after `glab auth login` and the first push:
#   bash pipeline/setup-gitlab.sh
# Works on GitLab Free. Safe to re-run.
set -euo pipefail
cd "$(dirname "$0")/.."
# shellcheck source=pipeline/config.env
. pipeline/config.env

command -v glab >/dev/null || { echo "GitLab CLI (glab) not found. Run pipeline/bootstrap first."; exit 1; }
echo "Configuring the GitLab project for this folder"

echo
echo "1) Merge requests: pipeline must succeed, all threads resolved"
glab api -X PUT "projects/:id" \
  -f only_allow_merge_if_pipeline_succeeds=true \
  -f only_allow_merge_if_all_discussions_are_resolved=true >/dev/null && echo "   done"

echo "2) Protect main: nobody pushes directly, Developers+ merge through MRs"
glab api -X DELETE "projects/:id/protected_branches/main" >/dev/null 2>&1 || true
glab api -X POST "projects/:id/protected_branches" \
  -f name=main -f push_access_level=0 -f merge_access_level=30 -f allow_force_push=false >/dev/null && echo "   done"

echo "3) Labels: $APPROVAL_LABEL, $API_BREAKING_LABEL, $FAST_LANE_LABEL, $MIDDLE_LANE_LABEL"
glab label create --name "$APPROVAL_LABEL" --color "#B60205" \
  --description "A human reviewed changes to protected pipeline files" >/dev/null 2>&1 && echo "   done" || echo "   already exists"
glab label create --name "$API_BREAKING_LABEL" --color "#D93F0B" \
  --description "A human accepted a breaking API change (with a versioning plan)" >/dev/null 2>&1 && echo "   $API_BREAKING_LABEL done" || echo "   $API_BREAKING_LABEL already exists"
glab label create --name "$FAST_LANE_LABEL" --color "#0E8A16" \
  --description "Small change that skipped the design steps; CI checks it stays small" >/dev/null 2>&1 && echo "   $FAST_LANE_LABEL done" || echo "   $FAST_LANE_LABEL already exists"
glab label create --name "$MIDDLE_LANE_LABEL" --color "#1D76DB" \
  --description "Contained change with a short design doc and one design review; CI checks it stays contained" >/dev/null 2>&1 && echo "   $MIDDLE_LANE_LABEL done" || echo "   $MIDDLE_LANE_LABEL already exists"

echo
echo "4) Weekly scan: a pipeline schedule on main (Mondays 04:17 UTC)"
schedules=$(glab api "projects/:id/pipeline_schedules" 2>/dev/null || true)
if grep -Eq '"description": *"Weekly scan"' <<<"$schedules"; then
  echo "   already exists"
elif glab api -X POST "projects/:id/pipeline_schedules" -f description="Weekly scan" -f ref=main \
  -f cron="17 4 * * 1" -f cron_timezone=UTC >/dev/null 2>&1; then
  echo "   done"
else
  echo "   FAILED: create it by hand (Build > Pipeline schedules: branch main, once a week, no variables)"
fi

echo
echo "5) Staging: the pipelines that wait for it deploy in the order of their commits"
# The job "staging" in .gitlab-ci.yml holds the resource group "staging". GitLab creates the group
# with the first pipeline that has the job, and only then lets its order be set.
if glab api -X PUT "projects/:id/resource_groups/staging" -f process_mode=oldest_first >/dev/null 2>&1; then
  echo "   done"
else
  echo "   not yet: GitLab has no resource group \"staging\" before the first pipeline on main that builds images."
  echo "   Run this script again after that pipeline (until then, waiting pipelines deploy in no fixed order)."
fi

echo
echo "6) Kubernetes credentials (masked, protected CI/CD variables)."
echo "   Use a kubeconfig that can only deploy to one namespace."
for target in STAGING PRODUCTION; do
  read -r -p "   Path to the $target kubeconfig file (Enter to skip): " kc
  if [ -n "$kc" ] && [ -f "$kc" ]; then
    value=$(base64 <"$kc" | tr -d '\n')
    glab variable set "KUBE_CONFIG_$target" "$value" --masked --protected >/dev/null && echo "   KUBE_CONFIG_$target saved"
  fi
done

echo
echo "7) Smoke-test URLs, checked after each deploy"
for target in STAGING PRODUCTION; do
  read -r -p "   Space-separated $target health URLs (Enter to skip): " urls
  if [ -n "$urls" ]; then glab variable set "${target}_SMOKE_URLS" "$urls" >/dev/null && echo "   saved"; fi
done

read -r -p "   Staging base URL for end-to-end tests and the ZAP scan, e.g. https://staging.example.com (Enter to skip): " surl
if [ -n "$surl" ]; then glab variable set STAGING_URL "$surl" >/dev/null && echo "   STAGING_URL saved"; fi

echo
echo "8) Optional: SonarQube quality gate"
echo "   Create one project per app with key <repo-name>-<app> (SonarQube Cloud: free for up to 50k lines of private code)."
read -r -p "   SonarQube token (Enter to skip): " stoken
if [ -n "$stoken" ]; then
  glab variable set SONAR_TOKEN "$stoken" --masked >/dev/null && echo "   SONAR_TOKEN saved"
  read -r -p "   SonarQube Cloud organization key (Enter if self-hosted): " sorg
  if [ -n "$sorg" ]; then glab variable set SONAR_ORGANIZATION "$sorg" >/dev/null && echo "   saved"; fi
  read -r -p "   SonarQube URL (Enter for https://sonarcloud.io): " shost
  if [ -n "$shost" ]; then glab variable set SONAR_HOST_URL "$shost" >/dev/null && echo "   saved"; fi
fi

echo
echo "9) Optional: AI agent in GitLab CI (Claude Code, beta)"
echo "   Add a masked variable ANTHROPIC_API_KEY and a variable ENABLE_CLAUDE_AGENT=true,"
echo "   then run a pipeline from Build > Pipelines > Run pipeline with AI_FLOW_INPUT set to your task."
echo
echo "Done. Check Settings > Repository > Protected branches and Settings > CI/CD > Variables."
