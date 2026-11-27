# PRIV-A-47 — Move to a supported Spring Boot line and scan dependencies in CI

| Field | Value |
|---|---|
| Source | EFVP action A-47 (`docs/compliance/README.md`, `efvp-produit.md` §10, §8.2); risk R-48 |
| Severity / gate | High / Prod |
| Status | todo |
| Type | code (build) + CI config |
| Size | L (> 2 days: two upgrade steps, full test suite, live run) |
| Depends on | Phase 1B merged (the whole suite must be stable first); before PRIV-A-29 (test the upgraded code) |
| Batch | B2 |

## Why
LRSSS art. 105 al. 2 par. 5° (the governance policy includes a schedule for updating technology products) and r.2
art. 6. Known vulnerabilities in an unpatched framework undermine every other control (R-48, 12 → 6). This is
separate from the penetration test (A-29).

## Current state (verified in code)
- `pom.xml:5-10` parent `spring-boot-starter-parent` **3.2.3** (February 2024). Spring Boot's open-source support for
  3.2 has ended (interpretation from the public support calendar; re-check at build time).
- Unused: `spring-boot-starter-web-services` (`pom.xml:49-52`; `git grep 'springframework.ws\|WebServiceTemplate\|@Endpoint' HEAD` → nothing)
  and `native-maven-plugin` (`pom.xml:147-150`; no native build documented).
- Pinned versions that must follow the Boot line: `springdoc-openapi-starter-webmvc-ui` **2.3.0** (`:77-81`),
  `mapstruct` / `mapstruct-processor` **1.5.2.Final** and `lombok-mapstruct-binding` **0.2.0** (`:71-75`, `:103-119`).
- Build-time Hibernate bytecode enhancement (`hibernate-enhance-maven-plugin` with `enableLazyInitialization`,
  `enableDirtyTracking`, `enableAssociationManagement`, `pom.xml:122-139`); `Patient` basic fields are lazy because of
  it (API journal p1a BE-C).
- Code that moves with the upgrade: `AntPathRequestMatcher` in 2 files (`M/config/SecurityConfig.java:86` and
  `AccessPolicy`); `org.springframework.boot.test.mock.mockito.MockBean` in 4 test classes; `com.fasterxml.jackson`
  imports in 40 main files; Flyway with `classpath:db/migration/{vendor}` (`R/application.yml:29`); H2 in
  `MODE=PostgreSQL` for tests.
- No CI in either repo; no dependency scanning.

## Change
1. **Target**: the newest Spring Boot line with open-source support **on the build date** — confirm on
   spring.io (Spring Boot "Support" table) before starting. Expected as of 2026-11 (not re-checked online for this
   ticket): a **4.x** line; 3.5.x is the last 3.x line and its OSS window was announced to end around mid-2026. Java
   17 stays (Boot 4's baseline is 17). Exact versions are pinned in the commit, never ranges.
2. **Path in two steps** (each green on its own):
   - Step 1: 3.2.3 → latest 3.5.x. Expected breakage: Flyway 10+ needs `org.flywaydb:flyway-database-postgresql`
     (otherwise "Unsupported Database: PostgreSQL 16" at startup); Hibernate 6.6 behaviour changes (merge of detached
     entities, enhancement options — check `enableAssociationManagement` deprecation); Spring Security 6.5 deprecates
     `AntPathRequestMatcher` (move to `PathPatternRequestMatcher`; `AccessMatrixTests` and
     `AccessPolicyCoverageTests` must stay green — first-match order and `*` semantics); `@MockBean` → `@MockitoBean`;
     springdoc to the line matching 3.5; MapStruct 1.6.x.
   - Step 2: 3.5.x → supported 4.x. Expected: Spring Framework 7 / Security 7 (old matchers removed), Hibernate 7,
     modular auto-configuration (Flyway likely needs `spring-boot-starter-flyway`), Jackson 3 as default (keep Jackson 2
     through Boot's compatibility support first, migrate imports later), springdoc 3.x, test starters per module.
     Re-check each against the Boot 4 migration guide at build time.
3. Remove `spring-boot-starter-web-services` and `native-maven-plugin`.
4. **CI** (first pipeline for both repos), `.github/workflows/ci.yml`:
   - API: `mvn -B -ntp verify` (all tests, including PRIV-A-19/A-28/A-48 scan tests); dependency scan with
     `osv-scanner` (no API key) on the resolved Maven dependency list, or OWASP `dependency-check-maven` if an NVD API
     key is provided (open question). Fails on High/Critical with no fix waiver.
   - Web: `npm ci`, `npm run build` (report the budget warning text), `npm run i18n:check`, `npm audit --omit=dev
     --audit-level=high`, `npm run check:csp` and `check:data` when PRIV-A-18/A-28 exist.
   - Waivers in `docs/security/dependency-waivers.md` (id, package, reason, expiry ≤ 30 days, who).
5. Fix SLA (proposal, owner confirms): Critical 7 days, High 30 days, from publication.
6. Update `CLAUDE.md` product line ("Spring Boot 3.2") — the lead curates that file.

## Acceptance tests
1. `mvn -B verify` green after each step (full suite; the count reported, ≥ the pre-upgrade count).
2. `AccessMatrixTests`, `AccessPolicyCoverageTests`, `MigrationTests`, `LocalProfileTests`, `NotificationConfigGuardTests`
   green without changes to their expectations.
3. `mvn dependency:tree | grep -c spring-boot-starter-web-services` → 0; the parent version equals the pinned target.
4. Live (lead): reset local DB, `mvn spring-boot:run -Dspring-boot.run.profiles=local`, Flyway applies all migrations,
   the 1A §10 and 1B §11.8 scripts pass; Swagger UI still served in `local` only (`ApiDocsProfileTests`).
5. CI: a branch that adds a dependency with a known Critical advisory makes the scan job fail; with a waiver entry it
   passes; an expired waiver fails again.
6. Web CI job green on the branch.

## Files likely touched
`pom.xml`, `M/config/SecurityConfig.java`, `M/config/security/AccessPolicy.java`, the 4 test classes using `@MockBean`,
any code flagged by the compiler; `.github/workflows/ci.yml` in both repos (new), `docs/security/dependency-waivers.md`
(new), `README.md` (build section).
**1B overlap: indirect** — no 1B-owned file is listed, but the upgrade touches the whole suite; start after the 1B merge.

## Out of scope / open questions
- **Owner**: GitHub Actions minutes on the private `SonarkOrg` repos; NVD API key (OWASP plugin) or osv-scanner
  (default); the fix SLA.
- Angular 17 → a supported Angular line is the same problem on the web side (Angular 17 is past its LTS window per
  the public schedule, re-check); not in the README action — suggest a sibling ticket.
- Independent penetration test: PRIV-A-29.
