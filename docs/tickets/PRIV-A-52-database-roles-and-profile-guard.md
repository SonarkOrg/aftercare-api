# PRIV-A-52 — Run the API as a non-owner database role and refuse unknown profiles

| Field | Value |
|---|---|
| Source | EFVP action A-52 (`docs/compliance/README.md`, `efvp-produit.md` §10, §7.1, §8.2); risks R-02, R-10 |
| Severity / gate | High / Prod |
| Status | implemented and lead-verified 2026-11-27 (review fixes applied, full gate green), awaiting commit |
| Type | code + ops-doc |
| Size | M (1-2 days) |
| Depends on | none (lands after phase 1B is merged: `R/application.yml` and `README.md` are 1B-owned files) |
| Batch | B1 |

Phase labels: EFVP "1A" = spec r3 1A + 1B; EFVP "1B" = spec r3 1C. Line numbers are at API HEAD `02d00e9`.

## Why
LRSSS art. 105 al. 2 par. 3° (security measures in the governance policy) and r.2 art. 6 (yearly review of security
measures) assume the protections we describe actually hold. Today the API connects as the `postgres` superuser by
default, so the application-level "append-only" audit log (R-10) and any future DB-level protection (A-15) mean
nothing, and a SQL injection could reach code execution on the database host (`COPY … TO PROGRAM`, R-02). This
ticket also introduces the **shared deployed-profile helper** that every "fail startup outside `local`" guard
(A-08, A-19, A-21, A-46, A-49) uses.

## Current state (verified in code)
- `R/application.yml:13` `username: ${DB_USERNAME:postgres}`; `:12` `DB_URL` default without `sslmode`; `:14`
  password without default.
- `R/application.yml:27-32`: Flyway uses the same datasource as the runtime (no `spring.flyway.user`), so the runtime
  role must own the schema to migrate it.
- `R/application-local.yml:4` uses role `aftercare`; `docker-compose.yml:4` creates it as `POSTGRES_USER`, which the
  official image makes a **superuser** (local only; must never be copied to a deployment).
- No code queries `pg_roles` or checks ownership (`git grep -n pg_roles HEAD` → nothing).
- `M/Services/jobs/RetentionService.java:354` deletes from `audit_events` natively, so the runtime role still needs
  `DELETE` on that table until A-15 adds a SECURITY DEFINER purge function.
- Tests run with **no active profile** (`src/test/resources/application.yml` has no `spring.profiles.active`; only
  `DevTokenTests` and `LocalProfileTests` use `@ActiveProfiles("local")`), so today "not local" also means "tests".
  Every guard keyed on `!local` would break `mvn test`.
- `R/application-dev.yml`, `-qa.yml`, `-staging.yml`, `-prod.yml` are empty files; nothing rejects a run with no
  profile at all.

## Change
1. **`M/config/DeploymentProfiles.java`** (final, static, no Spring beans):
   - `ENVIRONMENT_PROFILES = [local, test, dev, qa, staging, prod]`.
   - `String environmentOf(Environment env)`: the single active environment profile; throws
     `IllegalStateException` when there is none or more than one.
   - `boolean isDeployed(Environment env)`: `dev | qa | staging | prod`.
   - `boolean allowsLogProviders(Environment env)`: `local | test | dev` (used by A-49).
2. **`M/config/DeploymentProfileCheck implements EnvironmentPostProcessor, Ordered`** (`LOWEST_PRECEDENCE`, runs
   after config files are loaded, before any bean), registered in `R/META-INF/spring.factories` under
   `org.springframework.boot.env.EnvironmentPostProcessor`. Startup fails with these exact messages (never a value):
   - no environment profile: `Set SPRING_PROFILES_ACTIVE to exactly one of local, test, dev, qa, staging, prod`
   - two or more: `Profiles local, test, dev, qa, staging and prod are mutually exclusive`
   - `test` with a `spring.datasource.url` not starting with `jdbc:h2:`, unless the extra profile `pgtest` is also
     active (the real-Postgres CI suite of PRIV-A-15): `Profile 'test' is only for the H2 test database`
   - `pgtest` without `test`: `Profile 'pgtest' must be combined with 'test'`
   Extra non-environment profiles (`pgtest`, `deployed` from PRIV-A-08) are allowed.
3. `src/test/resources/application.yml`: add `spring.profiles.active: test`. `@ActiveProfiles("local")` tests keep
   overriding it (fine: `local` is exempt). `ApplicationContextRunner` tests are unaffected (no post-processors).
4. `R/application.yml`:
   - `spring.datasource.username: ${DB_USERNAME}` (**no default**).
   - `spring.flyway.user: ${FLYWAY_USER:${DB_USERNAME}}`, `spring.flyway.password: ${FLYWAY_PASSWORD:${DB_PASSWORD}}`
     (falling back to the runtime role means a deployment that forgets `FLYWAY_USER` either fails the migration or
     fails the ownership guard below — never silently runs as owner).
   - `application-local.yml` keeps `aftercare`/`aftercare` for both (local exempt).
5. **`M/config/DatabaseRoleGuard implements InitializingBean`** (`@Component`; does nothing unless
   `DeploymentProfiles.isDeployed(env)`; runs during context refresh, before the web server accepts connections).
   Uses the runtime `DataSource` (`JdbcTemplate`) and fails with `IllegalStateException`:
   - product name (`DatabaseMetaData.getDatabaseProductName()`) is not PostgreSQL →
     `Deployed profiles require PostgreSQL`
   - `select rolsuper or rolcreaterole or rolcreatedb or rolbypassrls or rolreplication from pg_roles where rolname = current_user`
     is true → `The application's database role must not be a superuser or have CREATEROLE, CREATEDB, BYPASSRLS or REPLICATION`
   - `select count(*) from pg_namespace n where n.nspname = current_schema() and pg_has_role(current_user, n.nspowner, 'USAGE')`
     > 0, or the same with `pg_class c join pg_namespace n on n.oid = c.relnamespace where n.nspname = current_schema() and pg_has_role(current_user, c.relowner, 'USAGE')`
     > 0 (direct **or inherited** ownership) → `The application's database role must not own the schema or its tables; run migrations with FLYWAY_USER`
   - `select has_schema_privilege(current_user, current_schema(), 'CREATE')` true →
     `The application's database role must not have CREATE on the schema`
   The SQL lives in a small `DbRoleInspector` interface (Postgres implementation + test fake) so the decision logic is
   unit-testable without Postgres.
6. **`docs/deployment/database-roles.md`** (shared with PRIV-A-15, which adds the `audit_events` grants; one fenced SQL template, placeholders for passwords): `aftercare_migrator` (LOGIN, owns
   the schema, used only by Flyway) and `aftercare_app` (LOGIN, NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS
   NOREPLICATION); `GRANT USAGE ON SCHEMA`; `GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES`; `GRANT USAGE, SELECT
   ON ALL SEQUENCES`; `ALTER DEFAULT PRIVILEGES FOR ROLE aftercare_migrator IN SCHEMA … GRANT … TO aftercare_app` (so
   later migrations need no manual grant); no grant on `flyway_schema_history`; a comment that `DELETE` on
   `audit_events` is needed by `RetentionService` until A-15.
7. `README.md` (after 1B BE-D): env table — `DB_USERNAME` required (no default), new `FLYWAY_USER`,
   `FLYWAY_PASSWORD`, `SPRING_PROFILES_ACTIVE` required; a "Database roles" paragraph pointing to `docs/deployment/database-roles.md`.

## Acceptance tests
1. `T/config/DeploymentProfileCheckTests` (unit, `StandardEnvironment` + `MapPropertySource`): no profile → throws
   the exact message; `local` ok; `prod` ok; `local,prod` throws; `test` + `jdbc:postgresql://…` throws; `test` +
   `jdbc:h2:mem:x` ok; `test,pgtest` + Postgres URL ok; `pgtest` alone throws; no message contains the URL or a password (assert on a URL with `password=zz-secret`).
2. `mvn test` is green with `spring.profiles.active: test` (whole suite, including the 1B tests).
3. `T/config/DatabaseRoleGuardTests` (unit, fake inspector): superuser → fails; CREATEROLE → fails; owns a table
   through a granted role → fails; CREATE on schema → fails; clean role → passes; profile `local` or `test` → the
   inspector is never called (Mockito `verifyNoInteractions`); deployed + H2 → fails.
4. Live (lead, Postgres 16 in this container, scratch DB `zz_roles_check` created and dropped by the script, never
   the `aftercare` DB): apply the SQL of `docs/deployment/database-roles.md`; start the API with `SPRING_PROFILES_ACTIVE=prod`,
   `DB_USERNAME=postgres` → process exits, log contains `must not be a superuser`; with `DB_USERNAME=aftercare_app`,
   `FLYWAY_USER=aftercare_migrator` (plus the other env the prod guards require, see A-08/A-46/A-49) → migrations run
   and the app starts.
5. As `aftercare_app`: `psql -c 'create table zz_x(i int)'` → `permission denied`; `select count(*) from patients` → ok.
6. `git grep -n 'DB_USERNAME:postgres' HEAD` → no match.

## Files likely touched
`M/config/DeploymentProfiles.java` (new), `M/config/DeploymentProfileCheck.java` (new),
`M/config/DatabaseRoleGuard.java` + `DbRoleInspector.java` (new), `R/META-INF/spring.factories` (new),
`R/application.yml`, `R/application-local.yml`, `src/test/resources/application.yml`,
`T/config/DeploymentProfileCheckTests.java`, `T/config/DatabaseRoleGuardTests.java` (new),
`docs/deployment/database-roles.md` (new; PRIV-A-15 appends to it), `README.md`.
**1B overlap: yes** — `R/application.yml` (P1B-BE-A adds `aftercare.desk.*`) and `README.md` (P1B-BE-D). Build after
the 1B merge.

## Out of scope / open questions
- Tamper-evident audit (INSERT/SELECT only on `audit_events`, SECURITY DEFINER purge): A-15, which needs this ticket.
- Ops: run Flyway inside the app with separate credentials (default chosen here; the migrator password is then in the
  app's environment) or as a one-shot job with `spring.flyway.enabled=false` at runtime. Safe default for the build:
  in-app with `FLYWAY_USER`; ops may switch later.
- Whether to move from schema `public` to a dedicated schema (`currentSchema=` in `DB_URL`): not required here.

## Lead review fixes (2026-11-27)
- S2: `JdbcDbRoleInspector` now checks every role `current_user` is a MEMBER of (`pg_has_role(..., 'MEMBER')`, inherited
  or NOINHERIT, since `SET ROLE` reaches them): superuser/CREATEROLE/CREATEDB/BYPASSRLS/REPLICATION through a grant, and
  membership of `pg_execute_server_program`, `pg_read_server_files`, `pg_write_server_files`, `pg_write_all_data`; both
  ownership counts use MEMBER. The refusal message keeps `must not be a superuser`. Test: `JdbcDbRoleInspectorPgTests`
  (5 cases, runs only with `AFTERCARE_PG_ADMIN_URL/USER/PASSWORD` of a throwaway superuser; run once on the local PG16 with
  a role created and dropped for the run).
- S7 (deviation from Change §3 "`test,pgtest` + Postgres URL ok"): profile `test` now also refuses a token issuer that is
  not blank or a `.invalid` host, and `pgtest` needs a loopback datasource host (localhost, 127.x, ::1) unless
  `AFTERCARE_CI=true` (CI runner marker). Reason: `test` turns every deployed guard off. Test:
  `DeploymentProfileCheckTests.pgtestNeedsALoopbackDatabaseOrACiMarker`, `testRefusesARealTokenIssuer`.
