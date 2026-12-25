# Design: <feature name>

Status: Draft
<!-- Draft -> In review -> Approved. Only a human sets Approved.
     Later, when another design replaces this one: Superseded, with "Superseded by: <that doc>". -->
Approved by:
Brief: docs/briefs/<feature>.md
<!-- Or "N/A: <reason>". CI checks that the brief exists, and that this doc changes when it does. -->
Supersedes:
<!-- The path of an earlier design doc whose behaviour this one changes; else leave it empty.
     That doc then gets "Superseded by: <this doc>": with "Status: Superseded" when nothing of it
     still holds, or with the replaced criteria, "(AC-2, AC-4)", when the rest does. -->

<!--
Every "##" section below is required (pipeline/check-design-docs.sh checks them).
If a section doesn't apply, write "N/A: <reason>". Keep it short: diagrams and tables beat prose.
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

## Architecture
<!-- C4 context/container diagram, components and responsibilities, sync vs async calls.
     Alternatives considered. Link ADRs for decisions that are costly to reverse. -->
```mermaid
flowchart LR
  user[User] --> web[Web app] --> api[API service] --> db[(PostgreSQL)]
```

## API
<!-- Contract file: api/<app>.openapi.yaml (written before the code). Summary of new/changed
     operations, error model, auth per operation, compatibility. -->

## Data design
<!-- ER diagram, tables, keys, constraints, indexes per query pattern, migrations (expand/contract),
     data volume and growth, retention, personal data. -->
```mermaid
erDiagram
  CUSTOMER ||--o{ ORDER : places
```

## Cache design
| What | Where | Key | TTL | Invalidation | Accepted staleness | If cache is down |
|---|---|---|---|---|---|---|

## Non-functional requirements
| Metric | Target | How we verify |
|---|---|---|
| Latency p95 / p99 | | perf/ thresholds |
| Throughput | | perf/ |
| Availability, RTO/RPO | | |
| Data volume (1 year) | | |

## Failure modes
| Dependency / failure | Effect | Handling (timeout, retry, fallback) |
|---|---|---|

## Security
| Threat (STRIDE) | Where | Mitigation |
|---|---|---|

## Observability
<!-- Logs, metrics, traces, alerts tied to the targets above. -->

## Rollout
<!-- Feature flag?, migration order, rollback plan, Kubernetes resources. -->

## Test strategy
<!-- Which tests prove each AC: unit, integration (Testcontainers PostgreSQL), e2e/, perf/. -->

## Design review
<!-- Paste the 3-line summary from ai/agents/design-reviewer.md here. -->
Design review verdict:
