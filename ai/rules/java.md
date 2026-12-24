# Java / Spring Boot

Part of the rules in `AGENTS.md`. Read it before you write or change Java code.

Stack: Java (version in `mise.toml`), Spring Boot (version in `AGENTS.md` section 1), Maven wrapper
(Gradle also supported).

- Package by feature, not by layer. Config via environment variables / `application.yml`; no secrets in code.
- Add everything in `templates/java/pom-quality.xml` to the app's `pom.xml`. Before you do, check Maven
  Central for newer releases of its versions (look them up, never guess: Maven fails on versions that don't exist).
  `./mvnw verify` then runs tests (Testcontainers for databases), **Spotless**, **JaCoCo** (≥ 80% lines),
  **SpotBugs + Find Security Bugs**, **PMD**; `pipeline/check-mutation.sh` runs **PIT** (≥ 70% mutants killed).
- Copy `templates/java/ArchitectureTest.java` into the tests and set the base package. It must
  describe the architecture in the approved design.
- Actuator probes `/actuator/health/liveness` and `/actuator/health/readiness`; listen on 8080.
- Make wrappers executable in git: `git update-index --chmod=+x mvnw`.
