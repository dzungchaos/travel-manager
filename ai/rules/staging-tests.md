# End-to-end and performance tests

Part of the rules in `AGENTS.md`. Read it before you write or change a test in `e2e/` or `perf/`.

## End-to-end tests

- `e2e/tests/` holds Playwright tests for the critical user flows, written from the acceptance criteria.
  They run against staging after every deploy; production can't be promoted while they fail.
- Use test accounts and test data only. Locally: `bash pipeline/test-e2e.sh http://localhost:8080`.

## Performance

- `perf/*.js` (k6) checks the key read paths on staging after every deploy, against `perf/thresholds.json`,
  which mirrors the design's non-functional targets. Humans set the thresholds.
