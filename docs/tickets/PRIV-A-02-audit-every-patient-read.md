# PRIV-A-02 — Audit every read of patient data, whatever the role and the paging cursor

| Field | Value |
|---|---|
| Source | EFVP action A-02 (`docs/compliance/README.md`, `efvp-produit.md` §10 and §8.2); risks R-05, R-27, R-45, R-85 |
| Severity / gate | Critical / Prod |
| Status | implemented and lead-verified 2026-11-27 (review fixes applied, full gate green), awaiting commit |
| Type | code |
| Size | L (> 2 days) |
| Depends on | Phase 1B merged (it adds `AuditService.recordAccessBatch`, `PATIENT_CREATED` and re-creates the audit CHECK lists in V8). Feeds PRIV-A-24, PRIV-A-27. |
| Batch | B1 (no owner decision needed) |

## Why
LRSSS art. 105 al. 2 par. 3° (journalisation in the governance policy) and r.2 art. 6-7 (annual review of accesses)
only work if the log is complete; art. 160 par. 2 fines accessing in contravention. Today most reads leave no trace, so
a curious staff member (R-05) or a reception login holding a link code (R-27) can read clinical data and nothing shows.
The audit log is a security measure; the art. 18 right goes through the art. 265 register (PRIV-A-25), not through this.

## Current state (verified in code)
Read at HEAD `02d00e9` (API) / `d721714` (web). `M/` = `src/main/java/com/aftercare/aftercareapi/`.

Already audited (do not duplicate): `GET …/medical` (`M/controller/PatientFileController.java:42-45`, `PATIENT_FILE_VIEWED`),
NAM reveal (`:63-68`), document download (`M/controller/DocumentController.java:46-49`), first thread page
(`M/controller/MessageController.java:39-46`), appointment detail (`M/controller/AppointmentController.java:77-80`,
`APPOINTMENT_VIEWED`), appointment list and patient appointments (`:120-131`, `recordListView … "list=schedule"`),
arrivals (`M/controller/ArrivalController.java:37-43`, `"list=arrivals"`), appointment link regeneration
(`M/Services/AppointmentService.java:304-306`, `ACCESS_LINK_ISSUED source=regenerate`), audit page 0 only
(`M/controller/AuditController.java:41`, `:71`). `audit_events.actor_role` already exists (V7, `AuditService.roleOf`,
`M/Services/AuditService.java:84-101`).

Not audited:
- `GET /api/patients` (`M/controller/UserController.java:39-42`) — returns every patient.
- `GET /api/patients/{id}` audits only callers **without** `CLINICAL_READ` (`UserController.java:47-51`).
- Thread pages with `before` (`MessageController.java:43`: `if (before == null)`); `before=9223372036854775807` returns
  the newest page unaudited (`MessageService.window`, `M/Services/MessageService.java:158-160`).
- Timeline (`M/controller/NoteController.java:30`), document list (`DocumentController.java:32`), patient alerts and the
  clinic feed (`M/controller/AlertController.java:28`, `:33`), follow-ups, patient check-ins and the check-in feed
  (`M/controller/FollowUpController.java:52`, `:74`, `:79`), emergency contacts and care team
  (`PatientFileController.java:154`, `:179`), contact preferences and notification list
  (`M/controller/NotificationController.java:34`, `:45`), inbox and unread count (`MessageController.java:29`, `:34`),
  report summary (`M/controller/ReportController.java:20`), audit log pages > 0.
- Writes with no audit row: follow-up create / close / link regenerate (`M/Services/FollowUpService.java:71`, `:134-143`,
  `:146`; the service has no `audit.` call), the link issued at appointment create (`AppointmentService.java:150`),
  appointment update / delete / status (`:237`, `:279`, `:328`), alert acknowledge / resolve (`AlertService` has no
  `audit.` call). `PATIENT_CREATED` is added by phase 1B (working tree, not HEAD).
- Patient-link traffic: `GET/POST /api/public/q/{code}` (`M/controller/PublicQuestionnaireController.java:26-34`,
  `M/Services/PublicQuestionnaireService.java` has no `audit.` call), public thread read and mark-read
  (`M/Services/PublicMessageService.java:56-99`; only a patient **send** is audited, `:88-89`). Failed link lookups are
  counted only in memory for rate limiting (`M/config/security/PublicRateLimitFilter.java:69-71`).
- `recordListView` (`AuditService.java:109-175`) is hard-wired to `APPOINTMENT_LIST_VIEWED` / `APPOINTMENT`.

## Change
1. **AuditService**: generalise `recordListView(actor, patientIds, detail)` into
   `recordListView(Actor, AuditAction, AuditResource, Collection<Long> patientIds, String detail)` (same per
   actor+action+patient+day+detail de-duplication, one `REQUIRES_NEW` transaction, `saveAll`, cache key gains the action);
   keep the old 3-argument overload delegating with `APPOINTMENT_LIST_VIEWED` / `APPOINTMENT`. Never call it inside a
   `@Transactional` service method (journal [p1b] BE-C): controllers call it after the read returns.
2. **New enum values** (re-create the named CHECK constraints `audit_events_action_check` and
   `audit_events_resource_type_check` with **all** V8 values plus these, in the next free V-number at build time — V7
   exists, 1B adds V8; update `MigrationTests` version list):
   - `AuditAction`: `PATIENT_LIST_VIEWED`, `PATIENT_DATA_VIEWED`, `AGGREGATE_VIEWED`, `FOLLOW_UP_CREATED`,
     `FOLLOW_UP_CLOSED`, `APPOINTMENT_CREATED`, `APPOINTMENT_UPDATED`, `APPOINTMENT_STATUS_CHANGED`,
     `APPOINTMENT_DELETED`, `ALERT_ACKNOWLEDGED`, `ALERT_RESOLVED`, `LINK_OPENED`, `LINK_SUBMITTED`,
     `LINK_THREAD_VIEWED`, `LINK_LOOKUP_FAILED`.
   - `AuditResource`: `FOLLOW_UP`, `CHECK_IN`, `ALERT`, `ACCESS_LINK`, `REPORT`.
3. **Reads, one row per request unless stated** (detail is a closed token, never a value):

   | Endpoint | Row |
   |---|---|
   | `GET /api/patients` | `PATIENT_LIST_VIEWED` / `PATIENT`, one per returned patient via `recordListView`, detail `list=patients` (PRIV-A-03 then pages it) |
   | `GET /api/patients/{id}` | `PATIENT_FILE_VIEWED` / `PATIENT`, detail `demographics`, **every role** (remove the `CLINICAL_READ` condition) |
   | `GET …/messages` | `MESSAGES_VIEWED` every page; detail `page=first` (no `before`) or `page=older` (any `before`, de-duplicated per actor/patient/day) |
   | `GET …/timeline` | `PATIENT_DATA_VIEWED` / `NOTE`, detail `section=timeline` |
   | `GET …/documents` | `PATIENT_DATA_VIEWED` / `DOCUMENT`, `section=documents` |
   | `GET …/alerts`, `…/follow-ups`, `…/check-ins` | `PATIENT_DATA_VIEWED` / `ALERT`, `FOLLOW_UP`, `CHECK_IN` |
   | `GET …/emergency-contacts`, `…/care-team` | `PATIENT_DATA_VIEWED` / `EMERGENCY_CONTACT`, `CARE_TEAM` |
   | `GET …/contact-preferences`, `…/notifications` | `PATIENT_DATA_VIEWED` / `PATIENT` `section=contact-preferences`; `NOTIFICATION` |
   | `GET /api/alerts`, `GET /api/check-ins`, `GET /api/messages/inbox` | `recordListView(… PATIENT_LIST_VIEWED, ALERT / CHECK_IN / MESSAGE, ids, "list=alerts" / "list=check-ins" / "list=inbox")` |
   | `GET /api/messages/unread-count`, `GET /api/reports/summary` | `AGGREGATE_VIEWED` / `MESSAGE` or `REPORT`, null patient, at most once per actor per day (in-memory key like `recordListView`) |
   | `GET /api/patients/{id}/audit`, `GET /api/audit` | `AUDIT_LOG_VIEWED` on every page (detail gains `page=n`), de-duplicated per actor/filter/day for `page>0` |

   Every row is written only after the read succeeded (a 404 is never a view, as today).
4. **Writes** (`recordChange`, same transaction): follow-up create (`FOLLOW_UP_CREATED` + `ACCESS_LINK_ISSUED`
   `source=create`), follow-up close, follow-up regenerate (`ACCESS_LINK_ISSUED` `source=regenerate`), appointment create
   (`APPOINTMENT_CREATED` + `ACCESS_LINK_ISSUED` `source=create`), update (detail = changed field names), delete, status
   (`APPOINTMENT_STATUS_CHANGED`, detail `to=<STATUS>`), alert acknowledge / resolve. `PATIENT_CREATED` comes from 1B.
5. **Patient-link traffic**: actor `new Actor("patient:link:" + link.getId(), "Patient")` (the pattern of
   `PublicMessageService.java:88`). `LINK_OPENED` / `ACCESS_LINK` on `GET /api/public/q/{code}`, `LINK_SUBMITTED` on
   `POST`, `LINK_THREAD_VIEWED` / `MESSAGE` on the public thread (every page). Throttle identical (link, action) rows to
   one per 5 minutes in memory (a link scanner must not flood the log; the per-code limit is already 30/min). Patient id =
   the link's patient; resource id = link id. Never the code or its hash.
6. **Failed link lookups**: `PublicRateLimitFilter` already sees every 404 (`:69-71`); add a counter per
   `ClientIpResolver.rateLimitKey` and a once-per-hour flush (`JobLockService`, lock `link-failures`) writing one
   `LINK_LOOKUP_FAILED` / `ACCESS_LINK` row per IP key with ≥ 1 failure, null patient, detail
   `ip=<first 16 hex of PhiCrypto.keyedHash("aftercare/audit-ip/v1", ip)>; count=<n>`. No code, no path.
7. Web: `W/app/models/audit.model.ts` (`AuditAction` union + `AUDIT_ACTIONS`), `enum.auditAction.*` and
   `enum.auditResource.*` keys in `W/app/i18n/dict/core.fr.ts` / `core.en.ts`:

   | Key | fr-CA | en-CA |
   |---|---|---|
   | `PATIENT_LIST_VIEWED` | Liste de patients consultée | Patient list viewed |
   | `PATIENT_DATA_VIEWED` | Section du dossier consultée | File section viewed |
   | `AGGREGATE_VIEWED` | Statistiques consultées | Statistics viewed |
   | `FOLLOW_UP_CREATED` / `FOLLOW_UP_CLOSED` | Suivi créé / Suivi terminé | Follow-up created / Follow-up closed |
   | `APPOINTMENT_CREATED` / `_UPDATED` / `_STATUS_CHANGED` / `_DELETED` | Rendez-vous créé / modifié / statut changé / supprimé | Appointment created / updated / status changed / deleted |
   | `ALERT_ACKNOWLEDGED` / `ALERT_RESOLVED` | Alerte prise en charge / Alerte résolue | Alert acknowledged / Alert resolved |
   | `LINK_OPENED` / `LINK_SUBMITTED` / `LINK_THREAD_VIEWED` | Lien ouvert par le patient / Réponses envoyées par lien / Messages lus par lien | Link opened by patient / Answers sent by link / Messages read by link |
   | `LINK_LOOKUP_FAILED` | Tentatives de lien invalide | Invalid link attempts |

## Acceptance tests
1. JUnit `AuditCoverageTests`: for every `GET` rule in `AccessPolicy.RULES` whose pattern starts with
   `/api/patients/*`, call it as ADMIN on a patient the test created and assert ≥ 1 new `audit_events` row with that
   `patient_id` and a non-null `actor_role`. A new GET rule without audit fails this test.
2. `GET /api/patients/{id}` as PHYSICIAN writes `PATIENT_FILE_VIEWED` detail `demographics` (today: none).
3. `GET …/messages?before=9223372036854775807` as NURSE writes `MESSAGES_VIEWED` detail `page=older`; a second call the
   same day writes nothing more; `GET …/messages` (no cursor) always writes `page=first`.
4. `GET /api/patients` as RECEPTION writes one `PATIENT_LIST_VIEWED` per returned patient id, once per day; a second
   call writes 0 rows (count by actor + action).
5. A 404 (`GET /api/patients/999999/timeline`) writes no `PATIENT_DATA_VIEWED` row.
6. Follow-up create writes `FOLLOW_UP_CREATED` and `ACCESS_LINK_ISSUED source=create` in the same transaction: a forced
   failure after the insert (mocked `ActivityService`) leaves neither row nor follow-up.
7. Public: opening a seeded link writes `LINK_OPENED` with `actor_sub = patient:link:{id}`; ten opens within one minute
   write one row; the row's `detail` and `actor_sub` never contain the code (assert on all columns).
8. 12 requests with random 43-char codes from one IP, then a flush → exactly one `LINK_LOOKUP_FAILED` row with
   `count=12`, null patient, and no code substring.
9. `ConnectionPoolTests` (pool of one) still passes with the new list audits (no nested `REQUIRES_NEW` in a read tx).
10. Log grep over the whole test run: no 43-char base64url string and no NAM shape in any log line.
11. Karma: `audit.model.spec` / dictionaries spec — every `AuditAction` has a fr and en label and they differ.

## Files likely touched
`M/Services/AuditService.java`, `M/Enums/AuditAction.java`, `M/Enums/AuditResource.java`,
`M/controller/UserController.java`, `MessageController.java`, `NoteController.java`, `DocumentController.java`,
`AlertController.java`, `FollowUpController.java`, `PatientFileController.java`, `NotificationController.java`,
`ReportController.java`, `AuditController.java`, `PublicQuestionnaireController.java`, `M/Services/FollowUpService.java`,
`AppointmentService.java`, `AlertService.java`, `PublicQuestionnaireService.java`, `PublicMessageService.java`,
`M/config/security/PublicRateLimitFilter.java`, new `M/Services/jobs/LinkFailureAuditJob.java`,
`R/db/migration/common/V{next}__audit_coverage.sql`, `T/migration/MigrationTests.java`, new
`T/security/AuditCoverageTests.java`, `T/controller/AuditBatchTests.java`; `W/app/models/audit.model.ts`,
`W/app/i18n/dict/core.{fr,en}.ts`.

Overlap with 1B (§11.7): **yes** — `AuditService.java` and `AuditAction.java` (P1B-BE-0), `UserController.java`
(P1B-BE-A), `AppointmentService.java`, `AppointmentController.java`, `ArrivalController.java` (P1B-BE-B),
`audit.model.ts` and core dictionaries (P1B-FE-0). Start only after 1B is committed.

## Out of scope / open questions
- Paging of the patient list (PRIV-A-03), staff rate limits (PRIV-A-05), tamper evidence (PRIV-A-15), the review
  report (PRIV-A-24), alerting on these rows (PRIV-A-27).
- Decision taken here (flag to the lead): `unread-count` and `reports/summary` carry no patient identity, so they get one
  aggregate row per actor per day instead of a row per call (the README asks to audit them; per-call rows on a 30 s poll
  would bury real reads).
- [PO] How long `LINK_*` rows and `LINK_LOOKUP_FAILED` rows are kept (same `auditMonths` today).

## Wave-2 contract delivered (w2-contract, 2026-11-27)
- DONE: `AuditAction` (+15 ticket values, +`ACCESS_LINK_REVOKED`, +`PRIVACY_GATE_CHANGED`), `AuditResource` (+`FOLLOW_UP`, `CHECK_IN`, `ALERT`, `ACCESS_LINK`, `REPORT`, and `SETTINGS` for A-40), both CHECK constraints re-created in V9 with every V8 value kept; web `AuditAction`/`AuditResource` unions, `AUDIT_ACTIONS`, `enum-values.ts` and the 17 + 6 fr/en labels in `core.*` (acceptance 11 holds). No new endpoint.
- LEFT: everything else (AuditService generalisation, controllers, services, link traffic, failure counter job, tests).

## Review fixes (lead, 2026-11-27)

- NOT_STAFF denials are throttled per matched AccessPolicy rule, not per raw path, so a non-staff login walking `/api/patients/1..N/…` writes one row per rule and window (test `AuditReadCoverageTests.notStaffDenialsAreThrottledPerRuleNotPerPatient`). Staff denials keep the per-path key.
- Not changed: `LinkFailureAuditJob` takes the cluster lock to flush a per-instance counter; with several instances a loser's counts wait for a later run (bounded, not lost). Accepted for now: one instance per clinic (A-50).
