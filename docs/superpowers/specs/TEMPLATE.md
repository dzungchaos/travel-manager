# Design: <feature name>

Status: Draft
<!-- Draft -> In review -> Approved. Only a human sets Approved. -->
Approved by:
Brief: docs/briefs/<feature>.md

<!--
Every "##" section below is required (pipeline/check-design-docs.sh checks them).
If a section doesn't apply, write "N/A: <reason>". Keep it short: diagrams and tables beat prose.
-->

## Goal

## Acceptance criteria
- **AC-1** Given … When … Then …

## Assumptions
<!-- Everything you assumed instead of being told. The human checks each one. -->

## Open questions
None
<!-- Must say "None" before approval. -->

## Out of scope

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
