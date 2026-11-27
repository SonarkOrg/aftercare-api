# PRIV-A-06 — Revoke patient links without reissue and keep codes out of infrastructure logs

| Field | Value |
|---|---|
| Source | EFVP action A-06 (`docs/compliance/README.md`, `efvp-produit.md` §10); risks R-03, R-04, R-16 |
| Severity / gate | High / Prod |
| Status | todo |
| Type | code + ops-doc |
| Size | M (1-2 days) |
| Depends on | Phase 1B merged (`AccessPolicy`, `AppointmentService`, README owned by 1B packages). Part (d) link scope is PRIV-A-44. |
| Batch | B1 (no owner decision) |

## Why
LRSSS art. 105 (security measures) and art. 108 (incident handling): a link code is a bearer secret in a URL that opens
a questionnaire and the message thread. When a link leaks (wrong e-mail, forwarded SMS, shared phone) the clinic must be
able to kill it at once without sending a new one to a possibly wrong address, and the code must never sit in a proxy or
Tomcat access log readable by the host.

## Current state (verified in code)
- Revocation exists only as a side effect of reissuing: `AccessLinkService.issueForFollowUp` / `issueForAppointment`
  call `revoke(...)` then save a new link (`M/Services/AccessLinkService.java:64-78`, `:198-203`). No endpoint revokes
  without a new code; nothing revokes all links of a patient.
- Appointment delete removes links (`AccessLinkService.deleteForAppointment`, `:192-196`); follow-up close makes the link
  unusable by status (`FollowUpService.linkUsable`, `M/Services/FollowUpService.java:66-68`).
- Follow-up link life is ≤ 31 days: `@Max(30) Integer durationDays` (`M/Models/Dto/CreateFollowUpRequest.java:16`) +
  one grace day (`FollowUpService.java:65-67`). Keep.
- A revoked link already fails sends cleanly: the dispatcher asks `currentCodeForFollowUp/Appointment`
  (`M/Services/notifications/NotificationDispatcher.java:293-294`) and `LINK_UNAVAILABLE` exists
  (`M/Enums/NotificationError.java`).
- `R/application.yml` sets no `server.tomcat.accesslog.*` (default off) and nothing warns if it is turned on; the API
  README has no access-log rule (1B P1B-BE-D adds "drop request paths under `/api/public/q/`" to the README).
- The web SPA route `/q/:code` puts the code in the browser URL; `W/index.html` sets `referrer=no-referrer`.

## Change
1. **Endpoints** (same index in `AccessPolicy.RULES` and `T/security/AccessMatrix.ROWS`):

   | # | Method | Pattern | Permission | Insert after | AccessMatrix | `{}` on 999999 |
   |---|---|---|---|---|---|---|
   | 1 | POST | `/api/follow-ups/*/access-code/revoke` | `CLINICAL_WRITE` | `POST /api/follow-ups/*/access-code` | `CLINICAL` | 404 |
   | 2 | POST | `/api/appointments/*/access-code/revoke` | `APPOINTMENT_WRITE` | `POST /api/appointments/*/access-code` | `ALL` | 404 |
   | 3 | POST | `/api/patients/*/access-links/revoke` | `PATIENT_WRITE` | `GET /api/patients/*/notifications` | `ALL` | 404 |

   - No body. Response `200 { "revoked": n }` (n may be 0: idempotent). 404 unknown target (`Follow-up not found`,
     `Appointment not found`, `Patient not found`).
   - Effect: `revoked_at = now` on every live link of the target (3 = of every follow-up and appointment of the patient);
     pending outbox rows of template `FOLLOW_UP_LINK`, `CHECKIN_REMINDER`, `APPOINTMENT_LINK`, `APPOINTMENT_REMINDER`
     for those targets → `CANCELLED` (they would fail `LINK_UNAVAILABLE` anyway; cancel so staff see why).
   - Reissue stays the existing `…/access-code` (clinicians) or « Envoyer le lien » (which already needs a live code; with
     none it answers the existing `LINK_UNAVAILABLE` path → the desk shows « Lien révoqué — un clinicien peut en créer un
     nouveau »).
   - Audit `ACCESS_LINK_REVOKED` / `ACCESS_LINK` (resource from PRIV-A-02; if A-02 is not merged yet, add the resource
     here), one row per revoked link, resource id = link id, detail `scope=target` or `scope=patient`. Timeline
     (`ActivityService`): « Lien du patient révoqué » / "Patient link revoked". Re-create `audit_events_action_check`
     (+ `ACCESS_LINK_REVOKED`), `audit_events_resource_type_check` if `ACCESS_LINK` is new, and
     `patient_activity_kind_check` (+ `ACCESS_LINK_REVOKED`) in the next free V-number at build time (V7 exists, 1B adds V8).
2. **Startup warning** `M/config/AccessLogStartupCheck` (pattern of `RateLimitStartupCheck`): when
   `server.tomcat.accesslog.enabled=true` and the pattern contains `%r`, `%U` or `%q`, log once at WARN
   `Tomcat access log is on and records request paths; /api/public/q/ codes would be written to it` and, outside
   `local`, refuse to start unless `aftercare.security.allow-path-access-log=true`.
3. **Ops doc** `docs/deployment/access-log-redaction.md` (folded into the A-08 baseline later): nginx `map` / `log_format`
   that rewrites `^/(api/public/)?q/[A-Za-z0-9_-]{43}` to `/q/[redacted]`, the same for a CDN/ALB (CloudFront: disable
   URI in standard logs or use real-time logs with a field list without `cs-uri-stem`), and a check command:
   `grep -E '/q/[A-Za-z0-9_-]{43}' <log>` must print nothing.
4. **Web**: a « Révoquer le lien » button next to « Nouveau lien » / « Envoyer le lien » (appointment detail, patient file
   follow-up card, day board row menu) and « Révoquer tous les liens du patient » in the patient file Contacts card
   (`PATIENT_WRITE`), each with a confirm dialog. Strings:

   | Key | fr-CA | en-CA |
   |---|---|---|
   | `accessLink.revoke` | Révoquer le lien | Revoke link |
   | `accessLink.revokeAll` | Révoquer tous les liens du patient | Revoke all of the patient's links |
   | `accessLink.revokeConfirm` | Le lien cessera de fonctionner immédiatement. Aucun nouveau lien ne sera envoyé. | The link will stop working at once. No new link will be sent. |
   | `accessLink.revoked` | Lien révoqué | Link revoked |
   | `accessLink.revokedCount` | {n} lien(s) révoqué(s) | {n} link(s) revoked |
   | `accessLink.revokedNoReissue` | Lien révoqué — un clinicien peut en créer un nouveau | Link revoked — a clinician can create a new one |

## Acceptance tests
1. JUnit: issue a follow-up link, `POST …/access-code/revoke` → `{revoked:1}`; `GET /api/public/q/{code}` → 404 with
   the same body as an unknown code; the public thread → 404; a second revoke → `{revoked:0}`.
2. Appointment revoke as RECEPTION → 200; a pending `APPOINTMENT_REMINDER` outbox row becomes `CANCELLED`; the
   dispatcher sends nothing for it.
3. Patient revoke-all with one follow-up link and two appointment links → `{revoked:3}`, three `ACCESS_LINK_REVOKED` rows
   with `scope=patient`, one timeline row.
4. 404 for unknown ids; RECEPTION on the follow-up endpoint → 403 FORBIDDEN.
5. After revoke, `POST …/send-link` → existing `LINK_UNAVAILABLE` behaviour (no new code is minted).
6. `MessageService.thread` reports `open=false` when the revoked link was the only usable one.
7. Startup check test: `server.tomcat.accesslog.enabled=true` + pattern `%r` under profile `prod` → context fails; with
   `allow-path-access-log=true` → starts with one WARN; under `local` → WARN only.
8. `AccessMatrixTests`, `AccessPolicyCoverageTests`, `MigrationTests` green.
9. Karma: revoke buttons hidden without the permission; confirm dialog; toast text.
10. Ops: the doc's nginx snippet, run on a sample log line, prints `/q/[redacted]` (shell test in the doc).

## Files likely touched
`M/Services/AccessLinkService.java` (`revokeForFollowUp`, `revokeForAppointment`, `revokeAllForPatient`),
`M/controller/FollowUpController.java`, `AppointmentController.java`, `NotificationController.java` (or a new
`AccessLinkController`), `M/Repositories/PatientAccessLinkRepository.java`, `NotificationOutboxRepository.java`,
`M/config/security/AccessPolicy.java`, `M/Enums/AuditAction.java`, `ActivityKind.java`, new
`M/config/AccessLogStartupCheck.java`, `R/db/migration/common/V{next}__link_revocation.sql`,
`T/security/AccessMatrix.java`, `T/migration/MigrationTests.java`, `docs/deployment/access-log-redaction.md`;
`W/app/components/appointment-detail/**`, `patient-detail/**`, `appointments/**`, `patient-file/patient-contacts/**`,
`W/app/Services/Appointment.service.ts`, `FollowUp.service.ts`, `PatientFile.service.ts`, core dictionaries.

Overlap with 1B (§11.7): **yes** — `AppointmentController.java`, `AppointmentService.java` (P1B-BE-B),
`AccessPolicy.java`, `AuditAction.java` (P1B-BE-0), `appointment-detail/**`, `appointments/**` (P1B-FE-B),
`patient-detail/**` (P1B-FE-C), API `README.md` (P1B-BE-D). Start after 1B.

## Out of scope / open questions
- What a link opens (thread scope): PRIV-A-44.
- Patient-side « ce n'est pas moi » report button: not in this ticket.
- [PO] Whether a revoked-link event must be entered as a confidentiality incident (art. 108): procedure, not code.
