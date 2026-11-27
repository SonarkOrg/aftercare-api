# PRIV-A-15 — Make the audit log tamper-evident and its reasons a closed list

| Field | Value |
|---|---|
| Source | EFVP action A-15 (`docs/compliance/README.md`, `efvp-produit.md` §10 and §8.2); risk R-10 |
| Severity / gate | High / Prod |
| Status | todo |
| Type | code + config + ops-doc |
| Size | L (> 2 days) |
| Depends on | **A-52** (separate migration role and non-superuser runtime role; without it grants and triggers are bypassed by the owner role); A-08 (write-once storage for the daily digest); PRIV-A-02 (row volume). Privacy officer: the closed reason lists. |
| Batch | B3 (blocked on ops: database roles and write-once storage) |

## Why
LRSSS art. 105 al. 2 par. 3° (journalisation) and r.2 art. 6-7 (annual analysis of accesses) rely on a log that an
insider or an attacker with the application's database credentials cannot quietly edit or trim. Today the log is
"append-only" only in the JPA layer, and free-text reasons can carry health information into a table kept longer than
the data itself.

## Current state (verified in code)
- `M/Models/AuditEvent.java:13` `@org.hibernate.annotations.Immutable`; `M/Repositories/AuditEventRepository.java:11-19`
  exposes only `save`/`saveAll`/a finder. Nothing at the database level.
- Retention deletes audit rows natively: `M/Services/jobs/RetentionService.java:348-357`
  (`delete from audit_events where id in (:ids)`), after `auditMonths` (min 12, `R/application.yml` `audit-min-months: 12`).
- Runtime role defaults to the superuser: `R/application.yml:13` `username: ${DB_USERNAME:postgres}`; Flyway uses the
  same datasource (no `spring.flyway.user`), so the runtime role owns the schema.
- Free-text reasons in `detail`: NAM reveal `"reason: " + result.reason()` (`M/controller/PatientFileController.java:67-68`,
  reason validated 3-200 chars in `M/Services/PatientFileService.java:119`), document delete and note delete
  `"reason: " + reason` (`M/Services/DocumentService.java:150`, `M/Services/NoteService.java:126`; the same text is also
  stored on the item, `DocumentService.java:145`, `NoteService.java:123`).
- Migrations run from `classpath:db/migration/{vendor},classpath:db/migration/common` (`R/application.yml` flyway
  `locations`); tests run on H2 (`src/test/resources/application.yml:6`), so PostgreSQL-only objects need a vendor file
  and an H2 counterpart.

## Change
1. **Closed reasons** (can ship before the rest — sub-batch B2):
   - `RevealRequest` gains `reasonCode` (`RevealReason { DIRECT_CARE, BILLING_OR_FORM, PATIENT_REQUEST, IDENTITY_CHECK,
     OTHER }`); the free `reason` becomes an optional `note` (max 200) stored in a new table
     `audit_event_notes (audit_event_id BIGINT PRIMARY KEY, note VARCHAR(500) NOT NULL, created_at …)` that follows the
     **patient-data** retention, not the audit retention; `detail` = `reason=<CODE>` only.
   - Document / note deletion: `detail` = `reason=stored-on-item` (the text already lives on the item).
   - Web: the reveal dialog becomes a select (required) + optional note. Strings:

     | Key | fr-CA | en-CA |
     |---|---|---|
     | `reveal.reason.DIRECT_CARE` | Soins au patient | Direct care |
     | `reveal.reason.BILLING_OR_FORM` | Facturation ou formulaire | Billing or form |
     | `reveal.reason.PATIENT_REQUEST` | Demande du patient | Patient's request |
     | `reveal.reason.IDENTITY_CHECK` | Vérification d'identité | Identity check |
     | `reveal.reason.OTHER` | Autre (précisez) | Other (specify) |
     | `reveal.note` | Précision (facultative, sans renseignement de santé) | Detail (optional, no health information) |

     `OTHER` requires the note.
2. **Database protection** (PostgreSQL vendor migration `R/db/migration/postgresql/V{next}__audit_protection.sql` and a
   no-op `R/db/migration/h2/V{next}__audit_protection.sql` so the version list stays the same; next free V-number at build
   time — V7 exists, 1B adds V8):
   - `CREATE FUNCTION audit_events_guard() RETURNS trigger` raising `audit_events is append-only` on `UPDATE` always and
     on `DELETE` unless `current_setting('aftercare.audit_purge', true) = 'on'`; `BEFORE UPDATE OR DELETE` row trigger;
     `BEFORE TRUNCATE` statement trigger raising always.
   - `CREATE FUNCTION audit_purge_before(cutoff timestamptz, max_rows int) RETURNS int SECURITY DEFINER SET search_path =
     public` that sets `aftercare.audit_purge` locally, first writes a digest row for the range it deletes (step 3), then
     deletes; owned by the migration role.
   - Grants (in the deployment runbook, executed by the migration role, A-52): runtime role `SELECT, INSERT` on
     `audit_events`, `EXECUTE` on `audit_purge_before`, nothing else on it.
   - `RetentionService.purgeAudit` calls `select audit_purge_before(:c, :batch)` on PostgreSQL; on H2 keeps the native
     delete (vendor switch).
3. **Hash chain by day**: table `audit_digests (digest_day DATE PRIMARY KEY, first_id BIGINT, last_id BIGINT, row_count
   BIGINT NOT NULL, digest VARCHAR(64) NOT NULL, prev_digest VARCHAR(64), created_at …, purged BOOLEAN NOT NULL DEFAULT
   FALSE)`, same grants as `audit_events` (insert/select only). Job `AuditDigestJob` (00:35 Toronto, `JobLockService`
   lock `audit-digest`) computes for yesterday `HMAC-SHA-256(K("aftercare/audit-digest/v1"), prev_digest || canonical
   rows ordered by id)` (canonical row = the 10 columns, `|`-separated, UTF-8) and inserts it. The key is derived with
   1B `PhiCrypto.keyedHash` labels (a separate `AUDIT_DIGEST_KEY` is allowed by A-09). Export each digest line to the
   write-once location configured by `AUDIT_DIGEST_EXPORT` (S3 Object Lock bucket or equivalent; ops, A-08); refuse to
   start outside `local` when it is empty.
4. **Verify**: `POST /api/audit/verify` (`AUDIT_READ`; insert after `GET /api/audit` in `AccessPolicy.RULES` and
   `AccessMatrix.ROWS`, `ADMIN_ONLY`, `{}` → 200) recomputes the chain for `from..to` and returns
   `{ "ok": true | false, "firstBadDay": "2026-…" | null, "days": n }`; audited `AUDIT_LOG_VIEWED` detail `verify`.
   **Web allow-list**: `/audit` is exact-match in `W/app/auth.config.ts:18`, so add `${environment.apiUrl}/audit/*` and
   update `auth.config.spec.ts` (it pins the list length). A « Vérifier l'intégrité » button on the access log page.

   | Key | fr-CA | en-CA |
   |---|---|---|
   | `audit.verify` | Vérifier l'intégrité du journal | Verify log integrity |
   | `audit.verify.ok` | Journal intact du {from} au {to} | Log intact from {from} to {to} |
   | `audit.verify.bad` | Modification détectée à partir du {day}. Avisez la personne responsable. | Change detected from {day}. Notify the privacy officer. |

## Acceptance tests
1. JUnit (H2): reveal with `reasonCode` → `detail = 'reason=DIRECT_CARE'`; with `OTHER` and no note → 400 field `note`;
   the note is in `audit_event_notes`, never in `audit_events.detail`.
2. JUnit: document and note delete write `reason=stored-on-item`; `git grep '"reason: "'` in `src/main` finds nothing.
3. PostgreSQL integration test (profile `pgtest`, run in CI against a real Postgres 16 service; Testcontainers is not in
   the pom today — add it or use the CI service): as the runtime role, `UPDATE audit_events SET detail='x'` → error;
   `DELETE FROM audit_events` → error; `TRUNCATE` → error; `select audit_purge_before(now() - interval '13 months', 500)`
   → deletes old rows and inserts a digest row marked `purged`.
4. Job: digest for a day is deterministic (run twice → same value, second insert refused by the primary key); altering
   one row's `detail` with the migration role, then `POST /api/audit/verify` → `ok=false`, `firstBadDay` = that day.
5. Startup: profile `prod` with empty `AUDIT_DIGEST_EXPORT` → context fails; `local` → starts.
6. `AccessMatrixTests`, `AccessPolicyCoverageTests`, `MigrationTests` (H2 list includes the no-op version) green.
7. Karma: reveal dialog requires a reason; `OTHER` requires a note; the verify button shows both outcomes;
   `auth.config.spec` counts the new entry.

## Files likely touched
`M/Models/Dto/RevealRequest.java`, new `M/Enums/RevealReason.java`, `M/Services/PatientFileService.java`,
`M/controller/PatientFileController.java`, `M/Services/DocumentService.java`, `NoteService.java`,
`M/Services/jobs/RetentionService.java`, new `M/Services/jobs/AuditDigestJob.java`, new `M/Models/AuditDigest.java`,
`AuditEventNote.java` + repositories, `M/controller/AuditController.java`, `M/config/security/AccessPolicy.java`,
`R/db/migration/postgresql/V{next}__audit_protection.sql`, `R/db/migration/h2/V{next}__audit_protection.sql`,
`R/db/migration/common/V{next}…` (tables), `R/application.yml`, `pom.xml` (Testcontainers, test scope),
`docs/deployment/database-roles.md` (with A-52); `W/app/components/patient-file/patient-medical/**` (reveal dialog),
`W/app/components/settings/access-log/**`, `W/app/auth.config.ts` + spec, dictionaries.

Overlap with 1B (§11.7): **yes** — `PatientFileService.java`, `R/application.yml` (P1B-BE-A), `PhiCrypto.java`
(P1B-BE-0, used not edited), `patient-medical/**` (P1B-FE-C). Start after 1B.

## Out of scope / open questions
- [PO] The reveal reason list (vendor proposal above).
- [ops/owner] Which write-once storage (Quebec region, A-08) and who holds the digest key (A-09).
- The digest proves the log was not altered after the day closed; it does not stop a superuser who also controls the
  export target — separation of duties is A-28.
