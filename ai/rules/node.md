# Node / TypeScript (services and frontends)

Part of the rules in `AGENTS.md`. Read it before you write or change JavaScript or TypeScript code.

Stack: TypeScript with `"strict": true`; frontends use React or Vue with Vite (choice in `AGENTS.md`
section 1); npm with `package-lock.json` committed (existing apps may use pnpm or yarn).

- `package.json` defines `lint`, `typecheck`, `test`, `build`: CI runs all four.
- ESLint or oxlint (oxlint is Vite's default) + Prettier; Vitest with 80% line coverage for new apps and
  the `lcov` coverage reporter (for SonarQube).
- Mutation testing: devDependencies `@stryker-mutator/core` and `@stryker-mutator/vitest-runner`, plus
  `templates/node/stryker.config.json` copied to the app folder (≥ 70% mutation score).
- Architecture rules: devDependency `dependency-cruiser` plus `templates/node/.dependency-cruiser.cjs`
  (no cycles, no imports of missing or undeclared packages); add the feature boundaries from the design.
- Services: `GET /healthz` and `GET /readyz`, port 8080. Frontends: Vite output in `dist/`, served by nginx.
