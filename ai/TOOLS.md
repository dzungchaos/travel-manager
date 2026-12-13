# Using this pipeline with different AI tools

The pipeline is built so the AI tool is replaceable:

- **Rules** live in `AGENTS.md`, an open format most coding agents read.
- **Workflow skills** come from Superpowers, which supports many agents.
- **Code intelligence** comes from CodeGraph (any MCP-capable agent) plus language servers.
- **Quality gates** (`pipeline/*.sh`, CI, the git hook) don't care which model wrote the code.

Claude Code gets the deepest setup (permissions, subagents, model routing). Other tools get the same
rules, skills and gates; their local guardrails are weaker, so CI and the git hook matter more.

## Setup by tool

| Tool | Reads the rules | Superpowers | CodeGraph | Code intelligence |
|---|---|---|---|---|
| **Claude Code** | `CLAUDE.md` (imports `AGENTS.md`) | `/plugin install superpowers@claude-plugins-official` | `codegraph install --target=claude` | `jdtls-lsp`, `typescript-lsp` plugins (terminal sessions only) |
| **Codex CLI / app** | `AGENTS.md` natively | `/plugins`, search "superpowers", Install | `codegraph install --target=codex` | via CodeGraph |
| **Gemini CLI** | `AGENTS.md` via `.gemini/settings.json` | `gemini extensions install https://github.com/obra/superpowers` | `codegraph install --target=gemini` | via CodeGraph |
| **Cursor** | `AGENTS.md` | in Agent chat: `/add-plugin superpowers` | `codegraph install --target=cursor` | built into the editor |
| **GitHub Copilot CLI** | `AGENTS.md` | `copilot plugin marketplace add obra/superpowers-marketplace`, then `copilot plugin install superpowers@superpowers-marketplace` | `codegraph install --target=copilot-cli` | via CodeGraph |
| **OpenCode** | `AGENTS.md` | tell OpenCode: `Fetch and follow instructions from https://raw.githubusercontent.com/obra/superpowers/refs/heads/main/.opencode/INSTALL.md` | `codegraph install --target=opencode` | via CodeGraph |
| **Aider** | `AGENTS.md` via `.aider.conf.yml` | not available: follow AGENTS.md section 2 by hand | not available | not available |

`pipeline/bootstrap.sh --agents=claude,codex,gemini,opencode` installs the CLIs, installs Superpowers
where that can be done from the shell, installs CodeGraph through mise at the version pinned in the
bootstrap scripts, and runs `codegraph install --target=auto`, which wires CodeGraph into every agent it finds. The `--target` names above are from CodeGraph's installer; if one is
rejected, run `codegraph install` interactively. Commands for Codex, Cursor and OpenCode are typed
inside those tools.

## Reverse engineering a build (REA)

For products where you only have a build, REA connects to your agent over MCP. Its setup supports
Claude Code (`--client claude_code`), Codex (`codex`), Gemini CLI (`gemini_cli`), Cursor (`cursor`),
OpenCode (`opencode`), GitHub Copilot CLI (`copilot_cli`) and more. Run it from your home folder, not
from inside the product you'll analyze:

```bash
npx rea-agents@latest setup                                   # interactive
npx rea-agents@latest setup --client claude_code --client codex --yes   # scripted
```

`bootstrap --with-rea` (PowerShell: `-WithRea`) does this for the tools in `--agents`. Then ask any
agent to follow `ai/agents/build-analyst.md`.

## Choosing models in any tool

Match the model to the cost of a mistake:

| Step | Model class | Why |
|---|---|---|
| Analyze a build (`ai/agents/build-analyst.md`) | strongest reasoning model | conclusions from binaries need careful evidence |
| Brainstorm, design, plan | strongest reasoning model | errors here multiply downstream |
| Design review (`ai/agents/design-reviewer.md`) | strongest, **fresh session**, ideally another vendor | a design can't be reviewed by the model that wrote it |
| Implement, debug | mid-tier coding model | most of the tokens; tests catch mistakes |
| Spec review (`ai/agents/spec-reviewer.md`) | strongest, **fresh session** | a reviewer must not share the author's context |
| Docs (`ai/agents/docs-writer.md`) | small, fast model | mechanical, verified against code |

Using a **different vendor's model for review** than for implementation is a cheap extra check:
models make different mistakes.

**Small changes** take the fast lane in any tool (AGENTS.md, "Choose the lane"): mid-tier model, no
design or plan, test first; CI checks the change stays small.

**Measuring usage:** `bash pipeline/ai-usage.sh` covers Claude Code per session in this repo. For
the other tools, `DO_NOT_TRACK=1 npx --yes ccusage@20.1.2 daily` reads the local logs of Codex,
Gemini CLI, Copilot CLI, OpenCode and other agents it detects, grouped by day.

## Guardrails outside Claude Code

Claude Code enforces `.claude/settings.json` (no edits to protected paths, no `kubectl`, and so on).
For other tools:

1. **Git hook:** `.githooks/pre-commit` blocks commits to protected paths for every tool
   (bootstrap enables it with `git config core.hooksPath .githooks`).
2. **CI:** the "Protected paths" check fails a PR/MR that touches them until a human adds the
   `infra-approved` label. Every other gate runs no matter who wrote the code.
3. **Tool settings:** most agents have their own approval or sandbox modes. Keep them on "ask before
   running commands" for this repo, and never give an agent production credentials.
