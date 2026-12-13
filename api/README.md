# API contracts

Contract-first: write or change `api/<app>.openapi.yaml` (OpenAPI 3) during design, before the code.

CI (`pipeline/check-api.sh`):
- **Spectral** lints every contract with the rules in `.spectral.yaml` (naming, operation ids, responses…).
- **oasdiff** compares each changed contract with the target branch and fails on breaking changes.
  If a breaking change is intended (with a versioning plan), a human adds the `api-breaking-approved`
  label to the pull/merge request.

The implementation must match the contract: the spec reviewer checks it, and for Spring Boot apps the
generated `/v3/api-docs` (springdoc) can be diffed against this file.
