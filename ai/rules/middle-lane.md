# Middle lane

Part of the rules in `AGENTS.md`. Read it when the human has picked the middle lane, and follow the steps in order. Never skip a gate.

1. **Design.** Ask the human about anything unclear, then write a short design doc at
   `docs/superpowers/specs/YYYY-MM-DD-<topic>-design.md` from
   `docs/superpowers/specs/TEMPLATE-middle.md`. Number the acceptance criteria `AC-1`, `AC-2`, ….
   Mark one `(manual)` only when no automated test can check it, and say in "Test strategy" how the
   human checks it. Each edge case the change must handle (invalid or missing input, empty and
   boundary values, a repeated or concurrent request) is a criterion of its own; one you leave
   out goes under "Out of scope" with the reason. If the change replaces behaviour that an
   earlier approved design doc defines,
   name that doc after `Supersedes:` and mark it as `ai/rules/full-workflow.md`, step 1, says.
   Set `Status: In review`.
2. **Design review, once.** Run `ai/agents/design-reviewer.md` in a fresh session (with another
   vendor's tool, when the human asks for that: `bash pipeline/ai-review.sh design <doc>`). Fix every Major
   finding and say after `Findings fixed:` what you changed for each. If the verdict is REJECT, fix
   and re-run, or switch to the full workflow.
   **GATE:** no code until "Open questions" says None and the **human** sets `Status: Approved`
   and fills in `Approved by:`. Never set these yourself.
3. **Build.** Branch (never work on `main`), then build test-first in the main session, in the
   order of the doc's "Changes" section. The approved doc holds the decisions, so building runs on
   a mid-tier model: ask the human to switch the session before you start. Name the acceptance criterion in each test that proves it
   (`AC-3` in the test's name or a comment). In existing code, first write characterization tests
   that pin down current behaviour before you change it. Debug from real error output. No separate
   plan and no subagents.
4. **Review, document and finish.** Run the spec review in `ai/agents/spec-reviewer.md`, update
   the docs on the branch following `ai/agents/docs-writer.md`, then run
   `PR_LABELS=middle-lane bash pipeline/check-all.sh --quiet`, and open the pull/merge request with
   the `middle-lane` label. It includes the approved design doc. Put the output of
   `bash pipeline/ai-usage.sh --since <date the work started> --markdown` in its "AI usage" section.

If the change turns out to need something this lane excludes, stop and switch to the full
workflow. CI (`pipeline/check-lane.sh`) rejects middle-lane changes that aren't contained, lack a
test or an approved design doc, or whose tests don't name every criterion.
