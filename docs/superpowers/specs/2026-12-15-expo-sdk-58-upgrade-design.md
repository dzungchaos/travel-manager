# Design: Upgrade mobile-app to Expo SDK 58

Status: In review
<!-- Draft -> In review -> Approved. Only a human sets Approved. -->
Approved by:
Brief: N/A: asked for in chat on 2026-12-15, after Dependabot PR #37 (react-native 0.86.2 → 0.88.1) failed `npm ci`.

## Goal

Move `mobile-app` from Expo SDK 57 (React Native 0.86.2, React 19.2.3) to Expo SDK 58.1.0 (React Native
0.88.1, React 19.3.0) in one change, with every Expo-managed package at the version SDK 58.1.0 lists.

Why now:
- Dependabot updates packages one at a time. #37 alone can't install: `react-native@0.88.1` needs
  `react@^19.3.0`, and SDK 57 pins React 19.2.3. React Native 0.88 belongs to SDK 58.
- #31, #33 and #35 (merged) left the app out of line with its SDK: `expo-secure-store ~58.0.3` and
  `expo-splash-screen ~58.0.15` are SDK 58 modules, and `@react-native-community/datetimepicker`
  9.3.0 is newer than SDK 57's 9.1.0. npm accepts them (their peer ranges are `expo: *` and
  `expo >=52.0.0`), and CI doesn't build the native app, so nothing caught it.

Users see no feature or behaviour change.

## Acceptance criteria

- **AC-1** Given a clean checkout of the branch, When CI runs `npm ci` in `mobile-app`, Then it
  succeeds without `--force` or `--legacy-peer-deps`.
- **AC-2** Given the upgraded `package.json` and lockfile:
  - When `npx expo install --check` runs with `EXPO_OFFLINE=1` (so it compares against the installed
    SDK 58.1.0's own list, A-2), Then it reports no package out of line.
  - When `npx expo-doctor@1.21.9` runs with `EXPO_OFFLINE=1`, Then it reports no problem. Its
    version check runs the project's `expo install --check` with the same environment, so no
    dependency-version warning is expected; one naming 58.1.3's versions (`expo ~58.1.3`,
    `react-native 0.88.2`, `expo-file-system ~58.0.18`, `expo-secure-store ~58.0.4`,
    `expo-sqlite ~58.0.19`, `expo-status-bar ~58.0.6`, `react-native-screens ~4.31.0`) means
    `EXPO_OFFLINE` didn't reach it, and the run is repeated. The PR quotes its output.
  - Every package version the lockfile adds or changes was published on or before 2026-12-01
    (checked against the npm registry, list in the PR), except a newer fixed version the human
    approved under the vulnerability rule in "Failure modes", which the PR lists.
- **AC-3** Given the upgrade, When `npm run typecheck`, `npm test` and `npm run build` run, Then all
  three succeed, with the existing tests unchanged plus the characterization test in "Test
  strategy". `build` is a new script, `expo export --platform android`, so CI bundles the app on
  this PR and on every later Dependabot PR (decided 2026-12-15).
- **AC-4** Given `app.json`, Then `expo.version` is `1.1.0` and `expo.android.versionCode` is `2`,
  so the runtime version (policy `appVersion`) changes, and an EAS Update published for this build
  never reaches a phone still running an SDK 57 APK (runtime `1.0.0`).
- **AC-5** Given an APK built from the branch with `eas build --profile production` (R8 shrinking
  on, as in SDK 58), When the human installs it over the current app on the test phone, Then it
  installs as an update, data from before the update is still there (the logged-in session, a
  throwaway offline finance transaction not yet synced, and a non-default theme choice), and these
  flows work, with the keyboard open in every form:
  - auth: login, and session restore after killing the app; register; forgot password; change
    password; edit profile; logout;
  - trips: list, create, detail; add a member; add an expense with the date picker; filter
    expenses by a date range; settlement, including confirming a payment received; places: add
    one, filter by date, open Google Maps; notes; Excel export and the share sheet;
  - friends: search by phone, accept and reject a request;
  - finance: add a transaction offline, sync, statistics, manage categories;
  - theme switch, including following Android's dark mode.

  Together these use every native library the app has (react-native-paper and its icons with
  `expo-font`, `expo-sqlite`, `expo-crypto`, NetInfo, `expo-secure-store`, AsyncStorage,
  `expo-file-system`, `expo-sharing`, the date picker, screens and safe-area, `expo-splash-screen`
  and `expo-status-bar` at every start, `expo-updates`), and logging in over plain HTTP proves
  `expo-build-properties`' `usesCleartextTraffic` still applies. The human runs this.
- **AC-6** Given the APK from AC-5 on the test phone, When the human runs `npm ci` and then publishes
  update U1 from the branch with `eas update --branch production --environment production` and one
  temporary, visible text change on the Profile screen (never committed), Then the phone shows that
  text after one or two restarts, and U1's exported bundle contains the expected
  `EXPO_PUBLIC_GATEWAY_BASE_URL` (the `.hbc` check in the README). Then the human runs `npm ci`
  again and publishes U2 the same way from the branch without the change; the text is gone after
  one or two restarts, U2's bundle passes the same `.hbc` check, and with U2 running the app still
  works: the session is restored after a restart, a trip opens, and a throwaway finance transaction
  syncs. U1 and U2 target runtime `1.1.0`, which only the test phone has; every phone that installs
  the new APK later gets U2.
- **AC-7** Given the PR, When CI runs, Then every check passes, and `bash pipeline/check-all.sh`
  passes locally. The human merges only after AC-5 and AC-6 pass.

## Assumptions

- **A-1** Phones run APKs from `eas build --profile production`, signed with the project's EAS
  keystore. An APK built locally with the debug keystore (README, "Build APK để cài thử") can't be
  updated by an EAS-signed one: that phone needs an uninstall and reinstall, which deletes local
  data, including finance transactions not yet synced. Sync them first.
- **A-2** Versions: SDK 58.1.0 (published 2026-11-26), not the newest 58.1.3 (2026-12-12), whose list
  has React Native 0.88.2 (2026-12-07). Every package version the upgrade resolves is published on
  or before 2026-12-01, so at least two weeks old, matching Dependabot's 14-day cooldown. The
  install runs with `npm_config_before=2026-12-01` in the environment (npm's `before` setting; npm
  reads it from the environment, so it also applies when `npx expo install` runs npm), and AC-2
  checks the result.

  Expo's tools compare against the version list on Expo's server, not the installed SDK's
  `bundledNativeModules.json`, unless `EXPO_OFFLINE` is set (Expo CLI's
  `getVersionedPackages.js`: "Prefer the remote versions over the bundled versions"). The server's
  SDK 58 list is now 58.1.3's. So `expo@58.1.0` is installed first, and `expo install --fix` and
  `expo install --check` run with `EXPO_OFFLINE=1` (decided 2026-12-15). Offline mode doesn't check
  `expo` itself, `jest`, `typescript`, `@types/react` or `@types/jest`: they're set by hand, from
  A-3. `expo-doctor` 1.21.9 fetches Expo's module list itself (for its peer and directory checks)
  and runs the project's `expo install --check` for versions; if that version check still uses the
  server list, it names 58.1.3's versions (AC-2 lists them). Those warnings stay until the app moves
  to 58.1.3; Dependabot can propose those versions from 2026-12-26, when its cooldown lets them
  through.
- **A-3** Target versions, from SDK 58.1.0's `bundledNativeModules.json`, except `expo` and the Jest
  and type packages (from `expo@58.1.0`'s own `devDependencies` and Expo's SDK 58 tool versions):

  | Package | Now | After |
  |---|---|---|
  | `expo` | ~57.0.15 | ~58.1.0 (lockfile: 58.1.0) |
  | `react` | 19.2.3 | 19.3.0 |
  | `react-native` | 0.86.2 | 0.88.1 |
  | `@types/react` | ~19.2.2 | ~19.3.0 |
  | `jest` | ~29.7.0 | ~30.5.2 (published 2026-09-18) |
  | `jest-expo` | ~57.0.4 | ~58.0.16 |
  | `expo-build-properties` | ~57.0.17 | ~58.0.12 |
  | `expo-crypto` | ~57.0.2 | ~58.0.9 |
  | `expo-file-system` | ~57.0.5 | ~58.0.15 |
  | `expo-secure-store` | ~58.0.3 | ~58.0.3 (unchanged) |
  | `expo-sharing` | ~57.0.14 | ~58.0.24 |
  | `expo-splash-screen` | ~58.0.15 | ~58.0.15 (unchanged) |
  | `expo-sqlite` | ~57.0.2 | ~58.0.18 |
  | `expo-status-bar` | ~57.0.1 | ~58.0.5 |
  | `expo-updates` | ~57.0.21 | ~58.0.23 |
  | `react-native-safe-area-context` | ~5.7.0 | ~5.11.1 |
  | `react-native-screens` | ~4.26.0 | ~4.30.1 |
  | `@react-native-community/datetimepicker` | 9.3.0 | 9.2.1 (back to the SDK's version) |
  | `expo-font` | (only through `expo`) | ~58.0.12 (published 2026-11-11), new direct dependency |
  | `@expo/vector-icons`, `async-storage` 2.2.0, `netinfo` 12.0.1, `typescript` ~6.0.3, `@types/jest` ^30.0.0 | | unchanged |

  `expo-font`: `@expo/vector-icons` 15.1.1 declares the peer `expo-font >=14.0.4`, which the app
  doesn't list today, so expo-doctor reports it missing. It becomes a direct dependency at SDK
  58.1.0's version (rule 7: the human agreed on 2026-12-15; https://docs.expo.dev/versions/latest/sdk/font/).

  The PR lists any difference from this table. The other dependencies (React Navigation,
  react-native-paper, axios, `@testing-library/react-native`, sharp) aren't on Expo's lists and stay
  as they are, unless `npm ci`, typecheck or the tests require a change, which the PR then lists.
- **A-4** Jest: `jest-expo` 58 depends on Jest 30 packages (its peer range is `jest ^29 || ^30`), and
  Expo's SDK 58 list expects `jest ~30.5.2`, so `jest` moves to 30 (the human agreed on 2026-12-15).
- **A-5** No app code change is expected. The code was searched for what React Native 0.87 removed
  (deep imports from `react-native/Libraries`, `InteractionManager`, `StatusBar`'s
  `backgroundColor`/`translucent`, `Modal`'s `animated`, a boolean `keyboardShouldPersistTaps`, the
  `Touchable` export, `NativeMethods`, `*Properties` types, typed component refs) and what SDK 58
  changed (`File.write()` is now async, `File.md5`, libSQL in `expo-sqlite`): none is used.
  `useColorScheme()` now returns `ColorSchemeName | null` instead of possibly `'unspecified'`;
  `ThemeContext` only compares it with `"dark"`, so it isn't affected. Expo CLI now sets
  `NODE_ENV` and loads `.env.<mode>` files to match: the repository has none (only `.env.example`),
  and EAS builds and updates read the EAS environment variables, which don't change. If typecheck
  or tests show otherwise, the smallest fix goes in this PR and is listed there.
- **A-6** The backend doesn't read the `User-Agent` header (no match in the four services).
  React Native 0.88's Android default now adds the app name and version to it.
- **A-7** Node: `mise.toml` pins Node 24, which mise resolves to 24.24.0; SDK 58 needs
  `^22.13.0 || ^24.3.0 || ^26.0.0 || >=27.0.0` (`expo@58.1.0`'s `engines`). CI uses the same mise pin.
- **A-8** Development runs: Expo's API lists an Expo Go build for SDK 58. Whether the Play Store's
  Expo Go currently supports SDK 58 wasn't checked; the updated README will say to use an SDK 58
  Expo Go build or a development build. The device tests use an EAS APK, not Expo Go.
- **A-9** No ADR: the change is reversible (see "Rollout").
- **A-10** AC-5 runs against the family's live backend. Register creates an account and forgot
  password creates a reset request, each sending the admin a Telegram message; accepting and
  rejecting a friend request needs a second account. The tests use throwaway accounts (one of them
  for change password, so no real password changes), and the human removes those accounts and
  their data in PostgreSQL afterwards, as the admin usually does.

## Open questions

None

## Out of scope

- Dependabot rules that stop single-package major updates of `expo-*`, `react` and `react-native`
  in `/mobile-app`. `.github/dependabot.yml` is protected; the human decides separately. Until then
  Dependabot will propose `datetimepicker` 9.3.0 again, and other single-package Expo updates; the
  human closes those (decided 2026-12-15).
- SDK 58.1.3 or React Native 0.88.2, and SDK 59 or React Native 0.89.
- Changing the runtime version policy, `appVersionSource`, or `autoIncrement` in `eas.json`.
- Using SDK 58 features (`File.digest()`, `requireConfirmation` in `expo-secure-store`,
  `updates.maxUpdatesToKeep`).
- A `lint` script for `mobile-app`.
- iOS, and `web-app`.

## Architecture

No component changes: only the versions of the app's runtime and libraries (A-3), the app version in
`app.json` (AC-4) and the new `build` script (AC-3). `android/` is not committed: it is generated by
`expo prebuild` or EAS Build, so SDK 58's native code comes from the packages.

Alternatives considered:

| Option | Verdict |
|---|---|
| Merge #37 and raise React to 19.3 by hand | Rejected: React Native 0.88 on SDK 57 is a combination Expo doesn't build or support. |
| Revert #31, #33, #35 to SDK 57 versions and close #37 | Rejected: keeps the app on the older SDK, and Dependabot keeps proposing the same updates. Still the fallback if SDK 58 can't pass AC-5. |
| SDK 58.1.3 / React Native 0.88.2 now, or wait for it until 2026-12-26 | Rejected (2026-12-15): under two weeks old now; waiting holds everything for 11 days. |
| **SDK 58.1.0 / React Native 0.88.1, Expo checks offline** | Chosen. |

## API

N/A: no API contract change. The app calls the same gateway endpoints.

## Data design

N/A: no schema change. The local data (SQLite through `expo-sqlite` for offline finance, tokens in
`expo-secure-store`, preferences in AsyncStorage) must survive an in-place APK update; AC-5 checks it.
SDK 58 removes only libSQL from `expo-sqlite`, which the app doesn't use.

## Cache design

N/A: no caching change.

## Non-functional requirements

| Metric | Target | How we verify |
|---|---|---|
| APK size | Recorded, not a gate | The human notes the current production APK's size from the EAS dashboard and the new one's, in the PR |
| Cold start | Recorded, not a gate | If `adb` is at hand: `adb shell am start -W` (TotalTime) on the test phone, with the old APK before installing the new one and then with the new one, in the PR; otherwise "no slowdown noticed" from AC-5 |

## Failure modes

| Dependency / failure | Effect | Handling |
|---|---|---|
| A peer dependency conflict | `npm ci` fails in CI | AC-1; fix the ranges in this PR |
| Jest 30 with jest-expo 58 or Testing Library | `npm test` fails | AC-3; smallest fix in this PR (A-5) |
| R8 removes code a library uses through reflection | A crash or broken feature in the release APK only | AC-5 uses every native library. Fix with a keep rule, or opt out of R8 through `expo-build-properties` in this PR, with the human's OK |
| A stale `mobile-app/android/` folder is uploaded to EAS (`docs/ARCHITECTURE.md` records this happening) | EAS skips prebuild: SDK 57 native code, old `versionCode`, `app.json` changes ignored | Rollout step 2: no such folder, and the build log shows the prebuild step |
| An OTA update reaches a phone with different native code | Crash on start | AC-4 for the new build; Rollout step 4 for the phones on `1.0.0` |
| OTA updates don't apply on the new build (channel, runtime, missing EAS variable) | JS fixes can't reach phones after the rollout | AC-6, before the merge, with a visible marker |
| The new APK won't install over the old one | The phone can't update | `versionCode` 2 (Android blocks a lower one); A-1 for the signing key |
| React Native 0.88 behaviour changes (W3C event dispatch, ScrollView keyboard insets) | UI glitches in forms | AC-5, with the keyboard open in every form |
| An SDK 58 module behaves differently on the device | A broken feature | AC-5; fix in this PR or fall back (see "Architecture") |
| Trivy or Grype flag a fixable HIGH or CRITICAL vulnerability whose fix was published after 2026-12-01 | AC-7 fails | Stop and show the human the package, versions and advisory; with their OK, take the fixed version despite the two-week rule and list it in the PR (decided 2026-12-15). Never ignore or suppress it |
| A bad U2 (wrong EAS environment, local packages differing from the lockfile) | Every phone that installs the new APK runs a broken bundle | AC-6: `npm ci` before each update, the `.hbc` check and a smoke test with U2 running |

## Security

| Threat (STRIDE) | Where | Mitigation |
|---|---|---|
| Tampering: a compromised package version | npm install | Versions from Expo's SDK 58.1.0 list, all at least two weeks old (A-2, checked by AC-2), pinned exactly by the committed lockfile; CI runs Trivy and Grype. The new-dependency check looks only at newly added package names: here just `expo-font` (first published 2018), which it accepts. |
| Spoofing: a different APK replaces the app | Sideloaded install | Same EAS keystore; Android refuses an update signed with another key |
| Information disclosure or lockout: tokens after the update | `expo-secure-store` | The phones' native module changes from the version in their APK (SDK 57's, unless it was built after #31) to 58.0.3. AC-5 checks the session survives the update |

## Observability

N/A: the app has no crash reporting. The device tests (AC-5, AC-6) are the check. The EAS dashboard
shows builds and updates under runtime `1.1.0`.

## Rollout

1. PR. CI covers AC-1, AC-3 and AC-7; the PR quotes the local AC-2 output.
2. The human checks there is no `mobile-app/android/` folder, builds an APK from the branch
   (`eas build --profile production`), and checks the build log shows the prebuild step and runtime
   `1.1.0` (AC-4). On the test phone, they record the old APK's cold start (if `adb` is at hand),
   install the new APK over it, run AC-5, then AC-6 (U1, then U2). Only the test phone has runtime
   `1.1.0`, so no other phone gets U1 or U2. The test phone is one whose finance data is synced,
   using throwaway data for the tests: if the test needs another build or a way back to `1.0.0`,
   uninstalling and reinstalling there loses nothing. The PR records the commit the APK, U1 and U2
   came from. Any later change under `mobile-app/` other than docs means a new APK and AC-5 and
   AC-6 again.
3. Merge.
4. Install the APK that passed AC-5 on the other phones; rebuild and test again only if `mobile-app`
   changed on `main` in the meantime. Sync unsynced finance transactions first, in case a phone turns
   out to need a reinstall (A-1). On each phone, check after the install that the session and the
   theme choice survived: the phones may run different `1.0.0` builds. If they didn't, stop
   installing on the remaining phones, log in again on that phone, and fix it in a new `1.1.0` APK
   (`versionCode` 3, tested as in step 2) before going on. Phones that install it get
   U2, the newest update for runtime `1.1.0`, which has the same code as the merge. Old APKs keep
   working (the backend doesn't change).

   Updates for runtime `1.0.0`: none from now on (decided 2026-12-15). Nothing shows which build a
   phone runs, and since #31, #33 and #35 `main` has SDK 58 modules the `1.0.0` APKs may not have,
   so an update from `main` now could crash those phones. A phone that needs a fix gets the `1.1.0`
   APK. After the merge, `eas update --branch production` from `main` targets runtime `1.1.0` only.

Rollback: before step 4, revert the PR. After new APKs are installed, a downgrade needs an SDK 57
build with `versionCode` 3, since Android won't install a lower one.

Docs: this PR updates `mobile-app/README.md` where it names SDK 57 versions or behaviour (for example
the `expo-file-system` v57 note), the Node requirement (now `^22.13`, `^24.3`, `^26` or `>=27`), the
development setup (an SDK 58 Expo Go build or a development build), the local APK build's Android
SDK needs (React Native 0.87 raised `compileSdk` and Build-Tools from 36 to 37), the new `build`
script, and in its APK and OTA section: the version bump, the "no more `1.0.0` updates" rule, and
the rule behind it, that any change to native dependencies or native config (`app.json` plugins)
needs a `version` and `versionCode` bump and a new APK before the next `eas update`. The
`docs/CHANGELOG.md` entry follows the merge (workflow step 9).

## Test strategy

| AC | Proof |
|---|---|
| AC-1 | `npm ci` locally and in CI (`pipeline/check-node.sh`) |
| AC-2 | Run locally with `EXPO_OFFLINE=1`: `npx expo install --check` and `npx expo-doctor@1.21.9`; plus a registry check of each changed lockfile version's publish date. Output in the PR (not in CI) |
| AC-3 | CI runs `typecheck`, `test` and the new `build` (`check-node.sh` runs the scripts the app defines) |
| AC-4 | `app.json` diff; the runtime version in the EAS build log (Rollout step 2) |
| AC-5, AC-6 | The human's device tests, with the checklist in the PR |
| AC-7 | `bash pipeline/check-all.sh` and the PR's CI checks |

Characterization test, written before the upgrade and passing on SDK 57: `ThemeProvider` in `system`
mode gives the dark theme when `useColorScheme()` returns `"dark"`, and the light theme for `"light"`
and for `null`. React Native 0.87 changed what that hook returns, so the test must still pass
unchanged on SDK 58. SDK 57's types don't allow `null` from the hook, so the test mocks it with an
untyped `jest.mock` factory (or a cast), and it passes both `npm run typecheck` and `npm test` on
SDK 57 in its own commit, before the upgrade commit.

## Design review

<!-- Paste the 3-line summary from ai/agents/design-reviewer.md here. -->
Design review verdict: APPROVE (fourth review: 0 Blocker, 0 Major, 6 Minor; the 6 Minor findings and the reviewer's question about test accounts (A-10) were applied afterwards)
Date: 2026-12-15
Reviewer: Claude Code, Claude Opus 5.5 (claude-opus-5-5), fresh session per review; earlier reviews the same day: APPROVE WITH CHANGES three times, each fixed
