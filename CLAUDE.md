@AGENTS.md

<!-- ai-pipeline:begin: pipeline updates replace this block; put project rules outside it -->
## Claude Code specifics

- **Superpowers** is enabled in `.claude/settings.json`; its skills run the workflow in AGENTS.md section 2.
- **Models:** the main session uses Opus (brainstorming, planning, orchestration). Subagents use Sonnet
  (`CLAUDE_CODE_SUBAGENT_MODEL`). In the fast lane, switch with `/model sonnet`. Building in the main
  session (a plan run inline, or the middle lane once its design is approved) is Sonnet work too:
  before you start, ask the human to type `/model sonnet`, and to type `/model opus` again before the
  next design. The reviewer subagents stay on Opus whatever the session uses.
- **Fast lane:** AGENTS.md takes priority over the Superpowers skills (Superpowers itself puts user
  instructions first). In the fast lane don't start `brainstorming`, `writing-plans` or
  `subagent-driven-development`; do use `test-driven-development`, `systematic-debugging` and
  `verification-before-completion`.
- **Middle lane:** use `brainstorming` only to ask your questions, and write the short design doc
  from `TEMPLATE-middle.md` instead of the full one. Run `design-reviewer` once and `spec-reviewer`
  before the pull request. Don't start `writing-plans` or `subagent-driven-development`.
- **Running a plan:** when `writing-plans` asks how to execute, the human chooses inline or subagents
  (`ai/rules/full-workflow.md`, step 3). Don't choose for them.
- **A later design-review round** is a re-review: give `design-reviewer` its earlier findings and
  `git diff <commit of that round> -- <doc>`, not the whole task again.
- **Subagents:** `build-analyst` (Opus, uses the REA MCP tools) when only a product build exists;
  `design-reviewer` (Opus) after every design doc, before the human approves it; `spec-reviewer` (Opus)
  before every middle-lane and full-workflow pull request; `docs-writer` (Haiku) after it, on the
  same branch, so the docs are in that pull request.
- **A second opinion:** when the human asks for a review by another vendor's model, run
  `bash pipeline/ai-review.sh design|spec <design doc> --with codex` (or `gemini`). It sends the
  design doc and the diff to that vendor, so never run it unasked.
- **Code intelligence:** the `jdtls-lsp` and `typescript-lsp` plugins report type errors after each edit.
  Fix every new diagnostic before moving on. Use the LSP tool for definitions and references.
- **CodeGraph:** use the `codegraph_*` MCP tools (`search`, `context`, `callers`, `callees`, `impact`)
  to explore code before reading files one by one, and `codegraph_impact` before changing a symbol.
- **AI usage:** `bash pipeline/ai-usage.sh` reports this repository's Claude Code tokens and estimated
  cost per session and model (from the local logs, via ccusage).
- **Permissions** in `.claude/settings.json` block edits to protected paths. Don't try to work around them.
<!-- ai-pipeline:end -->
