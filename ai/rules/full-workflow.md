# Full workflow

Part of the rules in `AGENTS.md`. Read it when the human has picked the full workflow (or no lane fits).

Follow these steps in order and never skip a gate. If your tool has the Superpowers skills
installed, use the skill named in brackets; otherwise do the step yourself.

0. **Understand an existing build** (only when there is a build but no source code, or no docs):
   follow `ai/agents/build-analyst.md` (uses REA) to write an evidence-backed as-is spec in
   `docs/discovery/`. **GATE:** the human confirms they are authorized to analyze the build, and
   verifies the key business rules before the spec is used in step 1.
1. **Clarify and design** [`brainstorming`]: ask the human questions until the brief is unambiguous,
   then write a design doc at `docs/superpowers/specs/YYYY-MM-DD-<topic>-design.md` from
   `docs/superpowers/specs/TEMPLATE.md` (every section: acceptance criteria, architecture, API, data
   design, cache design, non-functional targets, failure modes, security, rollout, test strategy…).
   Number the acceptance criteria `AC-1`, `AC-2`, …. Mark one `(manual)` only when no automated
   test can check it, and say in "Test strategy" how the human checks it. Each edge case the
   change must handle (invalid or missing input, empty and boundary values, a repeated or
   concurrent request) is a criterion of its own; one you leave out goes under "Out of scope"
   with the reason.
   Write or update the API contract in `api/` and an ADR in `docs/adr/` for every decision that is
   costly to reverse. If the design changes behaviour that an earlier approved design doc defines
   (search `docs/superpowers/specs/`), name that doc after `Supersedes:` and, in it, add
   `Superseded by: <new doc>`: with `Status: Superseded` when nothing of it still holds, or with
   the replaced criteria in brackets when the rest does. Set `Status: In review`.
2. **Design review**: run `ai/agents/design-reviewer.md` in a fresh session (strongest model; another
   vendor's model is even better: `bash pipeline/ai-review.sh design <doc>` runs it with the Codex,
   Gemini or Claude command line, when the human asks for that). Commit the doc before each round.
   Fix every Blocker and Major finding and re-run until the verdict is APPROVE. A later round is
   a re-review: give the reviewer the earlier findings and `git diff <commit of that round> -- <doc>`,
   so that it reads what changed and not the whole doc again (`ai-review.sh design <doc> --since <commit>`).
   Paste the summary into the doc's "Design review" section.
   **GATE:** no plan and no code until the verdict is APPROVE, "Open questions" says None, and the
   **human** sets `Status: Approved` and fills in `Approved by:`. Never set these yourself.
3. **Plan** [`writing-plans`]: small tasks in `docs/superpowers/plans/`, each naming the files it
   touches, the tests that prove it, and the AC it covers. The human picks how it runs:
   **inline** [`executing-plans`]: one context plus one final review, cheaper; suits short plans
   and tightly coupled tasks. The plan holds the decisions, so inline building runs on a mid-tier
   model: ask the human to switch the session before you start. **Subagents** [`subagent-driven-development`]: a fresh implementer
   and reviewer per task, more review for more tokens; suits long plans of independent tasks.
4. **Branch** [`using-git-worktrees`]: never work on `main`. Put worktrees in `.worktrees/` (gitignored).
5. **Build test-first** [`test-driven-development`, `subagent-driven-development`]: write the failing
   test, see it fail, make it pass. Name the acceptance criterion in each test that proves it
   (`AC-3` in the test's name or a comment). In existing code, first write **characterization
   tests** that pin down current behaviour before you change it.
6. **Debug** [`systematic-debugging`]: work from real error output, never from guesses.
7. **Review** [`requesting-code-review`]: then run the spec review in `ai/agents/spec-reviewer.md`
   (with another vendor's tool: `bash pipeline/ai-review.sh spec <doc>`).
8. **Document** on the branch, following `ai/agents/docs-writer.md`, so that the docs ship in the
   same pull/merge request as the change.
9. **Verify and finish** [`verification-before-completion`, `finishing-a-development-branch`]:
   run `bash pipeline/check-all.sh --quiet`, then open a pull/merge request that includes the approved
   design doc. CI must pass: `pipeline/check-lane.sh` fails a change to app code or an API contract
   that has no approved design doc, or whose tests don't name every criterion. Put the output of
   `bash pipeline/ai-usage.sh --since <date the work started> --markdown` in its "AI usage" section.
