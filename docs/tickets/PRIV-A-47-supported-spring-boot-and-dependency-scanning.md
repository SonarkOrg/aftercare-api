# PRIV-A-47 — Move to a supported Spring Boot line and scan dependencies in CI

| Field | Value |
|---|---|
| Source | EFVP action A-47 (`docs/compliance/README.md`, `efvp-produit.md` §10, §8.2); risk R-48 |
| Severity / gate | High / Prod |
| Status | partly implemented (wave 3b): the 17 web npm-audit waivers still name a role, not a person, and expire 2026-12-31 (owner must name a person and PRIV-A-47b must ship or the rows be renewed before 2026-12-24); acceptance 4 checked live 2026-12-14 on a fresh DB (V1..V13, role matrix, /q/ seed links, arrive/undo idempotent, 0 ERROR lines); acceptance 6 (GitHub CI run) not yet checkable. |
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

## Wave 3b build notes

**Built.**
- API: Spring Boot 3.2.3 to 3.5.16 (bridge) to 4.1.3 (exact pin); Java 17 kept. Removed `spring-boot-starter-web-services` and `native-maven-plugin`. Added Flyway postgres module, MapStruct 1.6.3, springdoc 3.2.1, `spring-boot-jackson2`, new Boot 4 starters. `@MockitoBean`/`@MockitoSpyBean` in 7 test files. `PathPatternRequestMatcher` replaces `AntPathRequestMatcher`, after `AccessPolicyMatcherSemanticsTests` (9 tests, red first). New tests: `DependencyHygieneTests`, `PatientLazyFieldsTests`, `JacksonCompatConfigTests`, `DependencyWaiverTests` (11), `DependencyGateTests` (11). Waiver table `docs/security/dependency-waivers.md` (empty). CI workflow with Java 17, `mvn -B -ntp verify`, osv-scanner 2.7.1.
- Web: `scripts/audit-gate.mjs` plus tests, 17 expiring waivers for the high Angular 17 advisories, `.github/workflows/ci.yml`, `karma.ci.conf.js`, README section, sibling ticket PRIV-A-47b (Angular), `ci-workflow.test.mjs`.
- Verified in a copy (real tree not built): full API suite 1674 run, 0 failures, 0 errors, 5 skipped (JdbcDbRoleInspectorPgTests); Karma 1583 SUCCESS; `test:scripts` 24 pass; initial bundle 630.37 kB; i18n 0 findings. Real Postgres 16 check on port 8081 (V1-V13, validate passes on Hibernate 7, check-in JSON column round trip).

**Cut from scope and why.**
- Jackson 3 migration (43 main + 76 test files): too large and untraceable if combined with the framework jump; kept on `spring-boot-jackson2` (follow-up PRIV-A-47c).
- Angular 17 to a supported line: sibling ticket PRIV-A-47b; consequence is the 17 expiring waivers.
- `check:csp` and `check:data` CI steps: scripts do not exist (A-18, A-28 not built).
- Move to 4.2.x: after its first patch, same procedure.
- Running CI on GitHub, osv-scanner on a branch with a vulnerable dependency, Actions minutes, NVD key: needs ops/owner; only fixture and workflow-shape tests exist.
- Live acceptance 4: lead step (API on 8080 still runs the old build).
- `CLAUDE.md` product line "Spring Boot 3.2": lead curates.

**Deviations from the ticket.**
- Ticket expected a 3.5 waypoint; 3.5 is OSS-unsupported since 2026-06-30, so it was only an internal bridge.
- 7 test files use removed Mockito annotations (ticket said 4); Jackson counts 43/76 (ticket said 40); `SecurityConfig` line is 88, not 86.
- Extra fixes Boot 4 forced: explicit `@Column(name = "auth0subject")` and `icd10code` (Hibernate 7 naming), `h2.version` pinned to 2.3.232 (H2 2.4.240 rejects valid rows on Flyway CHECK constraints; test-only, pinned by a test), `spring.http.converters.preferred-json-mapper: jackson2`, moved `EnvironmentPostProcessor` and package imports, Hibernate plugin renamed.
- Web acceptance 6 cannot be green without waivers (npm audit: 4 high packages, 17 package/advisory pairs, fix only via breaking Angular 22).
- Flaky `uniqueSuffix()` in tests fixed (letter in the middle).

**Open questions.**
- Owner: name a person for the waiver Owner column (currently the role "Product owner (repository owner)").
- Owner: confirm the fix SLA proposal (Critical 7 days, High 30 days) and waiver max 30 days.
- Owner: GitHub Actions minutes; whether osv-scanner stays the default (no NVD key).
- Lead: resolve action tags to commit SHAs on the first real run; run live acceptance 4 from the real tree; edit CLAUDE.md product line.

## Decisions and reasons

| Choice | Why | Rests on | Alternative | Who may override |
|---|---|---|---|---|
| Target Spring Boot 4.1.3 (exact pin, not 4.2.0, not 4.0.10); Java 17 stays | Newest line that is GA-proven and has a long OSS window: 4.1 to 2027-07-31; 4.0 EOL 2026-12-31 (29 days away); 4.2.0 released 2026-11-30 as a .0 and this is a healthcare tool, so move to 4.2.x at its first patch with the same procedure. 4.1.3 verified on Maven Central. Boot 4 supports Java 17-26. | endoflife.date spring-boot.json (opened 2026-12-02); Maven Central `spring-boot-starter-parent` maven-metadata.xml | Go straight to 4.2.0, or stop at 3.5.16 (unsupported since 2026-06-30, would not close R-48) | Lead / owner; re-run the endoflife check on build date |
| 3.5.16 only as an internal bridge state, never released: fix 3.x deprecations first, then jump to 4.1.3 | Each breakage class is isolated and bisectable, as the ticket requires; Spring guidance is to be on the last 3.5.x before 4.0 | Ticket steps 1-2; Boot 4.0 migration guide | Single jump 3.2.3 to 4.1.3 | Lead |
| Keep Jackson 2 via `spring-boot-jackson2`; Jackson 3 migration (43 main + 76 test files) cut | The module is a deprecated stop-gap, but moving 119 files at the same time as the framework jump makes failures untraceable; annotations keep their package. Hibernate 7 JSON columns verified on real Postgres. | Boot 4 migration guide (Jackson 3 section); grep counts in this repo; live Postgres check | Full Jackson 3 migration now | Lead (follow-up PRIV-A-47c) |
| Dependency scanner is osv-scanner (no API key) on the resolved Maven tree, gated by a repo-owned waiver file; OWASP dependency-check not used | Ticket default; no NVD key needed. Gate logic lives in a tested class so acceptance 5 (critical fails, waiver passes, expired waiver fails) is provable without CI. | Ticket step 4; osv-scanner not installed here, so only fixtures were run | OWASP dependency-check-maven with an NVD key (slower, key required) | Owner |
| Waivers: id, package, reason, owner, expiry at most 30 days after grant; expired or stale waiver fails CI; fix SLA proposed as Critical 7 days, High 30 days | Matches ticket numbers; an engineering control under LRSSS art. 105 al. 2 par. 5 (update schedule), not a privacy-officer call; SLA is a proposal until the owner confirms | Ticket items 4-5 and Why section (articles as cited there, not re-opened) | Longer waivers (rot) or no SLA | Owner |
| Web audit gate with 17 expiring waivers for the high Angular 17 advisories, ticketed as temporary | `npm audit --omit=dev --audit-level=high` fails today and the fix is breaking Angular 22; a red CI nobody can fix helps no one, and expiring waivers keep the debt visible. Reasons are factual and say "not proven absent" where that is the case. | `npm audit --omit=dev --json` run 2026-12-02 | Upgrade Angular in this ticket (large, own risk, bundle budget, 1500+ specs) | Lead / owner |
| Replace `AntPathRequestMatcher` with `PathPatternRequestMatcher`, protected first by a test pinning current semantics | Security 6.5 deprecates and 7 removes the Ant matcher; the deny-by-default matrix depends on first-match and `*` semantics. The test found a real weakness: `GET /api/patients//medical` collapsed onto the weaker `/api/patients/*` rule under Ant. | SecurityConfig:88, AccessPolicy:165; API journal (A-02 raw vs decoded URI) | Keep the deprecated matcher on 3.5 only | Lead |
| CI pins Java 17 and runs `mvn -B -ntp verify` | pom `java.version` is 17 and the Boot 4 baseline is 17; testing on the container's 21 would not prove the baseline | pom.xml:15; `java -version` = 21.0.13 here | Matrix 17+21 | Lead |
| Pin `h2.version` 2.3.232 (test-only) and `preferred-json-mapper: jackson2`, each with a test, tracked in PRIV-A-47c | Reproduced H2 2.4.240 rejecting valid CHECK rows with plain Flyway outside Spring; Boot 4 Jackson 3 converters cannot write Jackson 2 `JsonNode` (500 on public endpoints) | Builder report (API-7) | Fix migrations for H2 2.4; migrate to Jackson 3 | Lead |
| Explicit `@Column(name = "auth0subject")` and `icd10code` instead of a migration | Hibernate 7 naming changed; a column rename would edit schema for a naming quirk and risk pushed migrations | Builder report (API-7) | New Flyway migration | Lead |

