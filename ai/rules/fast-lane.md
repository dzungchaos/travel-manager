# Fast lane

Part of the rules in `AGENTS.md`. Read it when the human has picked the fast lane, and follow the steps in order.

1. Restate the change and its acceptance criterion in 1–3 lines and wait for the human's OK.
2. Branch (never work on `main`), then build test-first: write the test that fails without the
   change, then fix it. Debug from real output (`systematic-debugging`).
3. Re-read your diff (`git diff`) and remove anything the criterion doesn't need (rules 9 and 11).
4. Run `PR_LABELS=fast-lane bash pipeline/check-all.sh --quiet`, then open the pull/merge request
   with the `fast-lane` label. Put the output of
   `bash pipeline/ai-usage.sh --since <date the work started> --markdown` in its "AI usage" section.

Skip brainstorming, the design review, the plan and subagents; work in the main session.
If the change turns out bigger or riskier than expected, stop and ask for the middle lane or the
full workflow. CI (`pipeline/check-lane.sh`) rejects fast-lane changes that aren't small or lack
a test.
