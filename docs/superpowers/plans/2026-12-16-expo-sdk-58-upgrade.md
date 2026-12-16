# Plan: Upgrade mobile-app to Expo SDK 58

Design: [2026-12-15-expo-sdk-58-upgrade-design.md](../specs/2026-12-15-expo-sdk-58-upgrade-design.md)
(Approved by Dzung). Lane: full workflow (the change touches `package.json` and the lockfile).

Branch: `chore/expo-sdk-58`, already created from `main` at `a065149` and checked out in the main
checkout, so no worktree. Not pushed until the human says so (Task 9).

## How every app command runs

Run everything from `mobile-app/` in Git Bash.

- **Node:** before the first app command, compare `node --version` with `mise exec -- node --version`
  (AGENTS.md section 5). If they differ, run each app command as
  `MISE_ACTIVATE_AGGRESSIVE=1 mise exec -- <command>`, and tell the human.
- **Installs** (`npm install`, `npm ci`, `npx expo install`): set `npm_config_before=2026-12-01`
  (A-2). With it, `expo@~58.1.0` resolves to 58.1.0: 58.1.1 came out on 2026-12-02 (checked on the
  registry on 2026-12-16).
- **Expo checks** (`expo install --check` or `--fix`, `expo-doctor`): set `EXPO_OFFLINE=1` (A-2).
- Never `--force` or `--legacy-peer-deps` (AC-1).
- Three failed fixes of the same problem: stop and ask the human (rule 6).

## Impact (rule 3)

- `useColorScheme` has one caller, `src/context/ThemeContext.tsx:63`. No other code uses
  `Appearance`.
- The version bumps affect every screen. Typecheck, the tests and the bundle (Task 5) cover what CI
  can; the human's device test (AC-5) covers the rest.
- No app source change is planned (A-5). If typecheck or the tests force one, it is the smallest fix,
  listed in the PR.
- Something to watch in AC-5 rather than change: `app.json` sets `"userInterfaceStyle": "light"`,
  and `expo-system-ui` isn't installed. Expo needs that package to apply the setting on Android, so
  today the app ignores it and follows Android's dark mode. If dark mode stops being followed on
  SDK 58, this setting is the first suspect.

## Tasks

### Task 1: Baseline on SDK 57 (no commit)

- **Files:** none changed.
- **Do:** run the Node check, then `npm ci`, `npm run typecheck`, `npm test` and
  `npx expo export --platform android`.
- **Proves:** the starting point is green, so a later failure comes from the upgrade.
- **AC:** none.

### Task 2: Characterization test (commit 1, on SDK 57)

- **Files:** `mobile-app/__tests__/context/ThemeContext.test.tsx` (new).
- **Do:**
  - Render `ThemeProvider` with `createInMemoryPreferences()` as its `storage`, so no saved mode exists
    and the mode stays `"system"`.
  - Read `useThemeContext().isDark` through a small test component.
  - Wait for the provider's storage read to settle before asserting.
  - Cases: the hook returns `"dark"` → dark; `"light"` → light; `null` → light.
  - Mock `useColorScheme` with an untyped `jest.mock("react-native", ...)` factory that keeps the real
    module, for example `Object.create(jest.requireActual("react-native"))` with `useColorScheme`
    overridden. SDK 57's types don't allow `null`, so the mock stays untyped.
  - Avoid deep imports from `react-native/Libraries`: React Native 0.87 restricts them, and the test
    must pass unchanged on SDK 58.
  - Jest's default scheme is light, so the `"dark"` case passes only if the mock takes effect. That
    shows the test checks something.
- **Proves:** `npm run typecheck` and `npm test` pass on SDK 57.
- **Commit:** "Test: pin how ThemeProvider follows the system colour scheme".
- **AC:** AC-3 (the characterization test in "Test strategy").

### Task 3: Packages to SDK 58.1.0

- **Files:** `mobile-app/package.json`, `mobile-app/package-lock.json`.
- **Do:**
  1. Set every version in A-3's "After" column in `package.json`, and add `expo-font ~58.0.12` to
     `dependencies`. Leave the other dependencies as they are.
  2. `npm_config_before=2026-12-01 npm install`. On ERESOLVE, read the conflict: fix a range A-3
     covers, or stop and ask.
  3. Check the installed versions: `expo` 58.1.0, `react-native` 0.88.1, `react` 19.3.0.
  4. `EXPO_OFFLINE=1 npx expo install --check` must report nothing.
     - If it reports something, run `EXPO_OFFLINE=1 npm_config_before=2026-12-01 npx expo install --fix`.
     - Then compare the result with A-3. The PR lists every difference.
  5. Delete `node_modules`, then `npm_config_before=2026-12-01 npm ci`.
- **Proves:** `npm ci` passes without flags; the offline check passes.
- **AC:** AC-1 and AC-2 (versions in line).

### Task 4: App version and build script

- **Files:** `mobile-app/app.json`, `mobile-app/package.json`.
- **Do:**
  - `app.json`: set `expo.version` to `"1.1.0"`, and add `"versionCode": 2` to `expo.android` (the key
    doesn't exist today, so EAS used 1).
  - `package.json`: add the script `"build": "expo export --platform android"`. Its output, `dist/`,
    is already in `mobile-app/.gitignore`.
  - Leave `package.json`'s own `"version"` unchanged: the design doesn't ask for it.
- **Proves:** `npm run build` bundles the app (Task 5); the `app.json` diff shows AC-4.
- **AC:** AC-3 (the `build` script) and AC-4.

### Task 5: Verify, then commit the upgrade (commit 2)

- **Files:** none beyond Tasks 3 and 4. A small fix goes in only if a check forces it (A-5).
- **Do:**
  - Run `npm run typecheck`, `npm test` and `npm run build`. Expect the existing tests unchanged and the
    Task 2 test passing unchanged.
  - Run `EXPO_OFFLINE=1 npx expo-doctor@1.21.9` (published 2026-11-26). If it names 58.1.3's versions
    (AC-2 lists them), `EXPO_OFFLINE` didn't reach it: fix the environment and run it again. Keep the
    output for the PR.
  - **Publish-date check:** a throwaway Node script in the session scratchpad, not committed.
    - It compares `git show main:mobile-app/package-lock.json` with the new lockfile.
    - It lists every package entry added or changed, as `name@version`.
    - It reads each publish date from the npm registry and flags any after 2026-12-01.
    - The list goes in the PR.
- **Commit:** "Upgrade mobile-app to Expo SDK 58.1.0 (React Native 0.88.1, React 19.3.0)", with
  `package.json`, `package-lock.json` and `app.json`.
- **AC:** AC-1, AC-2 and AC-3.

### Task 6: README (commit 3)

- **Files:** `mobile-app/README.md`, in Vietnamese like the rest of the file.
- **Do:** change only what the design's Rollout "Docs" paragraph lists:
  - "Quyết định kỹ thuật": SDK 57 → SDK 58.
  - "Yêu cầu": Node `^22.13`, `^24.3`, `^26` or `>=27` (A-7); for development, an SDK 58 Expo Go
    build or a development build (A-8).
  - "Cấu hình & chạy": the same Expo Go note, and `npm run build` next to typecheck and test.
  - "Build APK để cài thử": Android Platform and Build-Tools 36 → 37.
  - The `expo-file-system` v57 note: first check the installed 58.x API, then reword it so it holds
    for SDK 58.
  - "Build APK + cập nhật OTA":
    - the bump to 1.1.0 with `versionCode` 2;
    - no more updates for runtime `1.0.0`;
    - the rule: any change to native dependencies or native config (`app.json` plugins) needs a
      `version` and `versionCode` bump and a new APK before the next `eas update`.
  - Leave the dated status lines alone (for example "3 test cho `LoginScreen`").
- **Proves:** re-read the diff; docs only.
- **Commit:** "Docs: mobile-app README for Expo SDK 58".
- **AC:** none directly; the design's Rollout "Docs".

### Task 7: Review

- **Do:**
  - Re-read `git diff main...HEAD`, and remove anything no AC or task asks for (rules 9 and 11).
  - Then run `ai/agents/spec-reviewer.md` in a fresh subagent, with the design doc and that diff.
  - Fix its findings, or bring them to the human. Run it again until the verdict is READY FOR PR.
- **AC:** all (coverage check).

### Task 8: Local gates

- **Do:** `bash pipeline/check-all.sh` in Git Bash, with the Node setting from "How every app
  command runs".
  - If Trivy or Grype report a fixable HIGH or CRITICAL vulnerability whose fix came out after
    2026-12-01: stop, and show the human the package, the versions and the advisory.
  - Take the fix only with their OK, and list it in the PR ("Failure modes").
  - Never ignore it or add a suppression.
- **AC:** AC-7 (local part).

### Task 9: Pull request (after the human's OK to push)

- **Do:** with the human's OK, push `chore/expo-sdk-58` and open the PR to `main`, following
  `.github/pull_request_template.md`. The PR has:
  - the lane: full workflow;
  - the "AI usage" section: `bash pipeline/ai-usage.sh --since 2026-12-15 --markdown`;
  - the AC-2 outputs (`expo install --check`, `expo-doctor`) and the publish-date list;
  - any difference from A-3, and any fix Task 5 needed;
  - the AC-5 and AC-6 checklist, copied from the design;
  - blanks for the human to fill in: the commit SHAs of the APK, U1 and U2; the APK sizes, old and
    new; the cold start times (or "no slowdown noticed");
  - a note that Dependabot PR #37 is superseded and can be closed.
- **AC:** AC-7 (CI part). No protected path changes, so no label is needed.

### Task 10: Device tests and merge (human)

- **Do:** Rollout step 2. Check there's no `mobile-app/android/` folder, then
  `eas build --profile production`. In the build log, check the prebuild step and runtime `1.1.0`.
  Then run AC-5 and AC-6, using throwaway accounts (A-10).
- **Then:** merge (Rollout step 3), then roll out to the other phones (step 4).
- After the merge, the `docs/CHANGELOG.md` entry follows `ai/agents/docs-writer.md` (workflow step 9).
- **AC:** AC-4 (the build log), AC-5, AC-6 and AC-7 (merge only after AC-5 and AC-6).

## AC coverage

| AC | Tasks |
|---|---|
| AC-1 | 3, 5; CI (`check-node.sh`) |
| AC-2 | 3, 5 (output in the PR) |
| AC-3 | 2, 4, 5; CI |
| AC-4 | 4; 10 (EAS build log) |
| AC-5, AC-6 | 10 (human) |
| AC-7 | 8, 9; 10 (merge) |

## How to run it

**Recommended: inline,** in one session with one final review (Task 7). The tasks share one lockfile
and must run in order, and most of the work is running commands and reading their output. Subagents
would add a reviewer per task for little gain.
