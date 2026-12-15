#!/usr/bin/env bash
# Installs whatever this pipeline needs that is missing on this machine. Safe to re-run.
# For macOS, Linux, WSL and Git Bash. On native Windows, run pipeline/bootstrap.ps1 instead.
#
#   bash pipeline/bootstrap.sh [--agents=claude,codex,gemini,opencode] [--with-rea] [--no-lsp] [--no-codegraph] [--ci]
#
#   --agents       AI coding tools to install and wire up (default: claude)
#   --with-rea     also set up REA (reverse engineering) for those tools, for products where you only have a build
#   --no-lsp       skip language servers (Java/TypeScript code intelligence)
#   --no-codegraph skip CodeGraph (code knowledge graph)
#   --ci           only the build/scan tools (no AI tools, no shell changes)
#
# It never uses sudo. If a system package is missing, it prints the command to run.
set -uo pipefail # no -e: keep going and report everything at the end

cd "$(dirname "$0")/.." || exit 1
# This shell's PATH and JAVA_HOME, before this script puts mise's tools first (checked below, on
# Windows, with the ones Windows stores for new terminals).
START_PATH=$PATH
START_JAVA_HOME=${JAVA_HOME:-}
AGENTS=claude
WITH_LSP=1
WITH_CODEGRAPH=1
WITH_REA=0
CI_MODE=0
# CodeGraph is installed by mise, which checks the download against the release's checksums and its
# GitHub build attestation. Exact version, at least two weeks old; keep it equal to bootstrap.ps1.
CODEGRAPH_VERSION=1.6.5
for arg in "$@"; do
  case "$arg" in
    --agents=*) AGENTS=${arg#*=} ;;
    --with-rea) WITH_REA=1 ;;
    --no-lsp) WITH_LSP=0 ;;
    --no-codegraph) WITH_CODEGRAPH=0 ;;
    --ci) CI_MODE=1; AGENTS=""; WITH_LSP=0; WITH_CODEGRAPH=0; WITH_REA=0 ;;
    -h | --help) sed -n '2,14p' "$0"; exit 0 ;;
    *) echo "Unknown option: $arg"; exit 2 ;;
  esac
done

DONE=""
TODO=""
ok() { DONE="$DONE  ✓ $*"$'\n'; printf '\033[1;32m✓\033[0m %s\n' "$*"; }
todo() { TODO="$TODO  ✗ $*"$'\n'; printf '\033[1;33m✗\033[0m %s\n' "$*"; }
step() { printf '\n\033[1;34m==>\033[0m %s\n' "$*"; }
has() { command -v "$1" >/dev/null 2>&1; }
wants() { case ",$AGENTS," in *",$1,"*) return 0 ;; esac; return 1; }

case "$(uname -s)" in
  Darwin) OS=macos ;;
  Linux) OS=linux ;;
  MINGW* | MSYS* | CYGWIN*) OS=windows ;;
  *) OS=unknown ;;
esac

# ---------------------------------------------------------------------------
step "Basics ($OS)"
for t in git curl tar; do
  if has "$t"; then ok "$t"; else todo "$t: install it with your OS package manager (e.g. 'sudo apt install $t' or 'brew install $t')"; fi
done
if ! has git || ! has curl || ! has tar; then
  printf '\nInstall the missing basics above, then run this script again.\n'
  exit 1
fi

# ---------------------------------------------------------------------------
step "mise (installs Java, Node, Python, scanners and CLIs at the versions in mise.toml)"
export PATH="$HOME/.local/bin:$PATH"
if ! has mise; then
  if [ "$OS" = windows ]; then
    powershell.exe -NoProfile -Command "\$env:MISE_INSTALL_SHIMS_PATH='1'; irm https://mise.run/powershell | iex"
  else
    curl -fsSL https://mise.run | sh
  fi
fi
if ! has mise; then
  todo "mise: installation failed. See https://mise.jdx.dev/installing-mise.html"
  printf '%s' "$TODO"
  exit 1
fi
ok "mise $(mise --version 2>/dev/null | head -1)"

mise trust >/dev/null 2>&1 || true
if mise install; then ok "tools from mise.toml"; else todo "some tools in mise.toml failed to install: run 'mise install' to see which"; fi
eval "$(mise activate bash --shims)" 2>/dev/null || true

# Make mise tools available in new terminals (bash/zsh), once.
if [ "$CI_MODE" = 0 ] && [ "$OS" != windows ]; then
  shell_name=$(basename "${SHELL:-bash}")
  case "$shell_name" in
    zsh) rc="$HOME/.zshrc" ;;
    bash) rc="$HOME/.bashrc" ;;
    *) rc="" ;;
  esac
  if [ -n "$rc" ] && ! grep -q 'mise activate' "$rc" 2>/dev/null; then
    # shellcheck disable=SC2016 # the $(...) must stay literal in the rc file
    printf '\n# Added by ai-pipeline bootstrap\neval "$(%s activate %s)"\n' "$(command -v mise)" "$shell_name" >>"$rc"
    ok "added mise activation to $rc (open a new terminal to use it)"
  fi
fi

# On Windows the system PATH comes before the user PATH that holds mise's shims, so a Node or JDK
# installed system-wide wins in new terminals (and in what `mise exec` starts), and a JAVA_HOME
# steers mvnw and gradlew: apps would build and test with other versions than mise.toml's. (On
# macOS and Linux the activation above puts mise's tools first.) New terminals get the PATH and
# JAVA_HOME stored in Windows' settings; a terminal inside an app or editor may hold an older copy,
# so both are checked. Keep in step with bootstrap.ps1.
version_of() { # version_of node|java <command...>
  local tool=$1
  shift
  if [ "$tool" = node ]; then
    "$@" --version 2>/dev/null | head -1
  else
    "$@" -version 2>&1 | sed -n 's/.*version "\([^"]*\)".*/\1/p' | head -1
  fi
}
stored_env() { # stored_env Path|JAVA_HOME: the system and user values (PATH joins them, a user value wins otherwise)
  has powershell || return 0
  powershell -NoProfile -NonInteractive -Command "\$v = @('Machine', 'User') | ForEach-Object { [Environment]::GetEnvironmentVariable('$1', \$_) } | Where-Object { \$_ }; if ('$1' -eq 'Path') { \$v -join ';' } else { \$v | Select-Object -Last 1 }" 2>/dev/null | tr -d '\r'
}
if [ "$CI_MODE" = 0 ] && [ "$OS" = windows ]; then
  step "Node and Java in new terminals"
  stray=0
  java_pinned=""
  stored_path=$(stored_env Path)
  [ -n "$stored_path" ] && has cygpath && stored_path=$(cygpath -u -p "$stored_path")
  for tool in node java; do
    pinned=$(version_of "$tool" mise exec -- "$tool")
    [ "$tool" = java ] && java_pinned=$pinned
    [ -n "$pinned" ] || continue
    seen="|"
    for path in "$START_PATH" "$stored_path"; do
      [ -n "$path" ] || continue
      found=$(PATH=$path; command -v "$tool") || continue
      case "$seen" in *"|$found|"*) continue ;; esac
      seen="$seen$found|"
      found_version=$(version_of "$tool" "$found")
      [ "$found_version" = "$pinned" ] && continue
      todo "$tool: new terminals run $found (${found_version:-unknown version}), not $pinned from mise.toml. Uninstall it, or remove its folder from the system PATH (needs admin) and open a new terminal"
      stray=1
    done
  done
  seen="|"
  for java_home in "$START_JAVA_HOME" "$(stored_env JAVA_HOME)"; do
    [ -n "$java_home" ] && [ -n "$java_pinned" ] || continue
    has cygpath && java_home=$(cygpath -u "$java_home")
    java_home=${java_home%/}
    case "$seen" in *"|$java_home|"*) continue ;; esac
    seen="$seen$java_home|"
    found_version=$(version_of java "$java_home/bin/java")
    if [ "$found_version" != "$java_pinned" ]; then
      todo "JAVA_HOME is $java_home (${found_version:-unknown version}), not Java $java_pinned from mise.toml, and mvnw and gradlew use it. Delete the JAVA_HOME environment variable (a system one needs admin)"
      stray=1
    fi
  done
  if [ "$stray" = 1 ]; then
    echo "  note: until then, run app commands as: MISE_ACTIVATE_AGGRESSIVE=1 mise exec -- npm test"
  else
    ok "no other Node, Java or JAVA_HOME comes before mise's"
  fi
fi

# ---------------------------------------------------------------------------
step "Docker (image builds, Testcontainers)"
if has docker; then ok "docker"; else todo "docker: install Docker Desktop (macOS/Windows) or Docker Engine (Linux): https://docs.docker.com/get-docker/"; fi

npm_global() {
  if mise exec -- npm install -g "$@" >/dev/null 2>&1; then
    mise reshim >/dev/null 2>&1 || true
    return 0
  fi
  return 1
}

# ---------------------------------------------------------------------------
if [ -n "$AGENTS" ]; then
  step "AI coding tools: $AGENTS"
  if wants claude; then
    # Claude Code's official installer, fetched over HTTPS; a person runs this on their own machine.
    # nosemgrep: bash.curl.security.curl-pipe-bash.curl-pipe-bash
    if ! has claude; then curl -fsSL https://claude.ai/install.sh | bash; fi
    if has claude; then ok "Claude Code"; else todo "Claude Code: see https://code.claude.com/docs/en/setup"; fi
  fi
  if wants codex; then
    has codex || npm_global @openai/codex
    if has codex; then ok "Codex CLI"; else todo "Codex CLI: npm install -g @openai/codex"; fi
  fi
  if wants gemini; then
    has gemini || npm_global @google/gemini-cli
    if has gemini; then ok "Gemini CLI"; else todo "Gemini CLI: npm install -g @google/gemini-cli"; fi
  fi
  if wants opencode; then
    has opencode || npm_global opencode-ai
    if has opencode; then ok "OpenCode"; else todo "OpenCode: npm install -g opencode-ai"; fi
  fi

  step "Superpowers (workflow skills)"
  if wants claude && has claude; then
    if claude plugin install superpowers@claude-plugins-official --scope project >/dev/null 2>&1; then
      ok "Superpowers for Claude Code"
    else
      todo "Superpowers for Claude Code: inside claude run /plugin install superpowers@claude-plugins-official"
    fi
  fi
  if wants gemini && has gemini; then
    if gemini extensions install https://github.com/obra/superpowers >/dev/null 2>&1; then ok "Superpowers for Gemini CLI"; else todo "Superpowers for Gemini CLI: gemini extensions install https://github.com/obra/superpowers"; fi
  fi
  if wants codex; then todo "Superpowers for Codex: in codex run /plugins, search 'superpowers', Install (see ai/TOOLS.md)"; fi
  if wants opencode; then todo "Superpowers for OpenCode: see ai/TOOLS.md"; fi
fi

# ---------------------------------------------------------------------------
if [ "$WITH_LSP" = 1 ]; then
  step "Language servers (code intelligence: go-to-definition, find references, errors after each edit)"
  if ! has typescript-language-server; then npm_global typescript-language-server typescript; fi
  if has typescript-language-server; then ok "typescript-language-server"; else todo "typescript-language-server: npm install -g typescript-language-server typescript"; fi

  if ! has jdtls; then
    if [ "$OS" = macos ] && has brew; then
      brew install jdtls >/dev/null 2>&1
    else
      dest="$HOME/.local/share/jdtls"
      mkdir -p "$dest" "$HOME/.local/bin"
      if curl -fsSL https://download.eclipse.org/jdtls/snapshots/jdt-language-server-latest.tar.gz | tar -xz -C "$dest"; then
        chmod +x "$dest/bin/jdtls" 2>/dev/null || true
        ln -sf "$dest/bin/jdtls" "$HOME/.local/bin/jdtls"
      fi
    fi
  fi
  if has jdtls; then ok "jdtls (Java language server; needs python3, provided by mise)"; else todo "jdtls: see https://github.com/eclipse-jdtls/eclipse.jdt.ls#installation"; fi

  if wants claude && has claude; then
    for plugin in jdtls-lsp typescript-lsp; do
      if claude plugin install "$plugin@claude-plugins-official" --scope project >/dev/null 2>&1; then
        ok "Claude Code plugin $plugin"
      else
        todo "Claude Code plugin $plugin: inside claude run /plugin install $plugin@claude-plugins-official"
      fi
    done
  fi
fi

# ---------------------------------------------------------------------------
if [ "$WITH_CODEGRAPH" = 1 ]; then
  step "CodeGraph (code knowledge graph for AI agents)"
  if ! has codegraph; then
    # -g: the MCP entries CodeGraph writes for your AI tools run a plain "codegraph".
    mise use -g "aqua:colbymchenry/codegraph@$CODEGRAPH_VERSION"
  fi
  if has codegraph; then
    ok "codegraph"
    if codegraph install --target=auto --location=global --yes >/dev/null 2>&1; then ok "CodeGraph wired into your AI tools"; else todo "codegraph install: run 'codegraph install' and follow the prompts"; fi
    if codegraph init --yes >/dev/null 2>&1; then ok "CodeGraph index for this project (.codegraph/)"; else todo "codegraph init: run it in this folder"; fi
  else
    todo "codegraph: open a new terminal and run this script again, or see https://github.com/colbymchenry/codegraph"
  fi
fi

# ---------------------------------------------------------------------------
if [ "$WITH_REA" = 1 ] && [ -n "$AGENTS" ]; then
  step "REA (reverse engineering, to understand products you only have a build of)"
  rea_args=""
  for a in $(echo "$AGENTS" | tr ',' ' '); do
    case "$a" in
      claude) rea_args="$rea_args --client claude_code" ;;
      codex) rea_args="$rea_args --client codex" ;;
      gemini) rea_args="$rea_args --client gemini_cli" ;;
      opencode) rea_args="$rea_args --client opencode" ;;
    esac
  done
  # REA asks to be set up from a trusted folder outside the projects it will analyze.
  # shellcheck disable=SC2086 # rea_args is a list of flags
  if (cd "$HOME" && mise exec node@24 -- npx -y rea-agents@latest setup $rea_args --yes); then
    ok "REA connected to: $AGENTS (restart those tools)"
  else
    todo "REA: run 'npx rea-agents@latest setup' from your home folder and follow the prompts"
  fi
  echo "  note: JavaScript, web, .NET and Android analysis work now. Native binaries also need Ghidra (free),"
  echo "        IDA, Hopper or Kuna: https://rea.tools/get-started/  Java JARs use JADX via mise (see ai/agents/build-analyst.md)."
fi

# ---------------------------------------------------------------------------
if [ "$CI_MODE" = 0 ] && git rev-parse --git-dir >/dev/null 2>&1; then
  step "Git hooks"
  git config core.hooksPath .githooks && chmod +x .githooks/* 2>/dev/null
  ok "protected-path pre-commit hook enabled"
fi

printf '\n\033[1mDone.\033[0m\n'
[ -n "$DONE" ] && printf 'Installed / found:\n%s' "$DONE"
if [ -n "$TODO" ]; then
  printf '\nStill to do by hand:\n%s' "$TODO"
  exit 1
fi
echo "Open a new terminal so PATH changes take effect."
