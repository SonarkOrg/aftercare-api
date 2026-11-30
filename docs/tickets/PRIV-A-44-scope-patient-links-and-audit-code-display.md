# PRIV-A-44 — A link opens only its own messages, reception-issued links open none, and every staff display of a code is audited

| Field | Value |
|---|---|
| Source | EFVP action A-44 (`docs/compliance/README.md`, `efvp-produit.md` §10, appendix A); risks R-03, R-04, R-27 |
| Severity / gate | Critical / Prod |
| Status | partly implemented (wave 3a): built and green in tests, but V10 is not applied to the local DB, so no live /q/ messages or 390px check has been done |
| Type | code |
| Size | L (> 2 days) |
| Depends on | Phase 1B merged (part 0); PRIV-A-02 (link-read rows); PRIV-A-22 (same file `PublicMessageService`). Owner: confirm the behaviour change for reception-booked appointments (open question 1) — the build uses the README default. |
| Batch | B2 (schema + UX change; safe default chosen) |

## Why
LRSSS art. 105 and 160 par. 2 (access in contravention): a link code is a bearer grant. Today any usable link opens the
patient's **whole** message thread — every follow-up and every appointment, past and present — and reception, who has no
`CLINICAL_READ`, received the code in clear with a Copy button, so it could read clinical messages unaudited and post as
the patient (R-27, rated 9 → target 2). A forwarded appointment SMS also exposes post-operative messages (R-03, R-04).

## Part 0 — delivered by phase 1B (do not redo; verify)
In the 1B working tree (not yet at HEAD): `AppointmentService.codeFor(code)` returns the code only when
`CurrentStaff.has(CLINICAL_READ)`, used by `create` and `regenerateCode`; the walk-in returns an `ArrivalRowDTO` (no
code); the web shows « Nouveau lien » and the copy field only under `*appCan="'CLINICAL_READ'"` (appointment detail,
dashboard row menu, appointment form, day board, fix panel) and offers « Envoyer le lien » instead. Follow-up
create/regenerate are `CLINICAL_WRITE` (`M/config/security/AccessPolicy.java:67-71`), so every caller already has
`CLINICAL_READ`. Acceptance for part 0 is 1B's; this ticket's test 1 re-checks it after merge.

## Current state (verified in code at HEAD)
- `M/Services/PublicMessageService.java:56-64` `thread`: `staffMessages.window(patientId, before, limit)` — every
  message of the patient; `:66-92` `send` and `:94-99` `markRead` (marks **all** staff messages of the patient read up
  to an id, `PatientMessageRepository.markReadByPatient`) are patient-wide too; unread count is patient-wide
  (`countUnreadByPatient`, `M/Repositories/PatientMessageRepository.java:22-23`).
- `M/Models/PatientMessage.java:19-43`: messages carry `patient` and `accessLinkId` only; `accessLinkId` is set only on
  patient-sent messages (`PublicMessageService.java:84`); staff messages (`M/Services/MessageService.java:72-95`) have no
  link, follow-up or appointment.
- `M/Models/PatientAccessLink.java:25-49`: `createdBy` (subject string) but no record of the issuer's role and no flag
  for "opens the thread".
- `MessageService.openState` (`MessageService.java:167-184`): the staff thread is open while any usable link exists.
- No audit when a response hands a code to staff: follow-up create / regenerate (`M/Services/FollowUpService.java:71`,
  `:134-143`), appointment create (`M/Services/AppointmentService.java:150-156`); only appointment regenerate writes
  `ACCESS_LINK_ISSUED` (`:304-306`). The web copy action (`W/app/shared/access-link/access-link.component.ts:19-29`) is
  client-only; the field is rendered in five templates (`appointment-detail.component.html:70`,
  `appointment-form.component.html:8`, `appointments.component.html:145`, `dashboard.component.html:122`,
  `front-desk/fix-panel/fix-panel.component.html:20`, plus `patient-detail.component.html:125` for follow-ups).

## Change
1. **Migration** (next free V-number at build time; V7 exists, 1B adds V8):
   ```sql
   ALTER TABLE patient_messages ADD COLUMN follow_up_id BIGINT;
   ALTER TABLE patient_messages ADD COLUMN appointment_id BIGINT;
   CREATE INDEX idx_messages_fu ON patient_messages (patient_id, follow_up_id, id);
   CREATE INDEX idx_messages_appt ON patient_messages (patient_id, appointment_id, id);
   -- patient-sent messages inherit the context of the link they were sent through
   UPDATE patient_messages SET follow_up_id = (SELECT l.follow_up_id FROM patient_access_links l WHERE l.id = patient_messages.access_link_id),
                               appointment_id = (SELECT l.appointment_id FROM patient_access_links l WHERE l.id = patient_messages.access_link_id)
    WHERE access_link_id IS NOT NULL;
   ALTER TABLE patient_access_links ADD COLUMN opens_thread BOOLEAN DEFAULT TRUE NOT NULL;
   UPDATE patient_access_links SET opens_thread = FALSE
    WHERE created_by IN (SELECT auth0_subject FROM staff_members WHERE access_role = 'RECEPTION' AND auth0_subject IS NOT NULL);
   ```
   Re-create `audit_events_action_check` (+ `ACCESS_LINK_CODE_SHOWN`, `ACCESS_LINK_CODE_COPIED`). Legacy **staff**
   messages keep both contexts null: they stay visible to staff and to **no** link (safe default; open question 2).
2. **Context on every new message**:
   - Patient send: `follow_up_id` / `appointment_id` = the link's target.
   - Staff send (`POST /api/patients/{id}/messages`): `MessageSendRequest` gains optional `followUpId` / `appointmentId`
     (at most one); absent → the target of the newest link that is usable **and** `opens_thread`; none → existing 409
     `MESSAGING_CLOSED`; a given context that is not open → 409 `MESSAGING_CLOSED`. `MessageDTO` gains
     `followUpId`, `appointmentId`.
3. **Public thread scoped to the link** (`PublicMessageService`): `thread`, `send`, `markRead` and the unread count use
   new repository finders on `(patient_id, follow_up_id)` or `(patient_id, appointment_id)`;
   `markReadByPatient` gains the context. A link with `opens_thread = false` → the same 404 as an unknown code
   (`AccessLinkService.NOT_FOUND_MESSAGE`) on all three thread endpoints.
4. **Issuer rule**: `AccessLinkService.save` sets `opens_thread = CurrentStaff.has(CLINICAL_READ)` when a staff request
   is in context, `true` for the seeder and system callers. A clinician's « Nouveau lien » on a reception-booked
   appointment issues a link that opens its thread. `MessageService.openState` considers only `opens_thread` links.
   `PublicSessionDTO` gains `boolean messagesEnabled` (= `opens_thread` and the thread rule of `usableThreadLink`); the
   page hides the Messages tab when false.
5. **Audit of staff code display / copy**:
   - Every response that carries a plaintext code (`FollowUpWithCodeDTO`, `AppointmentWithCodeDTO` with a non-null code)
     writes `ACCESS_LINK_CODE_SHOWN` / `ACCESS_LINK` (resource id = link id, detail `source=create|regenerate`) in the
     same transaction.
   - Copy: `POST /api/follow-ups/{id}/access-code/copied` and `POST /api/appointments/{id}/access-code/copied`, no body,
     `204`, write `ACCESS_LINK_CODE_COPIED`; `app-access-link` gains `@Input() kind: 'followUp' | 'appointment'` and
     `@Input() targetId`, and calls it after a successful clipboard write (failure ignored, the copy is not blocked).
   - New rules (same index in `AccessPolicy.RULES` and `T/security/AccessMatrix.ROWS`):

     | Method | Pattern | Permission | Insert after | AccessMatrix | `{}` on 999999 |
     |---|---|---|---|---|---|
     | POST | `/api/follow-ups/*/access-code/copied` | `CLINICAL_READ` | `POST /api/follow-ups/*/access-code` (and A-06 revoke row) | `CLINICAL` | 404 |
     | POST | `/api/appointments/*/access-code/copied` | `CLINICAL_READ` | `POST /api/appointments/*/access-code` (and A-06 revoke row) | `CLINICAL` | 404 |
6. **Web**
   - Staff thread (`W/app/shared/message-thread/**`): each message shows a neutral chip with its context (« Suivi —
     chirurgie orthopédique » / « Rendez-vous du 14 nov. »; legacy: « Sans contexte »); the composer shows a context
     select only when more than one context is open.
   - Patient page: no Messages tab when `messagesEnabled` is false.
   - Strings:

     | Key | fr-CA | en-CA |
     |---|---|---|
     | `messages.context.followUp` | Suivi — {specialty} | Follow-up — {specialty} |
     | `messages.context.appointment` | Rendez-vous du {date} | Appointment on {date} |
     | `messages.context.none` | Sans contexte | No context |
     | `messages.context.pick` | Envoyer dans | Send in |
     | `messages.context.patientSees` | Le patient voit ce message seulement avec le lien de ce suivi ou de ce rendez-vous. | The patient sees this message only through the link of this follow-up or appointment. |

## Acceptance tests
1. Part 0 re-check: RECEPTION `POST /api/appointments` and `POST …/access-code` → `accessCode: null`; PHYSICIAN → a
   43-char code; walk-in response has no 43-char string.
2. Patient with follow-up F and appointment A (both links usable, both issued by a clinician): a message sent through
   F's link is **absent** from A's public thread and from A's unread count; a staff message sent in context A is absent
   from F's thread.
3. Legacy staff message (context null, inserted with JDBC) → visible in the staff thread, absent from every public
   thread.
4. Migration on H2 with V-previous data: a patient message with `access_link_id` gets its link's context.
5. RECEPTION creates an appointment, sends the link; opening the link: `GET /api/public/q/{code}` 200 with
   `messagesEnabled=false`; `GET/POST …/messages` and `…/messages/read` → 404 with the same body as an unknown code.
6. A clinician regenerates that link → the new link opens its thread (`messagesEnabled=true`).
7. Public `markRead` through F's link does not mark A's staff messages read.
8. Staff send with no context and two open contexts → goes to the newest usable `opens_thread` link's target; with
   `appointmentId` of a closed appointment → 409 `MESSAGING_CLOSED`.
9. Code display: PHYSICIAN follow-up create → one `ACCESS_LINK_CODE_SHOWN` with the new link id; RECEPTION appointment
   create (code null) → none; `…/copied` as NURSE → 204 + one `ACCESS_LINK_CODE_COPIED`; as RECEPTION → 403; unknown id →
   404.
10. No log line, audit column or response other than the two `*WithCodeDTO` contains a 43-char code (grep over the test
    run).
11. `AccessMatrixTests`, `AccessPolicyCoverageTests`, `MigrationTests`, `PublicMessageControllerTests` green.
12. Karma: `app-access-link` calls `…/copied` after `navigator.clipboard.writeText` resolves (spy) and not when it
    rejects; the patient page hides the Messages tab for `messagesEnabled: false`; the thread shows context chips; the
    composer select appears only with two open contexts.

## Files likely touched
`M/Models/PatientMessage.java`, `PatientAccessLink.java`, `M/Models/Dto/MessageSendRequest.java`, `MessageDTO.java`,
`PublicSessionDTO.java`, `M/Repositories/PatientMessageRepository.java`, `M/Services/PublicMessageService.java`,
`MessageService.java`, `AccessLinkService.java`, `PublicQuestionnaireService.java`, `FollowUpService.java`,
`AppointmentService.java`, `M/controller/FollowUpController.java`, `AppointmentController.java`,
`M/config/security/AccessPolicy.java`, `M/Enums/AuditAction.java`,
`R/db/migration/common/V{next}__link_scope.sql`, tests (`T/controller/PublicMessageControllerTests.java`,
`MessageControllerTests.java`, `T/security/AccessMatrix.java`, `T/migration/MigrationTests.java`);
`W/app/shared/access-link/**` and its six call sites, `W/app/shared/message-thread/**`,
`W/app/components/patient-questionnaire/**`, `W/app/models/message.model.ts`, `public-session.model.ts`,
`W/app/Services/FollowUp.service.ts`, `Appointment.service.ts`, dictionaries.

Overlap with 1B (§11.7): **yes** — `AppointmentService.java`, `AppointmentController.java` (P1B-BE-B; part 0 lives
there), `AccessPolicy.java`, `AuditAction.java` (P1B-BE-0), `appointment-detail/**`, `appointment-form/**`,
`appointments/**`, `dashboard/**` (P1B-FE-B), `front-desk/fix-panel/**` (P1B-FE-A), `patient-detail/**` (P1B-FE-C).
`PublicMessageService.java` is in no 1B package (coordinate with PRIV-A-22). Start after 1B.

## Out of scope / open questions
1. [owner] Appointments booked by reception will no longer let the patient write to the clinic before the visit
   unless a clinician issues a new link. Default (README): no thread. Alternative for the owner: let reception-issued
   links open a **new, empty** thread context (patient can write, reception still cannot read because it has no
   `CLINICAL_READ` and no code) — safe too, but needs the owner's yes.
2. [PO] Legacy staff messages with no context: hidden from links (default) or attached to the newest context by a
   one-time job.
3. Count-only unread endpoint and deferred thread load: PRIV-A-51.

## Wave 3a build notes

### What was built
- Link scoping and code-display audit as in the ticket: V10__link_scope.sql (opens_thread, message context copied from the link, reception-issued links closed), context-scoped public thread, send, markRead and unread-count endpoints, ACCESS_LINK_CODE_SHOWN / ACCESS_LINK_CODE_COPIED audit with the "copied" endpoints, web context chips, composer select, and the audit labels.
- Verified results: backend 1467 tests, 0 failures, 0 errors, 5 skipped; web Karma 1481 of 1481; initial bundle 649.63 kB (budget 650 kB); i18n:check 0 findings.

### Cut from scope
- Owner decision 1 alternative (reception-issued links open a new, empty thread context so the patient can write before the visit): not built. Default from the ticket/README is no thread for reception-issued links; needs the owner's yes. The UI must say nothing about it.
- Privacy officer decision 2 (attach legacy staff messages with no context to the newest context by a one-time job): not built. Legacy staff messages stay visible to staff only and to no public link (ticket default). Staff sees them as "Sans contexte".
- Count-only unread endpoint and deferred thread load were already done by A-22/A-51 (PublicMessageController.java:29); only the scoping of that count is in this plan (API-4/API-5).
- No backfill of context onto legacy STAFF messages and no retroactive change to links issued by ADMIN/other roles before V10 (they keep opens_thread=true by the column default; only links whose created_by is a RECEPTION staff subject are set false).

### Deviations from the ticket
- Part 0 is already at HEAD (AppointmentService untouched). codeFor() (AppointmentService.java:434-436) returns the code only with CLINICAL_READ, used in create :164 and regenerateCode :457; the walk-in at :356 returns no code. Part 0 needs only a re-check test, no code.
- ACCESS_LINK_ISSUED is already written by FollowUpService.java:118 and :148 and AppointmentService.java:157, :357, :454; the ticket was wrong. Only ACCESS_LINK_CODE_SHOWN / ACCESS_LINK_CODE_COPIED were missing.
- Ticket line numbers are stale (PublicMessageService thread :58-68, unreadCount :70-75, send :77-103, markRead :105-110, patientId :112; MessageService.send :72-95, openState :167-184, window :157-165; AppointmentService.create :129-165, regenerateCode :445-458, codeFor :434; AccessLinkService.save :264-273).
- Migration SQL: the column is `auth0subject` (h2 V1__baseline.sql:389, postgresql V1 :389) and the role column is `access_role` (V2__rbac.sql:1), not staff_members.auth0_subject.
- Next migration is V10__link_scope.sql, not V8: db/migration/common holds V2..V9 (V9__wave2_privacy_contract.sql re-created audit_events_action_check at lines 34-60 with ACCESS_LINK_REVOKED and PRIVACY_GATE_CHANGED), so the new CHECK list starts from the V9 list. MigrationTests.java:27-29 (v1ToV9AreAppliedSuccessfully) was renamed and extended to 10.
- Ticket change 4 ("CurrentStaff.has(CLINICAL_READ) when a staff request is in context, true for the seeder and system callers") does not work: CurrentStaff.has (config/security/CurrentStaff.java:17-30) returns false with no Authentication, so seeder links (LocalDataSeeder.java:531,544,546) would be created closed. A separate in-staff-request check is used (authority CurrentStaff.STAFF_AUTHORITY set at StaffContextFilter.java:48).
- The ticket listed three thread endpoints; PublicMessageController.java:29 has a fourth, GET /api/public/q/{code}/messages/unread-count (PublicMessageService.unreadCount :70-75, from A-22/A-51), which also uses countUnreadByPatient and now scopes and answers 404 for opens_thread=false links.
- The ticket never said how the staff web gets context labels. MessageDTO (Models/Dto/MessageDTO.java:7) had no such fields; ThreadDTO (Models/Dto/ThreadDTO.java:8) gained a contexts list (kind, id, specialty or scheduledAt, open) and the web Thread model (models/message.model.ts:13-16) too.
- Web audit labels for the two new audit actions were missing from "Files likely touched": app/models/audit.model.ts:18 and :36, app/i18n/enum-values.ts:56, enum.auditAction.* keys in i18n/dict/core.fr.ts and core.en.ts.
- Actual app-access-link call sites: front-desk/fix-panel/fix-panel.component.html:46, appointment-detail.component.html:77, appointment-form.component.html:8, patient-detail.component.html:128, appointments.component.html:147, dashboard.component.html:122.
- Access rows: AccessPolicy has /api/follow-ups/*/access-code at :78 and revoke at :79, appointments access-code :98 and revoke :99 (APPOINTMENT_WRITE, 'ALL' in AccessMatrix.java:97-98). The new "copied" rows go after the revoke rows (AccessPolicy.java:79 and :99, AccessMatrix.java:80 and :98) at the same index in both lists. The appointment access-code row itself stays open to RECEPTION.
- The web copy handler is copy() at access-link.component.ts:21-31 with no HttpClient, so it needed a service injection; AccessLinkService (web, Services/AccessLink.service.ts) already had revoke calls and now hosts copied(). The existing allow-list entries /follow-ups/* and /appointments/* (auth.config.ts:6,9) cover the new paths (21-entry pin unchanged).
- i18n keys messages.context.* live in the CORE dictionary (core.fr.ts/core.en.ts), like messages.title (core.en.ts:654) and thread.*, because the message-thread is shared by patient-detail and messages pages.

### Open questions
- Owner: should a RECEPTION regenerate of a clinician-issued link keep the old thread? Today the new link has opens_thread=false and closes that patient's thread (ticket default, not confirmed). Alternatively reception uses send-link only.
- Owner: decision 1 alternative above (new empty thread context for reception-issued links).
- Privacy officer: decision 2 above (legacy staff messages with no context).
- Lead: the local DB (flyway max version 9) must be reset and the API restarted so V10 applies; then run the live /q/ messages check (reception link: no Messages tab, 404 on thread endpoints; clinician link: thread works) and the 390px walkthrough. Initial bundle has 0.37 kB of headroom, so keep any new UI lazy.
