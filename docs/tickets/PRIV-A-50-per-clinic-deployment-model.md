# PRIV-A-50 — Write down and guard the one-instance-per-clinic deployment model

| Field | Value |
|---|---|
| Source | EFVP action A-50 (`docs/compliance/README.md`, `efvp-produit.md` §1.5, §10, §12.2 point 12); risks R-13, R-55 |
| Severity / gate | Critical / Prod |
| Status | todo |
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
