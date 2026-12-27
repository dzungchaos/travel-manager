#!/usr/bin/env bash
# Gate statistics: for every merged pull/merge request, its lane, how many times CI ran and which
# checks failed. A failed run is a round somebody had to fix and push again, so the checks that
# fail most show where the AI loses time and tokens. Reads GitHub (gh) or GitLab (glab); changes
# nothing.
#   bash pipeline/gate-stats.sh                       requests merged in the last 30 days
#   bash pipeline/gate-stats.sh --since 2026-12-01    since a date
#   bash pipeline/gate-stats.sh --markdown            as Markdown tables
. "$(dirname "$0")/lib.sh"

since=""
format="table"
while [ $# -gt 0 ]; do
  case "$1" in
    --since)
      [ $# -ge 2 ] || fail "--since needs a date, e.g. --since 2026-12-01."
      since=$2
      shift 2
      ;;
    --since=*) since=${1#--since=}; shift ;;
    --markdown) format="markdown"; shift ;;
    -h | --help) sed -n '2,8p' "$0"; exit 0 ;;
    *) fail "Unknown option '$1'. Usage: gate-stats.sh [--since YYYY-MM-DD] [--markdown]" ;;
  esac
done
has node || missing_tool node

if [ -z "$since" ]; then
  since=$(node -e 'const d = new Date(Date.now() - 30 * 864e5); console.log(d.toISOString().slice(0, 10))')
fi
printf '%s' "$since" | grep -Eq '^[0-9]{4}-[0-9]{2}-[0-9]{2}$' || fail "--since must be a date like 2026-12-01."

# The platform is the one this clone's origin is on; without an origin, the one whose CI file is here.
origin=$(git -C "$REPO_ROOT" remote get-url origin 2>/dev/null || true)
case "$origin" in
  *github*) platform=github ;;
  *gitlab*) platform=gitlab ;;
  *) if [ -f "$REPO_ROOT/.github/workflows/ci.yml" ]; then platform=github; else platform=gitlab; fi ;;
esac
if [ "$platform" = github ]; then
  has gh || fail "The GitHub CLI (gh) is not installed. Run pipeline/bootstrap first, then 'gh auth login'."
else
  has glab || fail "The GitLab CLI (glab) is not installed. Run pipeline/bootstrap first, then 'glab auth login'."
fi

cd "$REPO_ROOT"
node "$PIPELINE_DIR/gate-stats.mjs" "$platform" "$since" "$format" "$FAST_LANE_LABEL" "$MIDDLE_LANE_LABEL"
