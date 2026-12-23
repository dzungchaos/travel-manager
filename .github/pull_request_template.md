## What and why

<!-- One or two sentences. -->

## Lane

- [ ] **Full workflow.** Design doc: `docs/superpowers/specs/...`
- [ ] **Middle lane** (label `middle-lane`). Short design doc: `docs/superpowers/specs/...`
- [ ] **Fast lane** (label `fast-lane`). The change and its acceptance criterion, in 1–3 lines:

## Checklist

Full workflow and middle lane:

- [ ] The design doc passed the design review (verdict APPROVE; middle lane: one round, and I checked
      each fix listed after "Findings fixed:") and I approved it before coding started
- [ ] API contract (`api/`), migrations and ADRs match what was built
- [ ] I re-read the design doc's **Assumptions** and they are still true
- [ ] The acceptance criteria still say what the brief asks for, and an earlier design this one
      replaces is marked `Superseded by:`
- [ ] `spec-reviewer` verdict is `READY FOR PR` (paste the AC table below)
- [ ] I checked by hand every criterion the design doc marks `(manual)` (results in the AC table below)
- [ ] The docs are updated here (`docs-writer`): `CHANGELOG.md`, and the app's README where it applies

Every change:

- [ ] A test covers each acceptance criterion (fast lane: the test failed before the fix)
- [ ] No tests were deleted, skipped or weakened; no thresholds were lowered
- [ ] New dependencies (if any) were approved by me and are listed below
- [ ] Problems noticed outside this change are in `docs/debt/`, not fixed here (or there were none)
- [ ] I personally read the code that touches security, payments or user data

## New dependencies

<!-- name@version, why, link. Or "None". -->

## Spec-reviewer AC table

<!-- Full workflow and middle lane: paste here. Fast lane: "N/A". -->

## AI usage

<!-- Output of: bash pipeline/ai-usage.sh --since <date the work started> --markdown -->
