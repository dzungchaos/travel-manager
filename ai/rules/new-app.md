# Adding a new app

Part of the rules in `AGENTS.md`. Read it before you create an app. Apps are deployed as Docker images on Kubernetes (kustomize).

1. Create `apps/<app-name>/` (lowercase, kebab-case).
2. Copy the matching `templates/docker/Dockerfile.*` as `Dockerfile`, `templates/docker/dockerignore` as
   `.dockerignore`; web apps also `templates/docker/nginx-spa.conf` as `nginx.conf`.
3. Copy `templates/k8s/` to `k8s/base/<app-name>/`, replace `APP_NAME` and `HEALTH_PATH_*`, and add
   `- <app-name>` to `resources:` in `k8s/base/kustomization.yaml`.
4. Add the quality tooling: Java `templates/java/pom-quality.xml` + `ArchitectureTest.java`; Node
   ESLint or oxlint + `templates/node/stryker.config.json` + `templates/node/.dependency-cruiser.cjs`.
   Another language: `templates/custom/pipeline-check.example.sh` as `pipeline-check.sh`, with the
   app's own build, lint and test commands (`ai/rules/other-languages.md`); ask a human to pin the
   language in `mise.toml`. `pipeline/check-quality-config.sh` fails CI without them.
5. Add `apps/<app-name>/README.md`: purpose, how to run, env vars.
6. On GitHub, ask a human to cover the app in `.github/dependabot.yml` (protected): below the
   pipeline's block, the entry for its kind (`npm`, `maven`, `gradle`, `docker`; other languages:
   `pip`, `uv`, `gomod`, `cargo`, `bundler`, `composer`, `nuget`) must list its folder or `/apps/*`.
