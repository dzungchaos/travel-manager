# Data (PostgreSQL + Flyway)

Part of the rules in `AGENTS.md`. Read it before you change the database schema, a migration or a query on a large table.

Stack: PostgreSQL (version `POSTGRES_VERSION`, set in `pipeline.env`), Flyway migrations.

- Schema changes only through Flyway migrations in `src/main/resources/db/migration/`:
  `V<version>__<description>.sql` (once) or `R__<description>.sql` (repeatable).
- **Never edit, rename or delete a versioned migration** that exists on main: add a new one (CI enforces it).
- New migrations must pass Squawk (CI): start with `SET lock_timeout` and `SET statement_timeout`;
  use expand-then-contract for renames and type changes so the running version keeps working.
- Indexes on existing tables: a migration of their own: the two `SET`s (a generous `statement_timeout`,
  e.g. `'1h'`), then one `CREATE INDEX CONCURRENTLY IF NOT EXISTS` and nothing else. The app needs
  `spring.flyway.mixed=true` (Flyway runs that migration outside a transaction instead of refusing
  the `SET`s) and `spring.flyway.postgresql.transactional-lock=false` (otherwise `CONCURRENTLY` waits
  for Flyway's own lock transaction until `lock_timeout` cancels it).
- Enforce invariants in the database (`NOT NULL`, `UNIQUE`, `CHECK`, foreign keys). `timestamptz` for
  time, `numeric` for money. Integration tests run the migrations on real PostgreSQL (Testcontainers).
- If Squawk flags something you believe is safe, stop and ask: only a human may exclude a rule in `.squawk.toml`.
