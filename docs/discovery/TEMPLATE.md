# As-is spec: <system name>

> Written from the product build on <date> by the build analyst (`ai/agents/build-analyst.md`).
> Behaviour only, in our own words: no decompiled code.
> **Analyzed:** <artifact names, versions, SHA-256 hashes; test instance URL if any>
> **Authorized by:** <name, and the basis: our product / client permission / …>

Confidence: **Confirmed** = observed, or two independent sources · **Likely** = one static source · **Unknown**

## Summary
What the product does, for whom, in 3–5 sentences.

## Components and runtimes
| Component | Type (web, API, job, desktop…) | Runtime / version | Evidence |
|---|---|---|---|

## Features
### F-1 <feature name>
- **Entry point:** screen / route / endpoint / job
- **Flow:** step by step
- **Business rules:**
  1. <rule> (Confidence: …, Evidence: …)
- **Data read/written:**
- **External calls:**

## API surface
| Method + path | Purpose | Auth | Evidence | Confidence |
|---|---|---|---|---|

## Data model
Main entities, key fields, relationships (as observed).

## Integrations and external systems
| System | How we call it | What for | Evidence |
|---|---|---|---|

## Configuration and environment
Setting names and what they control. **Never secret values.**

## Security observations
Secrets found in the build (location only: rotate them), risky patterns, outdated libraries.

## Limits of this analysis
What the tools could not see (obfuscation, missing symbols, server-side code not in the build…).

## Open questions
Things only a person who knows the product can answer.

## Proposed characterization tests
| Test | Request / action | Expected result today | Covers |
|---|---|---|---|
