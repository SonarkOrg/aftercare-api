# PRIV-A-50 — Write down and guard the one-instance-per-clinic deployment model

| Field | Value |
|---|---|
| Source | EFVP action A-50 (`docs/compliance/README.md`, `efvp-produit.md` §1.5, §10, §12.2 point 12); risks R-13, R-55 |
| Severity / gate | Critical / Prod |
| Status | implemented, awaiting lead verification (wave 3a) |
| Type | ops-doc + a test |
| Size | S (< ½ day) |
| Depends on | PRIV-A-08 (same `docs/deployment/` folder); owner/ops: Auth0 tenant vs Organizations |
| Batch | B2 (the model is already decided in EFVP §1.5; writing and guarding it needs no new decision) |

## Why
LRSSS art. 99 and 105 make each clinic responsible for its own information; the EFVP's risk analysis assumes that no
clinic's data, key, backup or staff login can ever reach another clinic. The schema has no tenant column, so the only
safe deployment is one instance, database, key, backup set and identity tenant per clinic. If a later change quietly
introduces shared tenancy, a cross-clinic leak (R-55) appears with no assessment (EFVP §12.2 point 12).

## Current state (verified in code)
- No tenant model: `git grep -n -i 'clinic_id\|tenant' HEAD -- src/main` finds only the comment at
  `R/application.yml:49` (`# e.g. https://<tenant>.ca.auth0.com/`).
- One `clinic_settings` row holds the clinic's name and settings (`M/Services/ClinicSettingsService.java`).
- API: one issuer and audience per instance (`R/application.yml:50,53`, `M/config/SecurityConfig.java:115-130`), so a
  token from another clinic's tenant is rejected by issuer/audience validation — **if** each clinic has its own tenant
  or audience.
- Web: `W/environments/environment.ts:5-10` compiles one `apiUrl` and one Auth0 domain/clientId/audience into the
  bundle, so today each clinic needs **its own web build** (or a later runtime-config change).
- `PHI_ENCRYPTION_KEY` is one key per instance (`R/application.yml:124-126`).

## Change
1. `docs/deployment/per-clinic-model.md` (EN; referenced from `baseline.md`, A-08):
   - Table, per clinic: API instance; Postgres database (never shared, documents included); `PHI_ENCRYPTION_KEY` in a
     secret manager (A-09); backup set in the same region; Auth0 **tenant** (default) or Auth0 Organization with its own
     connection and audience (only if decided, see below); web build with that clinic's `environment.ts`; SMTP sender
     identity; Twilio sub-account (default: one per clinic so message logs are separable, A-55); `DATA_REGION` (A-08).
   - Naming convention (e.g. `clinic-<slug>-api`, `aftercare_<slug>`), provisioning checklist (create, configure,
     smoke test with synthetic data only, A-28), and decommission (export + destruction attestation, A-12).
   - Change control: any shared database, instance, key, backup set or identity tenant is EFVP §12.2 point 12 — add
     R-55, isolation tests, a delta EFVP for every clinic, before deployment.
2. `T/config/TenancyModelTests`: scans `src/main/resources/db/migration/**/*.sql` and `src/main/java/**` for
   `clinic_id`, `tenant_id` or `CREATE TABLE clinics` (case-insensitive) and fails with
   `Shared tenancy is an EFVP change-control item (efvp-produit.md §12.2 point 12); update the EFVP and the deployment model first`.
3. `T/config/JwtValidatorTests` gains a case: a token signed for the right audience but another issuer (another
   clinic's tenant) → validation fails.

## Acceptance tests
1. `TenancyModelTests` green on HEAD; on a `@TempDir` copy with a migration containing `ALTER TABLE patients ADD COLUMN clinic_id BIGINT`
   it fails with the message above (test the scanner function on the temp tree).
2. `JwtValidatorTests`: other-issuer token → invalid; other-audience token → invalid (existing behaviour, now pinned).
3. `grep -E 'tenant|Organization|PHI_ENCRYPTION_KEY|backup|12.2' docs/deployment/per-clinic-model.md` finds each term.

## Files likely touched
`docs/deployment/per-clinic-model.md` (new), `T/config/TenancyModelTests.java` (new), `T/config/JwtValidatorTests.java`.
**1B overlap: no.**

## Out of scope / open questions
- **Owner/ops**: one Auth0 tenant per clinic (default, strongest isolation, more tenants to manage) or Auth0
  Organizations in one tenant (cheaper to run; plan level and isolation to check). Region of each Auth0 tenant
  (staff data, P-39.1 art. 17; A-13 records it).
- A runtime web configuration (one build for all clinics) is a later change with its own review.
- Real multi-tenancy is not planned; it would need the R-55 assessment first.

## Wave 3a build notes

### What was built
- `docs/deployment/per-clinic-model.md` (EN): per-clinic model document. It names the required terms (tenant, Organization, PHI_ENCRYPTION_KEY, backup, 12.2) and labels A-08, A-09, A-12, A-55 and DATA_REGION as planned, not built. Its open questions say `baseline.md` does not exist yet.
- `TenancyModelTests` (9 tests): scans `.sql` files under all three migration folders (`db/migration/common`, `h2`, `postgresql`) and `src/main/java` for `clinic_id`, `tenant_id` and `CREATE TABLE clinics`, plus camelCase Java names (`clinicId`, `tenantId`) as a Java-only extra pattern. The failure message names the change-control item and the location. Cases: HEAD tree clean, `ALTER TABLE patients ADD COLUMN clinic_id` in a `@TempDir`, exact message text, `CREATE TABLE clinics`, h2/postgresql folders, camelCase, ignored paths.
- `JwtValidatorTests` gained `tokenFromAnotherClinicTenantWithTheSameAudienceFails` and `ownTenantWithAnotherAudienceFails` (7 tests in the class).
- Verification: backend full suite 1628 run, 0 failures, 0 errors, 5 skipped. Karma 1583 SUCCESS in random order. Web build initial total 630.37 kB (budget 650). `npm run i18n:check` 0 findings. Acceptance 1, 2 and 3 all pass.

### Cut from scope and why
- Runtime web configuration (one web build for all clinics): the ticket lists it as a later change with its own review. The web keeps one `environment.ts` per clinic build, so no web increment is planned.
- Choice between one Auth0 tenant per clinic and Auth0 Organizations in one tenant, and the region of each Auth0 tenant: owner/ops decision (P-39.1 art. 17, A-13). The doc states tenant per clinic as the default and lists the question; no policy was invented.
- `docs/deployment/baseline.md` back-reference and `DATA_REGION` config: they belong to PRIV-A-08 (todo, file does not exist). A-50 only references them as planned.
- Secret-manager key custody (A-09), clinic exit export and destruction attestation (A-12), Twilio sub-account body retention (A-55): the doc names them as planned items, no code.
- Real multi-tenancy and R-55 isolation tests: the ticket says not planned. Only the change-control guard and the doc are built.

### Deviations from the ticket
- Line references drifted: issuer comment is `application.yml:58`, `issuer-uri` :59, `auth0.audience` :62 (ticket: 49, 50, 53). `PHI_ENCRYPTION_KEY` (`aftercare.phi.key`) is `application.yml:161` (ticket: 124-126). `jwtDecoder` and `jwtValidator(issuer, audience)` are at about lines 117-134 of `SecurityConfig.java` (ticket: 115-130); the validator is `DelegatingOAuth2TokenValidator(JwtValidators.createDefaultWithIssuer, AudienceValidator)` and `jwtDecoder` is `@Profile(!local)`.
- The doc is not referenced from `baseline.md`, `DATA_REGION` does not exist, and A-08, A-09, A-12 and A-55 are all Status todo. `docs/deployment` holds only `access-log-redaction.md` and `database-roles.md`. The doc labels these as planned.
- Acceptance 2: `wrongIssuerFails` and `wrongAudienceFails` already existed. Only "correct audience + another clinic Auth0 tenant issuer URL" (`https://clinic-b.ca.auth0.com/`) is new.
- Scan terms: a git grep over `src/main` finds none of `clinic_id`, `tenant_id`, `CREATE TABLE clinics` today (only the word "tenant" in the `application.yml:58` comment, which is not a banned term), so `TenancyModelTests` is green on HEAD. A camelCase Java name would slip past the ticket regex, so a Java-only extra pattern was added. Migrations live in three folders (14 `.sql` files) and the scan walks all.
- Confirmed as stated: one `clinic_settings` row holds the clinic's settings. Web `environment.ts:5-10` holds one `apiUrl` plus Auth0 domain, clientId and audience; only `environment.ts` and `environment.development.ts` exist, swapped by `fileReplacements` in `angular.json:64-65`. "R/" maps to `src/main/resources` and "W/" to the web repo `src`.
- EFVP section 1.5 and 12.2 point 12 are in `docs/compliance/efvp-produit.md` lines 242-259 and 1112 (French). R-55 is conditional and not in the register yet (only mentioned in 1.5, 12.2 and the 1.1 changelog).

### Open questions
- Owner/ops: one Auth0 tenant per clinic or Auth0 Organizations in one tenant, and the region of each Auth0 tenant (P-39.1 art. 17, A-13).
- Nit from the verifier: when A-08 creates `docs/deployment/baseline.md` it must link to `per-clinic-model.md`. No action now.
