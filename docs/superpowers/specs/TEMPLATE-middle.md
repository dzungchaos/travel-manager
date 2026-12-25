# Design: <change name>

Status: Draft
<!-- Draft -> In review -> Approved. Only a human sets Approved.
     Later, when another design replaces this one: Superseded, with "Superseded by: <that doc>". -->
Approved by:
Lane: Middle
Brief: docs/briefs/<feature>.md
<!-- Or "N/A: the request is in Goal". CI checks that the brief exists, and that this doc changes when it does. -->
Supersedes:
<!-- The path of an earlier design doc whose behaviour this one changes; else leave it empty.
     That doc then gets "Superseded by: <this doc>": with "Status: Superseded" when nothing of it
     still holds, or with the replaced criteria, "(AC-2, AC-4)", when the rest does. -->

<!--
The short design doc for the middle lane (AGENTS.md, "Choose the lane"): a contained change in
existing apps. Every "##" section below is required (pipeline/check-design-docs.sh checks them).
If a section doesn't apply, write "N/A: <reason>". One page is the target.
If you need an ADR, a new app, a deployment change or a breaking API change, stop: that is the
full workflow, with docs/superpowers/specs/TEMPLATE.md.
-->

## Goal

## Acceptance criteria
<!-- Number them AC-1, AC-2, …: a test must name each id, and CI checks that
     (pipeline/check-lane.sh). Only where no automated test can check a criterion, write "(manual)"
     after its id and say in "Test strategy" how it is checked by hand.
     Edge cases: for each criterion, think of invalid or missing input, empty and boundary values
     (zero, one, the maximum, one past it), a repeated or concurrent request, and a user who isn't
     allowed. One the change must handle is a criterion of its own, so it gets a test. One you
     leave out goes under "Out of scope" with the reason. -->
- **AC-1** Given … When … Then …

## Assumptions
<!-- Everything you assumed instead of being told. The human checks each one. -->

## Open questions
None
<!-- Must say "None" before approval. -->

## Out of scope
<!-- Also every edge case you decided not to handle, with the reason. -->

## Changes
<!-- What changes, where, in the order you will build it: components and the callers they affect
     (CodeGraph), API operations (contract file in api/, backward compatible), tables and
     migrations, cache, configuration. -->

## Risks and rollback
<!-- What can fail and what the user then sees; security and performance impact; how to undo it. -->

## Test strategy
<!-- Which test proves each AC. -->

## Design review
<!-- Paste the 3-line summary from ai/agents/design-reviewer.md here. One round: if the verdict is
     APPROVE WITH CHANGES, fix every Major finding and say after "Findings fixed:" what you changed
     for each. REJECT: fix and re-run the review, or switch to the full workflow. -->
Design review verdict:
Findings fixed:
