#!/usr/bin/env bash
# Now check-lane.sh, which also checks the middle lane. Kept so that a CI file from an older
# release, which a project may still have, keeps working.
exec bash "$(dirname "$0")/check-lane.sh" "$@"
