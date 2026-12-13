@AGENTS.md

<!-- ai-pipeline:begin: pipeline updates replace this block; put project rules outside it -->
## Claude Code specifics

- **Superpowers** is enabled in `.claude/settings.json`; its skills run the workflow in AGENTS.md section 2.
- **Models:** the main session uses Opus (brainstorming, planning, orchestration). Subagents use Sonnet
  (`CLAUDE_CODE_SUBAGENT_MODEL`). In the fast lane, switch with `/model sonnet`.
- **Fast lane:** AGENTS.md takes priority over the Superpowers skills (Superpowers itself puts user
  instructions first). In the fast lane don't start `brainstorming`, `writing-plans` or
  `subagent-driven-development`; do use `test-driven-development`, `systematic-debugging` and
  `verification-before-completion`.
- **Running a plan:** when `writing-plans` asks how to execute, the human chooses inline or subagents
  (AGENTS.md step 3). Don't choose for them.
- **Subagents:** `build-analyst` (Opus, uses the REA MCP tools) when only a product build exists;
  `design-reviewer` (Opus) after every design doc, before the human approves it; `spec-reviewer` (Opus)
  before every full-workflow pull request; `docs-writer` (Haiku) after merge.
- **Code intelligence:** the `jdtls-lsp` and `typescript-lsp` plugins report type errors after each edit.
  Fix every new diagnostic before moving on. Use the LSP tool for definitions and references.
- **CodeGraph:** use the `codegraph_*` MCP tools (`search`, `context`, `callers`, `callees`, `impact`)
  to explore code before reading files one by one, and `codegraph_impact` before changing a symbol.
- **AI usage:** `bash pipeline/ai-usage.sh` reports this repository's Claude Code tokens and estimated
  cost per session and model (from the local logs, via ccusage).
- **Permissions** in `.claude/settings.json` block edits to protected paths. Don't try to work around them.
<!-- ai-pipeline:end -->
