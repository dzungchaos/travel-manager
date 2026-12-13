# Architecture Decision Records

One file per decision that is costly to reverse (datastore, messaging, service boundaries, public API
shape, caching technology, auth approach). Copy `TEMPLATE.md` to `NNNN-short-title.md` (`0001-…`,
`0002-…`). Never rewrite an accepted ADR: write a new one that supersedes it.

`pipeline/check-design-docs.sh` checks that each ADR has a Status and the required sections.

| # | Decision | Status |
|---|---|---|
