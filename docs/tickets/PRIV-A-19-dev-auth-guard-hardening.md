# PRIV-A-19 — Harden the local dev-token profile

| Field | Value |
|---|---|
| Source | EFVP action A-19 (`docs/compliance/README.md`, `efvp-produit.md` §10, §8.1 "Profil de développement"); risk R-20 |
| Severity / gate | Medium / Prod |
| Status | implemented and lead-verified 2026-11-27 (review fixes applied, full gate green), awaiting commit |
| Type | code + repository check |
| Size | S (< ½ day) |
| Depends on | PRIV-A-52 (exclusive environment profiles; `test` profile for the suite) |
| Batch | B1 |

## Why
LRSSS art. 105 al. 2 par. 3° (security measures). Profile `local` issues HS256 tokens from a secret committed in the
repository; if it ever runs on a reachable address, or next to a copy of real data, anyone can mint a token — including
for a real staff member's subject — and read every file (R-20). The guard today relies on configuration that one
environment variable overrides.

## Current state (verified in code)
- `M/config/DevAuthGuard.java:16-28`: refuses `AUTH0_ISSUER_URI` set, `local` + `prod|staging|qa`, and a secret
  shorter than 32 bytes. It does **not** refuse `dev`, and does not check the bind address. Called once from
  `M/config/DevAuthConfig.java:33-36` (`@Profile("local")`).
- Loopback binding is only `R/application-local.yml:21-22` `server.address: 127.0.0.1`, which `SERVER_ADDRESS` (relaxed
  binding) or `--server.address` overrides. The dev secret default is committed at `R/application-local.yml:28`.
- `M/controller/DevTokenController.java:58-79`: `?sub=` accepts **any** subject matching `^[A-Za-z0-9|_.:-]{1,64}$`
  (`:44`), so a local copy of a database with real staff links can be entered as any real member.
- The web dev identity switcher uses `?role=` and `?sub=dev|unlinked`
  (`W/app/auth/dev-identity-select.component.ts:7-13`); seeded subjects are `dev|admin-1`, `dev|reception-1`
  (`M/config/LocalDataSeeder.java:134-139`), `dev|nurse-1`, `auth0|seed-surgeon` (`:217-218`).
- There is no CI and no deployment manifest in either repo, so "CI check that no deployment manifest enables
  `local`/`dev`" has nothing to run in yet (discrepancy with the README wording).

## Change
1. `DevAuthGuard.verify`:
   - profiles: refuse `local` combined with `dev`, `qa`, `staging` or `prod` — message
     `Profile 'local' must not be combined with dev, qa, staging or prod` (PRIV-A-52 already makes them exclusive;
     this stays as defence in depth).
   - address: `env.getProperty("server.address")` must be a loopback **literal** (`127.0.0.0/8` or `::1`); blank,
     `0.0.0.0`, `::`, a host name (including `localhost`) or any other address → fail
     `Profile 'local' must bind to 127.0.0.1 or ::1 (server.address)`.
2. Runtime check in `DevAuthConfig`: an `ApplicationListener<WebServerInitializedEvent>` that reads the bound
   `ServerProperties.getAddress()` and throws the same message unless `isLoopbackAddress()` (aborts startup before
   the context is ready).
3. `DevTokenController`: `?sub=` accepted only when it starts with `dev|` or equals one of `ROLE_SUBS` values
   (`auth0|seed-surgeon`); otherwise `400 VALIDATION_FAILED`, field `sub`, message
   `must be a dev| subject or a seeded login`.
4. `T/config/DeploymentManifestTests` (runs in `mvn test`, so it works before any CI exists): walks the module root
   (excluding `target/`, `src/test/`, `node_modules/`, and `R/application-local.yml` itself) for `*.yml`, `*.yaml`,
   `*.env`, `*.properties`, `*.json`, `*.tf`, `*.toml`, `Dockerfile*`, `docker-compose*.yml`, `.github/workflows/*`,
   `deploy/**`, `docs/deployment/**`, and fails when a `SPRING_PROFILES_ACTIVE` / `spring.profiles.active` /
   `-Dspring-boot.run.profiles` value contains `local` or `dev`, reporting file:line.

## Acceptance tests
1. `DevAuthGuardTests` (existing `okCase` gains `server.address=127.0.0.1`): `local,dev` → throws; `server.address`
   missing → throws; `0.0.0.0` → throws; `localhost` → throws; `127.0.0.1` and `::1` → ok; a `StandardEnvironment`
   with `SystemEnvironmentPropertySource` `SERVER_ADDRESS=0.0.0.0` above a map source `server.address=127.0.0.1` →
   throws (the override is seen).
2. `DevTokenTests`: `?sub=dev|unlinked` 200; `?sub=auth0|seed-surgeon` 200; `?sub=auth0|abc123` 400 with the field
   message; `?sub=google-oauth2|1` 400; `?role=` cases unchanged.
3. Live (lead): `SERVER_ADDRESS=0.0.0.0 mvn spring-boot:run -Dspring-boot.run.profiles=local` exits with the message
   and `ss -ltn | grep 8080` is empty; the normal command still starts and `curl 127.0.0.1:8080/dev/token` works.
4. `DeploymentManifestTests` green on HEAD; on a `@TempDir` tree with `deploy/app.env` containing
   `SPRING_PROFILES_ACTIVE=local` it reports `deploy/app.env:1`.
5. Web: `dev-staff-auth.spec.ts` and the dev identity switcher unchanged and green.

## Files likely touched
`M/config/DevAuthGuard.java`, `M/config/DevAuthConfig.java`, `M/controller/DevTokenController.java`,
`T/config/DevAuthGuardTests.java`, `T/config/DevTokenTests.java`, `T/config/DeploymentManifestTests.java` (new),
`README.md` (one line under "Local development": `?sub=` limited to `dev|…`).
**1B overlap: no** (`README.md` only after 1B; `LocalDataSeeder` is read, not edited).

## Out of scope / open questions
- Moving the dev secret out of the repository (it is dev-only and the guard now refuses non-loopback binding): not
  required.
- When a CI pipeline exists (PRIV-A-47), it runs `mvn test`, which includes `DeploymentManifestTests`.
