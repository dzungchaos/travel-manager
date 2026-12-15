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
  9.3.0 is newer than SDK 57's 9.1.0. npm accepts them (their peer range is `expo: *`), and CI
  doesn't build the native app, so nothing caught it.

Users see no feature or behaviour change.

## Acceptance criteria

- **AC-1** Given a clean checkout of the branch, When CI runs `npm ci` in `mobile-app`, Then it
  succeeds without `--force` or `--legacy-peer-deps`.
- **AC-2** Given the upgraded `package.json` and lockfile, When `npx expo install --check` and
  `npx expo-doctor` run, Then neither reports a package out of line with SDK 58.1.0 (any other
  expo-doctor warning is quoted in the PR for the human to accept or reject), and every package
  version the lockfile adds or changes was published on or before 2026-12-01 (checked against the
  npm registry, list in the PR).
- **AC-3** Given the upgrade, When `npm run typecheck`, `npm test` and
  `npx expo export --platform android` run, Then all three succeed, with the existing tests
  unchanged plus the characterization test in "Test strategy".
- **AC-4** Given `app.json`, Then `expo.version` is `1.1.0` and `expo.android.versionCode` is `2`,
  so the runtime version (policy `appVersion`) changes, and an EAS Update published for this build
  never reaches a phone still running an SDK 57 APK (runtime `1.0.0`).
- **AC-5** Given an APK built from the branch with `eas build --profile production` (R8 shrinking
  on, as in SDK 58), When the human installs it over the current app on an Android phone, Then it
  installs as an update, data from before the update is still there (the logged-in session, an
  offline finance transaction not yet synced), and these flows work:
  - login, and session restore after killing the app; register; change password; logout;
  - trips: list, create, detail; add an expense with the date picker; filter expenses by a date
    range; settlement; places, opening Google Maps; notes; Excel export and the share sheet;
  - friends: search by phone;
  - finance: add a transaction offline, sync, statistics;
  - theme switch, including following Android's dark mode.

  Together these use every native library the app has (react-native-paper and its icons,
  `expo-sqlite`, `expo-crypto`, NetInfo, `expo-secure-store`, AsyncStorage, `expo-file-system`,
  `expo-sharing`, the date picker, screens and safe-area). The human runs this.
- **AC-6** Given the APK from AC-5 on the test phone, When the human publishes an update from the
  branch with `eas update --branch production --environment production`, Then it reaches only
  runtime `1.1.0` (the test phone), the exported bundle contains the expected
  `EXPO_PUBLIC_GATEWAY_BASE_URL` (the `.hbc` check in the README), and after two restarts the
  app runs the update and still works (login and one trip screen).
- **AC-7** Given the PR, When CI runs, Then every check passes, and `bash pipeline/check-all.sh`
  passes locally. The human merges only after AC-5 and AC-6 pass.

## Assumptions

- **A-1** Phones run APKs from `eas build --profile production`, signed with the project's EAS
  keystore. An APK built locally with the debug keystore (README, "Build APK để cài thử") can't be
  updated by an EAS-signed one: that phone needs an uninstall and reinstall, which deletes local
  data, including finance transactions not yet synced. Sync them first.
- **A-2** Versions: SDK 58.1.0 (published 2026-11-26), not the newest 58.1.3 (2026-12-12), whose
  `bundledNativeModules.json` lists React Native 0.88.2 (2026-12-07). Every package version the
  upgrade resolves is published on or before 2026-12-01, so at least two weeks old, matching
  Dependabot's 14-day cooldown. The install runs with `npm_config_before=2026-12-01` set in the
  environment (npm's `before` setting; npm reads it from the environment, so it also applies when
  `npx expo install` runs npm), and AC-2 checks the result.
- **A-3** Target versions, from SDK 58.1.0's `bundledNativeModules.json`, except `@types/react`, which
  comes from `expo@58.1.0`'s own `devDependencies` (React 19.3's types; nothing enforces it):

  | Package | Now | After |
  |---|---|---|
  | `expo` | ~57.0.15 | ~58.1.0 |
  | `react` | 19.2.3 | 19.3.0 |
  | `react-native` | 0.86.2 | 0.88.1 |
  | `@types/react` | ~19.2.2 | ~19.3.0 |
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
  | `@expo/vector-icons`, `async-storage` 2.2.0, `netinfo` 12.0.1 | | unchanged |

  `npx expo install --fix` decides the final ranges; the PR lists any difference from this table.
  The other dependencies (React Navigation, react-native-paper, axios, TypeScript, sharp) aren't
  managed by the SDK and stay as they are, unless `npm ci` or `expo install --check` requires a
  change, which the PR then lists.
- **A-4** Jest: `jest-expo` 58 depends on Jest 30 packages, while the app pins `jest ~29.7.0`. Its peer
  range (`jest ^29 || ^30`) lets `npm ci` pass, but `npm test` may fail on the mix. If it does,
  `jest` goes to `~30` in this PR, at a version published on or before 2026-12-01 (the human agreed
  on 2026-12-15), and the PR says why.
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
- **A-7** Node: `mise.toml` pins Node 24, which mise resolves to 24.24.0; SDK 58 needs 24.3 or newer
  on the 24 line. CI uses the same mise pin.
- **A-8** Expo Go: SDK 58's release notes (2026-10-15) said Expo Go for SDK 58 would follow "within a
  few weeks". Whether it's out now wasn't checked. The device test uses an EAS APK, not Expo Go.
- **A-9** No ADR: the change is reversible (see "Rollout").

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
- iOS, and `web-app`.

## Architecture

No component changes: only the versions of the app's runtime and libraries (A-3), and the app version
in `app.json` (AC-4). `android/` is not committed: it is generated by `expo prebuild` or EAS Build, so
SDK 58's native code comes from the packages.

Alternatives considered:

| Option | Verdict |
|---|---|
| Merge #37 and raise React to 19.3 by hand | Rejected: React Native 0.88 on SDK 57 is a combination Expo doesn't build or support. |
| Revert #31, #33, #35 to SDK 57 versions and close #37 | Rejected: keeps the app on the older SDK, and Dependabot keeps proposing the same updates. Still the fallback if SDK 58 can't pass AC-5. |
| SDK 58.1.3 / React Native 0.88.2 | Rejected for now: under two weeks old (A-2). |
| **SDK 58.1.0 / React Native 0.88.1** | Chosen. |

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
| App start and screen changes | No slowdown the tester notices | AC-5, by hand |

## Failure modes

| Dependency / failure | Effect | Handling |
|---|---|---|
| A peer dependency conflict | `npm ci` fails in CI | AC-1; fix the ranges in this PR |
| Jest 29 and Jest 30 packages mixed | `npm test` fails | A-4: bump `jest` to `~30` |
| R8 removes code a library uses through reflection | A crash or broken feature in the release APK only | AC-5 uses every native library. Fix with a keep rule, or opt out of R8 through `expo-build-properties` in this PR, with the human's OK |
| An OTA update reaches a phone with different native code | Crash on start | AC-4: the version bump changes the runtime version |
| OTA updates don't apply on the new build (channel, runtime, missing EAS variable) | JS fixes can't reach phones after the rollout | AC-6, before the merge |
| The new APK won't install over the old one | The phone can't update | `versionCode` 2 (Android blocks a lower one); A-1 for the signing key |
| React Native 0.88 behaviour changes (W3C event dispatch, ScrollView keyboard insets) | UI glitches in forms | AC-5 covers the forms with the keyboard open |
| An SDK 58 module behaves differently on the device | A broken feature | AC-5; fix in this PR or fall back (see "Architecture") |

## Security

| Threat (STRIDE) | Where | Mitigation |
|---|---|---|
| Tampering: a compromised package version | npm install | Exact versions from Expo's SDK list, all at least two weeks old (A-2, checked by AC-2); lockfile committed; CI runs Trivy and Grype. (The new-dependency check only looks at newly added package names, so it doesn't apply here.) |
| Spoofing: a different APK replaces the app | Sideloaded install | Same EAS keystore; Android refuses an update signed with another key |
| Information disclosure: tokens after the update | `expo-secure-store` | Unchanged module version (58.0.3); AC-5 checks the session survives |

## Observability

N/A: the app has no crash reporting. The device tests (AC-5, AC-6) are the check. The EAS dashboard
shows builds and updates under runtime `1.1.0`.

## Rollout

1. PR, CI green (AC-1 to AC-4, AC-7).
2. The human builds an APK from the branch (`eas build --profile production`), installs it over the
   app on one phone, runs AC-5, then publishes an update from the branch and runs AC-6. Only the
   test phone has runtime `1.1.0`, so no other phone gets that update.
3. Merge.
4. Install the APK that passed AC-5 on the other phones; rebuild and test again only if `mobile-app`
   changed on `main` in the meantime. Sync unsynced finance transactions first, in case a phone
   turns out to need a reinstall (A-1). Old APKs keep working (the backend doesn't change), but get
   no more OTA updates: `eas update --branch production` from `main` now targets runtime `1.1.0`
   only. A JS fix for a phone still on `1.0.0` must be published from a checkout of the commit
   before this merge.

Rollback: before step 4, revert the PR. After new APKs are installed, a downgrade needs an SDK 57
build with `versionCode` 3, since Android won't install a lower one.

Docs: this PR updates the parts of `mobile-app/README.md` that name SDK 57 versions or behaviour (for
example the `expo-file-system` v57 note) and adds the version bump to its APK and OTA section. The
`docs/CHANGELOG.md` entry follows the merge (workflow step 9).

## Test strategy

| AC | Proof |
|---|---|
| AC-1 | `npm ci` locally and in CI (`pipeline/check-node.sh`) |
| AC-2 | Run locally: `npx expo install --check`, `npx expo-doctor`, and a registry check of each changed lockfile version's publish date. Output in the PR (not in CI) |
| AC-3 | CI runs `typecheck` and `test` (`check-node.sh` runs only the scripts the app defines); `npx expo export --platform android` runs locally, output in the PR |
| AC-4 | `app.json` diff; the runtime version EAS Build prints in step 2 of "Rollout" |
| AC-5, AC-6 | The human's device tests, with the checklist in the PR |
| AC-7 | `bash pipeline/check-all.sh` and the PR's CI checks |

Characterization test, written before the upgrade and passing on SDK 57: `ThemeProvider` in `system`
mode gives the dark theme when `useColorScheme()` returns `"dark"`, and the light theme for `"light"`
and for `null`. React Native 0.87 changed what that hook returns, so the test must still pass
unchanged on SDK 58.

## Design review

<!-- Paste the 3-line summary from ai/agents/design-reviewer.md here. -->
Design review verdict:
