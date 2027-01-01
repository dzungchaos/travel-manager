#!/usr/bin/env bash
# AI token usage and estimated cost for this repository (the repo folder and its .worktrees/),
# per Claude Code session and per model, from Claude Code's local logs (via ccusage).
#   bash pipeline/ai-usage.sh                          last 30 days
#   bash pipeline/ai-usage.sh --since 2026-12-01       since a date (e.g. the design doc's date)
#   bash pipeline/ai-usage.sh --since 2026-12-01 --markdown   table for the PR's "AI usage" section
#   bash pipeline/ai-usage.sh --folder ../workspace    the sessions started in another folder
# Claude Code files a session under the folder it was started in, whatever it worked on.
# Cost is the API list-price estimate; on a subscription plan use it to compare features and lanes.
# Other AI tools: DO_NOT_TRACK=1 npx --yes ccusage@20.1.2 daily   (all agents ccusage detects)
. "$(dirname "$0")/lib.sh"

CCUSAGE_VERSION="20.1.2"
since=""
format="table"
folder=""
while [ $# -gt 0 ]; do
  case "$1" in
    --since)
      [ $# -ge 2 ] || fail "--since needs a date, e.g. --since 2026-12-01."
      since=$2
      shift 2
      ;;
    --since=*) since=${1#--since=}; shift ;;
    --markdown) format="markdown"; shift ;;
    --folder)
      [ $# -ge 2 ] || fail "--folder needs the folder Claude Code was started in."
      folder=$2
      shift 2
      ;;
    --folder=*) folder=${1#--folder=}; shift ;;
    -h | --help) sed -n '2,10p' "$0"; exit 0 ;;
    *) fail "Unknown option '$1'. Usage: ai-usage.sh [--since YYYY-MM-DD] [--markdown] [--folder <folder>]" ;;
  esac
done
has node || missing_tool node

if [ -z "$since" ]; then
  since=$(node -e 'const d = new Date(Date.now() - 30 * 864e5); console.log(d.toISOString().slice(0, 10))')
fi
printf '%s' "$since" | grep -Eq '^[0-9]{4}-?[0-9]{2}-?[0-9]{2}$' || fail "--since must be a date like 2026-12-01."
since=$(printf '%s' "$since" | sed -E 's/^([0-9]{4})-?([0-9]{2})-?([0-9]{2})$/\1-\2-\3/')

# Claude Code files its logs under a folder named after the project path; on Windows (Git Bash)
# that is the Windows path, e.g. C:\Users\me\proj.
[ -z "$folder" ] || [ -d "$folder" ] || fail "--folder: '$folder' is not a folder."
root=$(cd "${folder:-$REPO_ROOT}" && { pwd -W 2>/dev/null || pwd; })

json=$(mktemp)
trap 'rm -f "$json"' EXIT
# DO_NOT_TRACK and --offline: no usage ping and no network; prices come with ccusage itself.
if ! DO_NOT_TRACK=1 npx --yes "ccusage@$CCUSAGE_VERSION" claude session --json --offline --since "${since//-/}" >"$json"; then
  fail "ccusage could not read the Claude Code logs."
fi
node "$PIPELINE_DIR/ai-usage.mjs" "$json" "$root" "$since" "$format"
