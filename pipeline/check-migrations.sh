#!/usr/bin/env bash
# PostgreSQL migrations (Flyway, any folder named db/migration/), on pull/merge requests:
# - applied versioned migrations (V<version>__<name>.sql) are never edited, renamed or deleted
# - new files follow Flyway naming: V<version>__<name>.sql or R__<name>.sql
# - new and changed SQL passes Squawk (no table-locking or app-breaking changes) for POSTGRES_VERSION
. "$(dirname "$0")/lib.sh"

base=$(pr_merge_base)
if [ -z "$base" ]; then
  info "Not a pull/merge request: migration checks skipped (they compare with the target branch)."
  exit 0
fi

is_migration() { printf '%s' "$1" | grep -Eq '(^|/)db/migration/[^/]+\.sql$'; }
is_versioned() { basename "$1" | grep -Eq '^V[0-9]+(_[0-9]+)*__.+\.sql$'; }
is_repeatable() { basename "$1" | grep -Eq '^R__.+\.sql$'; }

to_lint=()
problems=0
while IFS=$'\t' read -r status path1 path2; do
  [ -n "$status" ] || continue
  case "$status" in
    A)
      is_migration "$path1" || continue
      if is_versioned "$path1" || is_repeatable "$path1"; then
        to_lint+=("$path1")
      else
        echo "  ✗ $path1: name must be V<version>__<description>.sql or R__<description>.sql"
        problems=$((problems + 1))
      fi
      ;;
    M)
      is_migration "$path1" || continue
      if is_versioned "$path1"; then
        echo "  ✗ $path1: applied migrations must never change. Add a new V<next>__... migration instead."
        problems=$((problems + 1))
      else
        to_lint+=("$path1")
      fi
      ;;
    D | R*)
      if is_migration "$path1" && is_versioned "$path1"; then
        echo "  ✗ $path1: applied migrations must never be deleted or renamed${path2:+ (to $path2)}."
        problems=$((problems + 1))
      fi
      ;;
  esac
done < <(git diff --name-status "$base" HEAD)

if [ "$problems" -gt 0 ]; then
  fail "$problems migration rule violation(s)."
fi
if [ "${#to_lint[@]}" -eq 0 ]; then
  info "No new or changed migrations."
  exit 0
fi

has node || missing_tool node
# Flyway runs each PostgreSQL migration in a transaction, except migrations with CONCURRENTLY
# statements (e.g. CREATE INDEX CONCURRENTLY), which it runs without one (with its "mixed" and
# "postgresql.transactional-lock=false" settings: see ai/rules/database.md).
in_tx=()
no_tx=()
for f in "${to_lint[@]}"; do
  if grep -qi 'concurrently' "$f"; then no_tx+=("$f"); else in_tx+=("$f"); fi
done
squawk() { npx --yes squawk-cli@2.75.0 --pg-version="$POSTGRES_VERSION" "$@"; }
rc=0
if [ "${#in_tx[@]}" -gt 0 ]; then
  info "Squawk (PostgreSQL $POSTGRES_VERSION): ${#in_tx[@]} migration(s)"
  squawk --assume-in-transaction "${in_tx[@]}" || rc=1
fi
if [ "${#no_tx[@]}" -gt 0 ]; then
  info "Squawk (PostgreSQL $POSTGRES_VERSION): ${#no_tx[@]} CONCURRENTLY migration(s), run outside a transaction"
  squawk "${no_tx[@]}" || rc=1
fi
[ "$rc" -eq 0 ] || fail "Squawk found unsafe migration(s). Fix them (see the help lines above); only a human may exclude a rule in .squawk.toml."
