## What and why

<!-- One or two sentences. -->

## Lane

- [ ] **Full workflow.** Design doc: `docs/superpowers/specs/...`
- [ ] **Fast lane** (label `fast-lane`). The change and its acceptance criterion, in 1–3 lines:

## Checklist

Full workflow:

- [ ] The design doc passed the design review (verdict APPROVE) and I approved it before coding started
- [ ] API contract (`api/`), migrations and ADRs match what was built
- [ ] I re-read the design doc's **Assumptions** and they are still true
- [ ] `spec-reviewer` verdict is `READY FOR PR` (paste the AC table below)

Every change:

- [ ] A test covers each acceptance criterion (fast lane: the test failed before the fix)
- [ ] No tests were deleted, skipped or weakened; no thresholds were lowered
- [ ] New dependencies (if any) were approved by me and are listed below
- [ ] I personally read the code that touches security, payments or user data

## New dependencies

<!-- name@version, why, link. Or "None". -->

## Spec-reviewer AC table

<!-- Full workflow: paste here. Fast lane: "N/A". -->

## AI usage

<!-- Output of: bash pipeline/ai-usage.sh --since <date the work started> --markdown -->
