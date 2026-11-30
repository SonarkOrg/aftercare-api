# Per-clinic deployment model (PRIV-A-50)

Status: written 2026-11-30. EFVP source: `docs/compliance/efvp-produit.md` section 1.5 (deployment model) and
section 12.2 point 12 (change control); risks R-13 and R-55 (R-55 is conditional and is not in the register yet).

## Why

The schema and the code have **no tenant model**: no `clinic_id` or `tenant_id` column, one `clinic_settings` row, one
Auth0 issuer and audience per instance (`application.yml`: `spring.security.oauth2.resourceserver.jwt.issuer-uri`,
`auth0.audience`; `SecurityConfig.jwtValidator`), one `PHI_ENCRYPTION_KEY` per instance (`aftercare.phi.key`). Each
clinic is responsible for its own information (LRSSS art. 99 and 105). The only safe deployment is therefore **one
instance, one database, one key, one backup set and one identity tenant per clinic**. Nothing of one clinic may be
able to reach another clinic.

## What each clinic gets

| Element | Rule | Status |
|---|---|---|
| API instance | One per clinic, never shared. | Model; no tooling needed |
| Postgres database | One per clinic, documents (`document_blobs`) included. Roles as in `docs/deployment/database-roles.md`. | Built (roles guard, A-52) |
| `PHI_ENCRYPTION_KEY` | One key per clinic, kept in a secret manager, never in the repository or a shared file. | planned (A-09, not built) |
| Backups | A backup set per clinic, in the same region as its database; restore is tested on that clinic only. | planned (A-08, not built) |
| Auth0 tenant | Default: one Auth0 **tenant** per clinic (own issuer, own audience), so a token of clinic B fails issuer validation on clinic A's API (pinned in `JwtValidatorTests`). An Auth0 Organization in one shared tenant is used **only if decided** (see open questions). | Validation built; the choice is open |
| Web build | One build per clinic: `apiUrl` and the Auth0 domain, client id and audience are compiled into `environment.ts` (swapped by `fileReplacements` in `angular.json`). A runtime-config build for all clinics is a later change with its own review. | Model |
| SMTP sender identity | Own sender identity (domain and credentials) per clinic. | Model |
| Twilio | Default: one sub-account per clinic so message logs are separable. | planned (A-55, not built) |
| `DATA_REGION` | Declares where the instance, database and backups run. | planned (A-08, not built) |

## Naming

- API instance: `clinic-<slug>-api`; database: `aftercare_<slug>`; web build: `clinic-<slug>-web`;
  secret: `clinic-<slug>/phi-encryption-key`; Auth0 tenant: `aftercare-<slug>`.
- `<slug>` is lowercase ASCII letters, digits and hyphens, chosen once and never reused for another clinic.

## Provisioning checklist

1. Create the database and the two roles (`docs/deployment/database-roles.md`); the application must start only with
   the least-privilege role.
2. Generate a new `PHI_ENCRYPTION_KEY` for this clinic only; store it in the secret manager (planned, A-09).
3. Create the Auth0 tenant (or the approved alternative) in the approved region; set `AUTH0_ISSUER_URI` and
   `AUTH0_AUDIENCE` for this instance only.
4. Build the web bundle with this clinic's `environment.ts`.
5. Configure SMTP and the SMS account for this clinic; set the deployment profile (not `local`, not `dev`).
6. Smoke test with **synthetic data only** (A-28): log in, register a fake patient, send a fake link, open it,
   confirm the backup job writes to this clinic's backup set.
7. Record the clinic, region and subcontractors in the delta EFVP (clinic annex).

## Decommission

Export of the clinic's file and destruction of its instance, database, key and backups, with a destruction
attestation: planned (A-12, not built). Until then, decommissioning is a manual operation that must cover all four
items and be recorded.

## Change control

Any shared database, instance, key, backup set or identity tenant is an EFVP change-control item
(`efvp-produit.md` section 12.2 point 12). Before deployment it needs: the R-55 risk (cross-clinic leak) added to the
register, isolation tests, and a delta EFVP for **every** clinic. `TenancyModelTests` fails the build when a migration
or Java source introduces `clinic_id`, `tenant_id`, `clinicId`, `tenantId` or `CREATE TABLE clinics`; do not silence
it, update the EFVP and this document first.

## Open questions (not decided here)

- Owner/ops: one Auth0 tenant per clinic (default, strongest isolation, more tenants to run) or Auth0 Organizations
  in one tenant (cheaper to run; plan level and isolation to check).
- Region of each Auth0 tenant (staff data, P-39.1 art. 17; recorded by A-13).
- `docs/deployment/baseline.md` does not exist yet (A-08); it must link to this document when written.
