# API (contract-first)

Part of the rules in `AGENTS.md`. Read it before you add or change an endpoint or a contract in `api/`.

- Write or change `api/<app>.openapi.yaml` during design, before code. Spectral rules: `.spectral.yaml`.
- Errors use RFC 9457 problem details; list endpoints are paginated; retried writes take an idempotency key.
- Breaking changes fail CI (oasdiff) unless a human adds the `api-breaking-approved` label with a versioning plan.
