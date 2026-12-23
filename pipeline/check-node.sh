#!/usr/bin/env bash
# Installs, lints, type-checks, tests and builds every Node app (or one: check-node.sh <app-name>).
# On a pull/merge request: the apps the change touches (selected_apps in lib.sh).
# Supports npm, pnpm and yarn, chosen by the lockfile.
. "$(dirname "$0")/lib.sh"

only=${1:-}
if [ -n "$only" ]; then apps=$(app_list); else apps=$(selected_apps); fi
count=0

has_script() { node -e "const s=require('./package.json').scripts||{};process.exit(s[process.argv[1]]?0:1)" "$1"; }

while read -r name path; do
  [ -n "$name" ] || continue
  if [ -n "$only" ] && [ "$name" != "$only" ]; then continue; fi
  [ -f "$path/package.json" ] || continue
  count=$((count + 1))
  info "Node app '$name' in $path"
  (
    cd "$path" || exit 1
    node_install

    if [ -n "$NODE_CHECK_CMD" ]; then
      bash -c "$NODE_CHECK_CMD"
      exit 0
    fi
    for script in $NODE_SCRIPTS; do
      if has_script "$script"; then
        info "$name: $NODE_PM run $script"
        "$NODE_PM" run "$script"
      elif [ "$NODE_MISSING_SCRIPT" = warn ]; then
        warn "$name: package.json has no '$script' script (skipped)."
      else
        fail "$name: package.json must define a '$script' script (see AGENTS.md)."
      fi
    done

    # Architecture rules (dependency-cruiser); check-quality-config.sh requires the config.
    depcruise_config=""
    for f in .dependency-cruiser.cjs .dependency-cruiser.js .dependency-cruiser.json; do [ -f "$f" ] && { depcruise_config=$f; break; }; done
    if [ -n "$depcruise_config" ]; then
      info "$name: dependency-cruiser architecture rules"
      target=.
      if [ -d src ]; then target=src; fi
      node_bin depcruise "$target" --config "$depcruise_config"
      # A cruise that finds no modules "passes" without checking anything, for example with a
      # TypeScript version dependency-cruiser can't read. Treat that as a failure.
      cruised=$(node_bin depcruise "$target" --config "$depcruise_config" --output-type json 2>/dev/null |
        node -e 'let s="";process.stdin.on("data",d=>s+=d).on("end",()=>console.log(JSON.parse(s).summary.totalCruised))')
      [ "$cruised" -gt 0 ] ||
        fail "$name: dependency-cruiser checked no files in $target/. See its warnings above (for example an unsupported TypeScript version)."
    fi
  )
done <<<"$apps"

[ "$count" -gt 0 ] || info "No Node apps to check."
