# Design: Clear the Tomcat and plist vulnerability findings

Status: Approved
Approved by: Dzung
Brief: N/A: asked for in chat on 2026-12-22, after `pipeline/scan-vulns.sh` (Trivy) failed on `main` (1b5f192).

## Goal

Make the vulnerability scans pass again, without a scan exception. `main` (1b5f192) passed CI on
2026-12-21, but fails locally with Trivy's newer database:

- locally, `scan-vulns.sh` reports both findings below, so `pipeline/check-all.sh` can't pass;
- in CI, the next pull request is expected to fail on `plist` only. CI's Trivy doesn't see Tomcat (A-9).

| Finding | Where | What it means here |
|---|---|---|
| CVE-2026-118028, critical: Tomcat's `RewriteValve` keeps processing after a matching `[F]`, `[G]` or `[R]` rule | `tomcat-embed-core` 11.0.27, from Spring Boot 4.2.0, in the four services | The code is in the jars, but no service configures a `RewriteValve`, so it isn't reachable |
| CVE-2026-124078, high: a small binary property list can exhaust memory | `plist` 3.1.1 in `mobile-app`'s lockfile | A false alarm for this version: the advisory covers every version below 5.0.1, but the binary parser it describes (`parseBinary`) first appears in 5.0.0 |

So this change keeps the libraries current and CI usable. It doesn't close a hole known to be
exploitable in this system. Users see no change.

## Acceptance criteria

- **AC-1** Given the branch and a local Maven repository filled by `pipeline/check-java.sh`, When
  `bash pipeline/scan-vulns.sh` runs locally, Then it exits 0 and reports no HIGH or CRITICAL
  vulnerability, with `tomcat-embed-core` 11.0.30 resolved in all four services. On `main` the same run
  exits 1 with five findings: Tomcat in each of the four services, and `plist`. With an empty Maven
  repository Trivy doesn't find Tomcat, and the check would pass without looking.
- **AC-2** Given the four services built from the branch, Then each jar contains `tomcat-embed-core`
  11.0.30 and no other version, and `bash pipeline/scan-grype.sh --built` exits 0.
- **AC-3** Given the branch, When `./mvnw verify` runs in each service, Then it succeeds with the
  existing tests unchanged: 14 in `gateway-service`, 34 in `finance-service`, 47 in `trip-service` and
  48 in `user-service`.
- **AC-4** Given a clean checkout, When `npm ci`, `npm run typecheck`, `npm test` and `npm run build`
  run in `mobile-app`, Then all succeed without `--force` or `--legacy-peer-deps`, the lockfile has
  exactly one `plist`, 5.0.1, and the exported Android bundle has the same file name (a content hash)
  as the one built from `main`.
- **AC-5** Given `plist` 5.0.1 installed in `mobile-app`, When Node loads `xcode` and `simple-plist` and
  uses them to write and read back a property list (command in "Test strategy"), Then the values match
  and the command exits 0.
- **AC-6** Given the pull request, When CI runs, Then every check passes, `bash pipeline/check-all.sh`
  passes locally, and the diff touches no protected file and adds no suppression.
- **AC-7** Given the live backend restarted with this change, When the human runs the checks in "Rollout"
  step 3, Then all pass. This happens after the merge.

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
- **A-4** The live backend runs on the owner's old PC from a clone of this repository, in
  `E:\Projects\Learn\ClaudeVibeCode\travel-manager` (the human, 2026-12-22). Merging changes nothing
  there until the services are restarted from an updated clone. `docs/start-all.ps1` can't do that as it
  is: line 7 fixes its folder to `D:\Projects\Learn\ClaudeVibeCode\travel-manager`. Each service folder
  needs its `.env`, which git ignores.
- **A-5** Spring Boot 4.2.1's release notes list two items under "Attention Required", both about gRPC. No
  service has gRPC on its classpath, so no configuration change is needed.
- **A-6** No new APK or OTA update is needed for this change: the exported bundle is identical (AC-4), and
  `plist` never reaches the app. The open device tests of the Expo SDK 58 design (its AC-5 and AC-6)
  need a fresh APK in any case, because `mobile-app` changed on `main` after that work was merged.
- **A-7** `plist` 5 is an ES module that `simple-plist` loads with `require()`, which works without a flag
  from Node 22.12. Expo's page on its build servers lists Node 22.23.2 for the `sdk-58` Android image
  (https://docs.expo.dev/build-reference/infrastructure/, read on 2026-12-22), and `expo` 58.1.0 itself
  requires 22.13 or newer. `eas.json` pins neither image nor Node version; the next build log shows them.
- **A-8** No separate plan and no ADR: the change is six files, already built, and easy to reverse.
- **A-9** In CI, the `vulns` job never gets the Maven cache that the `java` job saves, because the two
  list different paths and GitHub's cache action only matches identical lists. Its log on `main` says
  `Cache not found`, and Trivy then skips most Maven dependencies. `scan-grype.sh --built` does see
  Tomcat in CI, but `.grype.yaml` ignores CVE-2026-118028. So Tomcat's fix is proven locally only. The
  human chose Spring Boot 4.2.1 again on 2026-12-22, knowing this.

## Open questions

None

## Out of scope

- Removing `CVE-2026-118028` from `.grype.yaml`, and other stale entries there and in `.trivyignore`.
  Both files are protected; the human removes the entries after the merge. Without that line, CI's
  `scan-grype.sh --built` checks Tomcat for it.
- The cache paths in `.github/workflows/ci.yml` (A-9). The file is protected and comes from the
  pipeline's template, which has the same mismatch, so it is fixed there.
- The fixed folder in `docs/start-all.ps1` (A-4).
- Correcting the documents that still say Spring Boot 4.1.0 (`AGENTS.md` section 1, `docs/CLAUDE.md`,
  and the `CLAUDE.md` or `README.md` of three services).
- Moving the backend to the new PC.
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
Android-only app doesn't have. `@expo/config-plugins` loads `xcode` only when it is needed: evaluating
the config (`npx expo config --type introspect`) loads none of the three. Whether an Android build on EAS
loads them wasn't traced. If it does, AC-5 shows that it works on Node 24, and A-7 covers the Node 22 on
EAS.

Alternatives considered:

| Option | Verdict |
|---|---|
| **Tomcat: Spring Boot 4.2.1** | Chosen (A-2). One line per service and no pin left behind. |
| Tomcat: stay on 4.2.0 and set `tomcat.version` to 11.0.30 | Rejected: it changes only 3 jars, but the pin must be removed later, or it holds Tomcat back when Spring Boot moves on. |
| Tomcat: wait until 2026-12-31, when 4.2.1 is two weeks old | Rejected: CI would pass without it (A-9), but the local `check-all.sh`, part of the definition of done, would fail until then. The owner still decides when to restart the backend. |
| **plist: override to 5.0.1** | Chosen (A-3). The first fixed version, published 2026-11-06. |
| plist: an exception in `.trivyignore` | Rejected: accurate, because 3.1.1 isn't affected, but an entry with an expiry date has to be renewed until `simple-plist` moves on, and its last release was in 2022. |
| plist: wait for an update of `simple-plist` or `xcode` | Rejected: the `latest` releases (1.3.1 and 4.0.0), and `simple-plist` 1.4.0, still lead to `plist` 3. |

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
| Maven Central can't be reached at the restart | The service doesn't start, because `mvn spring-boot:run` can't download the new jars | Rollout step 3 downloads them before stopping anything |
| `docs/start-all.bat` or `docs/check-system.bat` is used for the restart | The wrong folder starts (A-4). If the gateway doesn't answer in time, `start-all.ps1` also replaces the Cloudflare tunnel, changes the Vercel variable and redeploys the web app; `check-system.bat` runs it when any check fails | Rollout step 3 uses neither |
| `plist` 5 can't be loaded on EAS Build | The APK build stops with an error; phones aren't affected | A-7; set `node` in `eas.json` to a full version, such as 24.24.0 (what `mise.toml` resolves to today) |
| A later Expo release needs another `plist` version | `npm` keeps forcing 5.0.1 | Remove the override once `simple-plist` accepts 5.0.1 or newer; the commit message says so |

## Security

| Threat (STRIDE) | Where | Mitigation |
|---|---|---|
| Tampering: a compromised new release | Spring Boot 4.2.1, 5 days old when chosen | Official Maven Central artifacts of the Spring project; Trivy and Grype pass; the human accepted the age (A-2) |
| Tampering: a compromised npm package | `plist` 5.0.1 | Published 2026-11-06, over six weeks ago; exact version, with its integrity hash in the lockfile |
| Elevation of privilege: skipping a rewrite rule used for access control | `RewriteValve` in Tomcat below 11.0.29 | Not configured in any service; fixed by 11.0.30 |
| Denial of service: a crafted binary property list | `plist` 5.0.0 | Never installed: 3.1.1 has no binary parser, and 5.0.1 has the fix |

## Observability

No new logs, metrics or alerts. Each service has `/actuator/health`, and its output, including the Spring
Boot and Tomcat versions at the start, is in its `run.log`.

## Rollout

1. The human approves this design. The branch is pushed and a pull request opened with the full
   workflow (no `fast-lane` label). CI covers AC-3, most of AC-4 and the `--built` scan of AC-2. The PR
   quotes the local output for the rest: the Trivy run with its Tomcat versions (AC-1), the Tomcat jar in
   each service (AC-2), the two bundle names (AC-4) and the command in AC-5.
2. Merge. The live backend doesn't change yet (A-4).
3. On the old PC, at a time the owner picks, in the clone on `E:`:
   - check that each of the four service folders has its `.env`, and copy in any that is missing:
     `run-service.ps1` skips a missing one without a message;
   - check that each folder has a `run.log`. If one is missing, that service was started from another
     folder: note which one, because a rollback starts it from there;
   - note the current commit (`git log -1`) and the Spring Boot version in each `run.log`, then run
     `git pull`. This also brings every other change merged since the services were last started;
   - in each service folder run `mvn dependency:go-offline`, which downloads the new jars while the old
     version keeps running;
   - stop the services listening on ports 8280 to 8283 (`docs/DEPLOYMENT.md`, 1.6, which doesn't list
     `finance-service`'s 8283). Leave Redis, PostgreSQL and `cloudflared` running;
   - start each service in its own window, `gateway-service` last:
     `powershell -ExecutionPolicy Bypass -File docs\run-service.ps1 -ServiceDir <full path of the service folder>`;
   - note the time from the first stop to the last `UP`;
   - check that `http://localhost:<port>/actuator/health` says `UP` on all four ports, and that each
     `run.log` names Tomcat 11.0.30;
   - on a phone: log in, open a trip, sync a throwaway finance transaction, and download an Excel
     export. Open the web app and log in.

Rollback: check out the commit noted in step 3, stop the services and start them the same way. If their
`run.log` showed an older Spring Boot version than that commit has, go back to the commit they were
really started from. The old jars are still in that PC's local Maven repository. This change has no
migration to undo; if the pull brought others, check them first. In the repository, the two commits can
be reverted separately.

## Test strategy

No new automated test: the change is versions only, and AC-1 is the check that failed first.

| AC | Proof |
|---|---|
| AC-1 | Local only (A-9): `pipeline/check-java.sh`, then `pipeline/scan-vulns.sh`; exit 1 on `main`, exit 0 on the branch. The script prints only counts, so the first command below lists the Tomcat version Trivy resolved in each service. Trivy is the proof for CVE-2026-118028, because `.grype.yaml` ignores it |
| AC-2 | Local: `unzip -l` on each jar. Local and CI: `pipeline/scan-grype.sh --built` |
| AC-3 | `pipeline/check-java.sh`, locally and in CI |
| AC-4 | `pipeline/check-node.sh mobile-app`, locally and in CI; the bundle names of both builds, compared in the PR |
| AC-5 | Local, the second command below. A fuller sample with every value type was also compared on both versions: only binary values differ (`Uint8Array` instead of `Buffer`), and nothing here reads them |
| AC-6 | The PR's checks, and `bash pipeline/check-all.sh` |
| AC-7 | The human's checks in Rollout step 3 |

AC-1, in the repository root after `pipeline/check-java.sh`, in Git Bash (four lines with 11.0.30):

```bash
mise exec -- trivy fs --quiet --scanners vuln --offline-scan --list-all-pkgs --format json \
  --skip-dirs '**/node_modules' . |
  mise exec -- jq -r '.Results[] | .Target as $t | .Packages[]? |
    select(.Name == "org.apache.tomcat.embed:tomcat-embed-core") | "\($t) \(.Version)"'
```

AC-5, in `mobile-app` after `npm ci`, in Git Bash:

```bash
mise exec -- node -e '
const r = require("module").createRequire(require.resolve("xcode"));
r("xcode");
const p = r("simple-plist");
const v = p.parse(p.stringify({ a: 1, b: ["x"] }));
if (v.a !== 1 || v.b[0] !== "x") process.exit(1);
console.log("plist round trip OK");'
```

On the owner's new PC, Java checks must run from a normal terminal: inside the Claude desktop app's own
shell the JDK can't open its internal sockets, and four `TelegramUpdatePollerTest` tests fail with
`Unable to establish loopback connection`. A program that only opens a `Selector` fails there too, and
works in the terminal.

## Design review

<!-- Paste the 3-line summary from ai/agents/design-reviewer.md here. -->
Design review verdict: APPROVE (second review: 0 Blocker, 0 Major, 5 Minor; the 5 Minor findings were applied afterwards. First review the same day: APPROVE WITH CHANGES, 4 Major and 4 Minor, all fixed)
Date: 2026-12-22
Reviewer: Claude Code, Claude Opus 5.6 (claude-opus-5-6), a fresh review agent for each review, neither of which wrote the design
