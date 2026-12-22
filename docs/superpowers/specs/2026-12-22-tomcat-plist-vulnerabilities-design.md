# Design: Clear the Tomcat and plist vulnerability findings

Status: In review
Approved by:
Brief: N/A: asked for in chat on 2026-12-22, after `pipeline/scan-vulns.sh` (Trivy) failed on `main` (1b5f192).

## Goal

Make the vulnerability scans pass again, without a scan exception. CI on `main` last passed on
2026-12-21; the same commit fails locally with Trivy's newer database, so the next pull request is
expected to fail too.

| Finding | Where | What it means here |
|---|---|---|
| CVE-2026-118028, critical: Tomcat's `RewriteValve` keeps processing after a matching `[F]`, `[G]` or `[R]` rule | `tomcat-embed-core` 11.0.27, from Spring Boot 4.2.0, in the four services | The code is in the jars, but no service configures a `RewriteValve`, so it isn't reachable |
| CVE-2026-124078, high: a small binary property list can exhaust memory | `plist` 3.1.1 in `mobile-app`'s lockfile | A false alarm for this version: the advisory covers every version below 5.0.1, but the binary parser it describes (`parseBinary`) first appears in 5.0.0 |

So this change keeps the libraries current and CI usable. It doesn't close a hole known to be
exploitable in this system. Users see no change.

## Acceptance criteria

- **AC-1** Given the branch, When `bash pipeline/scan-vulns.sh` runs, Then it exits 0 and reports no
  HIGH or CRITICAL vulnerability. On `main` (1b5f192) it exits 1 with five findings: Tomcat in each of
  the four services, and `plist`.
- **AC-2** Given the four services built from the branch, Then each jar contains `tomcat-embed-core`
  11.0.30 and no other version, and `bash pipeline/scan-grype.sh --built` exits 0.
- **AC-3** Given the branch, When `./mvnw verify` runs in each service, Then it succeeds with the
  existing tests unchanged: 14 in `gateway-service`, 34 in `finance-service`, 47 in `trip-service` and
  48 in `user-service`.
- **AC-4** Given a clean checkout, When `npm ci`, `npm run typecheck`, `npm test` and `npm run build`
  run in `mobile-app`, Then all succeed without `--force` or `--legacy-peer-deps`, the lockfile has
  exactly one `plist`, 5.0.1, and the exported Android bundle has the same file name (a content hash)
  as the one built from `main`.
- **AC-5** Given `plist` 5.0.1, When Expo's config tooling loads it (`npx expo config --type introspect`
  with `EXPO_OFFLINE=1`), Then the command succeeds.
- **AC-6** Given the pull request, When CI runs, Then every check passes, `bash pipeline/check-all.sh`
  passes locally, and the diff touches no protected file and adds no suppression.
- **AC-7** Given the services running from this repository with this change, When the human runs the
  checks in "Rollout" step 3, Then all pass. This happens after the merge, the next time the backend
  is started from this repository (A-4).

## Assumptions

- **A-1** The code came before this design. The human asked for a local fix in chat on 2026-12-22 and
  then for this document, before any push. The branch `chore/fix-tomcat-plist-vulnerabilities` already
  has the change in two commits. If the review or the human rejects the approach, the commits are
  changed or dropped.
- **A-2** Spring Boot 4.2.1 was published on 2026-12-17, so it is less than two weeks old. The human
  chose it anyway on 2026-12-22. `.github/dependabot.yml` follows the same rule: its 14-day cooldown
  doesn't apply to security updates. Tomcat 11.0.30 itself dates from 2026-12-03.
- **A-3** The human chose the `plist` override over a scan exception on 2026-12-22, knowing that the
  finding is a false alarm.
- **A-4** Merging changes no running system. The backend runs on the owner's old PC. The `.env` files
  exist only in the old per-app folders (`travel-manager-old`), and `docs/run-service.ps1` reads each
  service's `.env` from its own folder, so the backend most likely runs from those older copies, not
  from this repository. The human confirms which. Moving it to this repository is a separate task.
- **A-5** Spring Boot 4.2.1's release notes list one behaviour change, gRPC reflection off by default.
  No service has gRPC on its classpath. No configuration change is needed.
- **A-6** No new APK or OTA update is needed for this change: the exported bundle is identical (AC-4), and
  `plist` never reaches the app. The open device tests of the Expo SDK 58 design (its AC-5 and AC-6)
  need a fresh APK in any case, because `mobile-app` changed on `main` after that work was merged.
- **A-7** EAS Build runs a Node version that can `require()` an ES module, which `plist` 5 needs
  (22.12 or newer without a flag). `eas.json` pins no Node version, but `expo` 58.1.0 itself requires
  `^22.13.0 || ^24.3.0 || ^26.0.0 || >=27.0.0`.
- **A-8** No separate plan and no ADR: the change is six files, already built, and easy to reverse.

## Open questions

None

## Out of scope

- Removing `CVE-2026-118028` from `.grype.yaml`, and other stale entries there and in `.trivyignore`.
  Both files are protected; the human removes the entries after the merge.
- Correcting the documents that still say Spring Boot 4.1.0 (`AGENTS.md` section 1, `docs/CLAUDE.md`,
  and the `CLAUDE.md` or `README.md` of three services).
- Moving the running backend to this repository or to the new PC.
- `react-native-screens` 4.31.0 (#54), which is newer than Expo SDK 58.1.0's list.

## Architecture

No component changes, only versions:

| File | Change |
|---|---|
| `finance-service`, `gateway-service`, `trip-service`, `user-service`: `pom.xml` | `spring-boot-starter-parent` 4.2.0 → 4.2.1, which manages Tomcat 11.0.30 |
| `mobile-app/package.json` | New `"overrides": { "plist": "5.0.1" }` |
| `mobile-app/package-lock.json` | `plist` 3.1.1 → 5.0.1, one entry |

The Spring Boot update also moves its other managed libraries by patch releases. In `trip-service`, 87
of 138 runtime jars change, among them Spring Framework 7.1.1, Spring Security 7.2.1, Hibernate
7.4.18 and the PostgreSQL driver 42.7.15. No jar is added or removed in any service.

Only Expo's build tooling uses `plist`:

```mermaid
flowchart LR
  cli[Expo CLI and EAS Build] --> cp["@expo/config-plugins 58.0.14"] --> xc[xcode 4.0.0] --> sp[simple-plist 1.3.1] --> pl["plist (asks for ^3.0.5, gets 5.0.1)"]
```

`xcode` makes one call through it, to read a version name from an iOS Core Data model, which this
Android-only app doesn't have. The package is still loaded whenever the Expo config is evaluated, so it
must load without an error (AC-5).

Alternatives considered:

| Option | Verdict |
|---|---|
| **Tomcat: Spring Boot 4.2.1** | Chosen (A-2). One line per service and no pin left behind. |
| Tomcat: stay on 4.2.0 and set `tomcat.version` to 11.0.30 | Rejected: it changes only 3 jars, but the pin must be removed later, or it holds Tomcat back when Spring Boot moves on. |
| Tomcat: wait until 2026-12-31, when 4.2.1 is two weeks old | Rejected: every pull request would fail the scan until then. |
| **plist: override to 5.0.1** | Chosen (A-3). The first fixed version, published 2026-11-06. |
| plist: an exception in `.trivyignore` | Rejected: accurate, because 3.1.1 isn't affected, but an entry with an expiry date has to be renewed until `simple-plist` moves on, and its last release was in 2022. |
| plist: wait for an update of `simple-plist` or `xcode` | Rejected: the newest releases (1.3.1 and 4.0.0) still lead to `plist` 3. |

## API

N/A: no contract or endpoint changes.

## Data design

N/A: no schema change and no new migration. Flyway stays at 12.11.0.

## Cache design

N/A: no caching change. Refresh tokens stay in Redis as they are.

## Non-functional requirements

| Metric | Target | How we verify |
|---|---|---|
| Latency, throughput, data volume | No change expected; the project has no measured targets (under 50 users) | Not measured |
| Downtime when the backend restarts | Under 15 minutes, at a time the owner picks | The human notes it in Rollout step 3 |

## Failure modes

| Dependency / failure | Effect | Handling |
|---|---|---|
| A patch release in Spring Boot 4.2.1 changes behaviour the tests don't cover | A broken feature after the restart | AC-3 before the merge, the smoke test in Rollout step 3 after it, then the rollback below |
| Maven Central can't be reached at the first start | The service doesn't start: `docs/run-service.ps1` runs `mvn spring-boot:run`, which downloads the new jars | Start again when it is reachable, or roll back: the old jars are still in the local Maven repository |
| `start-all.bat` skips a service that is still running | The old version keeps running unnoticed | Rollout step 3 stops the services first and checks the Tomcat version in each `run.log` |
| `plist` 5 can't be loaded by the Node version on EAS Build | The APK build stops with an error at the start; phones aren't affected | A-7; set `node` in `eas.json` to the version in `mise.toml` |
| A later Expo release needs another `plist` version | `npm` keeps forcing 5.0.1 | Remove the override once `simple-plist` accepts 5.0.1 or newer; the commit message says so |

## Security

| Threat (STRIDE) | Where | Mitigation |
|---|---|---|
| Tampering: a compromised new release | Spring Boot 4.2.1, 5 days old when chosen | Official Maven Central artifacts of the Spring project; Trivy and Grype pass; the human accepted the age (A-2) |
| Tampering: a compromised npm package | `plist` 5.0.1 | Published 2026-11-06, over six weeks ago; exact version, with its integrity hash in the lockfile |
| Elevation of privilege: skipping a rewrite rule used for access control | `RewriteValve` in Tomcat below 11.0.29 | Not configured in any service; fixed by 11.0.30 |
| Denial of service: a crafted binary property list | `plist` 5.0.0 | Never installed: 3.1.1 has no binary parser, and 5.0.1 has the fix |

## Observability

No new logs, metrics or alerts. After a restart, `docs/check-system.bat` checks the four services'
`/actuator/health`, and each service's output is in its `run.log`.

## Rollout

1. The human approves this design. The branch is pushed and a pull request opened with the full
   workflow (no `fast-lane` label). CI covers AC-1 to AC-4 and AC-6; the PR quotes the local AC-5 output.
2. Merge. No running system changes (A-4).
3. When the backend is next started from this repository, the human:
   - notes the current commit, then runs `git pull`;
   - stops the services listening on ports 8280 to 8283 (`docs/DEPLOYMENT.md`, 1.6, which doesn't list
     `finance-service`'s 8283);
   - runs `docs/start-all.bat`, and checks that each `run.log` names Tomcat 11.0.30;
   - runs `docs/check-system.bat`, then tests on a phone: log in, open a trip, sync a throwaway finance
     transaction, and download an Excel export.

Rollback: revert the commits (or check out the noted commit), stop the services and run
`docs/start-all.bat` again. No migration has to be undone. The two commits can be reverted
separately.

## Test strategy

No new automated test: the change is versions only, and AC-1 is the check that failed first.

| AC | Proof |
|---|---|
| AC-1 | `pipeline/scan-vulns.sh`: exit 1 on `main`, exit 0 on the branch; in CI too. Trivy is the proof for CVE-2026-118028, because `.grype.yaml` ignores it |
| AC-2 | `unzip -l` on each jar; `pipeline/scan-grype.sh --built`, which CI also runs |
| AC-3 | `pipeline/check-java.sh`, locally and in CI |
| AC-4 | `pipeline/check-node.sh mobile-app`, locally and in CI; the bundle names from both builds in the PR |
| AC-5 | Run locally, output in the PR. Also run once: `simple-plist` writes and reads back a sample with every value type on both versions. Only binary values differ (`Uint8Array` instead of `Buffer`), and nothing here reads them |
| AC-6 | The PR's checks, and `bash pipeline/check-all.sh` |
| AC-7 | The human's checks in Rollout step 3 |

## Design review

<!-- Paste the 3-line summary from ai/agents/design-reviewer.md here. -->
Design review verdict:
