# PRIV-A-45 — Block the same person from re-granting consent right after changing a contact, and notify the old contact

| Field | Value |
|---|---|
| Source | EFVP action A-45 (`docs/compliance/README.md`, `efvp-produit.md` §10, §8.2, appendix A); risk R-43 (rank 3, 12 → 6) |
| Severity / gate | Critical / Prod |
| Status | desk part: implemented and lead-verified 2026-11-27 (review fixes S3/S4/N1/N2 applied, full gate green), awaiting commit; rest: todo |
| Type | code |
| Size | L (> 2 days) |
| Depends on | Phase 1B merged (V8 adds `patients.email_changed_at` / `phone_changed_at` stamped by `PatientService.update`). Privacy officer: which of the three EFVP options the clinic uses (setting below, safe default built) and the wording of the old-contact notice. |
| Batch | B2 (buildable with the safe default; the notice text is a placeholder until the privacy officer validates it, and production stays blocked on that) |

## Why
LRSSS art. 105 (security) and art. 160 par. 2 (access in contravention): a link and every message go to the contact on
file. One staff member can today change a patient's e-mail to their own, record consent and send the link — the patient's
questionnaire and message thread then reach that person (R-43). The consent reset on contact change is not a control as
long as the same person can undo it in the next click (journal [efvp-redteam], [efvp-rule]).

## Current state (verified in code)
The three-call path, all with `PATIENT_WRITE` / `APPOINTMENT_WRITE`, which RECEPTION has
(`M/config/security/RolePermissions.java:26-27`):
1. `PUT /api/patients/{id}` → `PatientService.update` (`M/Services/PatientService.java:133-174`): overwrites e-mail/phone
   (`:149-150`); **only when consent was GRANTED** resets it to UNKNOWN with actor `system:contact-change`
   (`:154-162`) and cancels pending outbox rows (`:164-168`). The old value is not kept anywhere.
2. `PUT /api/patients/{id}/contact-preferences` → `ContactPreferencesService.update`
   (`M/Services/notifications/ContactPreferencesService.java:51-77`): refuses only a reset **to** UNKNOWN (`:54-56`); any
   caller may set GRANTED, including the person who just changed the contact.
3. `POST /api/appointments/{id}/send-link` or `/api/follow-ups/{id}/send-link` → `NotificationService` checks only that
   consent is GRANTED (`M/Services/notifications/NotificationService.java:156`); the dispatcher resolves the recipient at
   send time (journal [spec-r3]).

Phase 1A's desk shortcut `PUT …/contact-consent` (`M/controller/DeskConsentController.java:30-38`,
`ContactPreferencesService.setConsent`, `:87-111`) records a first answer only and refuses a re-grant after a
`system:contact-change` reset (`:97-102`). **Gap**: when consent was UNKNOWN (never asked) or WITHDRAWN before the
change, `PatientService.update` resets nothing and stamps nothing, so the desk path still accepts GRANTED from the person
who just changed the e-mail — the same redirection in three calls.

## Change
1. **Migration** (next free V-number at build time; V7 exists, 1B adds V8):
   ```sql
   ALTER TABLE patients ADD COLUMN contact_changed_by_sub VARCHAR(255);
   ALTER TABLE patients ADD COLUMN contact_changed_at TIMESTAMP(6) WITH TIME ZONE;
   ALTER TABLE notification_outbox ADD COLUMN recipient_enc VARCHAR(1024);   -- explicit recipient (old contact notice only)
   ALTER TABLE clinic_settings ADD COLUMN consent_regrant_policy VARCHAR(24) DEFAULT 'SECOND_PERSON' NOT NULL;
   ALTER TABLE clinic_settings ADD CONSTRAINT clinic_settings_consent_regrant_policy_check
       CHECK (consent_regrant_policy IN ('SECOND_PERSON', 'CONFIRM_WITH_REASON'));
   ```
   Re-create `notification_outbox_template_key_check` (+ `CONTACT_CHANGED_NOTICE`) and `audit_events_action_check`
   (+ `CONTACT_CONSENT_REGRANTED`, `CONTACT_CHANGE_NOTICE_QUEUED`).
2. **Stamp every contact change**: `PatientService.update` sets `contact_changed_by_sub = actor.sub()` and
   `contact_changed_at = now` whenever e-mail or phone changes, **whatever the consent was** (the 1B `*_changed_at`
   stamps stay).
3. **The rule** (one method `ConsentRegrantGuard.check(Patient p, ContactConsent target, Actor actor, RegrantBasis basis,
   boolean confirmed)`, called by `ContactPreferencesService.update` **and** `setConsent`, before any write):
   applies when `target == GRANTED`, the current value is not GRANTED, and `contact_changed_at` is within
   `aftercare.consent.regrant-window` (default `P30D`).
   - Policy `SECOND_PERSON` (default): if `actor.sub()` equals `contact_changed_by_sub` → `409`, error
     `SECOND_PERSON_REQUIRED`, message `Another staff member must record this consent after a contact change`. Another
     staff member must send `regrantBasis` (`PATIENT_IN_PERSON`, `PATIENT_PHONE_CALL_ON_FILE_NUMBER`,
     `PATIENT_WRITTEN_REQUEST`), else `400` field `regrantBasis`.
   - Policy `CONFIRM_WITH_REASON` (privacy officer's choice for a one-person front desk): the same person may proceed
     only with `regrantBasis` **and** `confirmed: true` (a second explicit confirmation in the UI).
   - Either way writes `CONTACT_CONSENT_REGRANTED` / `PATIENT`, detail
     `after=contact-change; basis=<BASIS>; same-person=<true|false>; from=<OLD>` (closed tokens only).
   - The desk `PUT …/contact-consent` keeps its first-answer rule and, inside the window, answers `409
     SECOND_PERSON_REQUIRED` for the person who changed the contact (it has no basis field; the file's preferences screen
     is the place for an override).
   - `ContactPreferencesRequest` and `ContactConsentRequest` gain optional `regrantBasis` and `confirmed`.
4. **Notice to the old contact** (at the change, step 2): when the old e-mail or phone was non-blank and the consent at
   that moment was GRANTED, enqueue one `CONTACT_CHANGED_NOTICE` per changed channel with `recipient_enc =
   PhiCrypto.encryptWithContext(oldValue, "outbox-recipient:" + patientId)`; the dispatcher uses `recipient_enc` when
   non-null (never the current contact), sends it at once like a manual send (not held by quiet hours, counted in the manual caps), and the template contains
   **no** new value: fr « {clinicName} : les coordonnées de votre dossier ont été modifiées le {date}. Si vous n'avez pas
   demandé ce changement, appelez la clinique au {clinicPhone}. » / en "{clinicName}: the contact details in your file
   were changed on {date}. If you did not ask for this, call the clinic at {clinicPhone}." (placeholder wording,
   [PO]; SMS body GSM-7 only — no U+00A0, per the [notifications] journal entry). Audit `CONTACT_CHANGE_NOTICE_QUEUED`
   detail `channel=EMAIL|SMS`. `recipient_enc` is nulled when the row reaches SENT/FAILED/CANCELLED.
5. **Settings**: `ClinicSettingsDTO` / request gain `consentRegrantPolicy` (`SETTINGS_MANAGE`, audited
   `CLINIC_SETTINGS_UPDATED` field name).
6. **Web**
   - Patient contacts card (preferences): on `409 SECOND_PERSON_REQUIRED` show « Un autre membre du personnel doit
     enregistrer ce consentement, car vous venez de modifier les coordonnées. »; for a different staff member, a required
     « Comment le patient a-t-il confirmé? » select; with policy `CONFIRM_WITH_REASON`, the same select plus the checkbox
     « Je confirme avoir vérifié la demande auprès du patient ».
   - Desk (front-desk consent buttons): the same 409 text, no override button.
   - Settings › Clinique: « Rétablir le consentement après un changement de coordonnée : Autre personne requise /
     Confirmation avec motif ».
   - Strings:

     | Key | fr-CA | en-CA |
     |---|---|---|
     | `error.code.SECOND_PERSON_REQUIRED` | Un autre membre du personnel doit enregistrer ce consentement, car vous venez de modifier les coordonnées. | Another staff member must record this consent because you just changed the contact details. |
     | `consent.regrant.basis` | Comment le patient a-t-il confirmé? | How did the patient confirm? |
     | `consent.regrant.PATIENT_IN_PERSON` | En personne, à la clinique | In person, at the clinic |
     | `consent.regrant.PATIENT_PHONE_CALL_ON_FILE_NUMBER` | Appel au numéro déjà au dossier | Call to the number already on file |
     | `consent.regrant.PATIENT_WRITTEN_REQUEST` | Demande écrite du patient | Written request from the patient |
     | `consent.regrant.confirm` | Je confirme avoir vérifié la demande auprès du patient | I confirm I checked the request with the patient |
     | `settings.consentRegrant` | Rétablir le consentement après un changement de coordonnée | Re-granting consent after a contact change |
     | `settings.consentRegrant.SECOND_PERSON` | Autre personne requise | Another person required |
     | `settings.consentRegrant.CONFIRM_WITH_REASON` | Confirmation avec motif | Confirmation with reason |

## Acceptance tests
1. **Three-call path, consent GRANTED before**: RECEPTION R1 changes the e-mail (`PUT /api/patients/{id}`), then
   `PUT …/contact-preferences {contactConsent: GRANTED}` → 409 `SECOND_PERSON_REQUIRED`; `POST …/send-link` → 409
   `NO_CONSENT`; no outbox row to the new address.
2. **Variant, consent UNKNOWN before** (the gap): R1 changes the e-mail, then `PUT …/contact-consent {GRANTED}` → 409
   `SECOND_PERSON_REQUIRED` (today: 200).
3. **Variant, consent WITHDRAWN before**: R1 changes the phone, `PUT …/contact-preferences {GRANTED}` → 409.
4. Another staff member R2: without `regrantBasis` → 400; with `PATIENT_IN_PERSON` → 200, one
   `CONTACT_CONSENT_REGRANTED` row with `same-person=false`; then send-link → 202.
5. Policy `CONFIRM_WITH_REASON`: R1 with basis but `confirmed:false` → 400; with both → 200, `same-person=true`.
6. Outside the window (clock + 31 days) R1 may grant without basis (normal preferences change).
7. Notice: R1 changes an e-mail whose consent was GRANTED → one `CONTACT_CHANGED_NOTICE` row; the dispatcher's
   recorded recipient is the **old** address; the rendered body contains neither the new address nor the patient's
   name; the French SMS body is GSM-7 (no U+00A0); `recipient_enc` is null after SENT.
8. Old consent UNKNOWN → no notice row (default, see open question).
9. 1B quick create with a new e-mail and `contactConsent: GRANTED` in one call is unaffected (first collection, no
   change stamp).
10. `MigrationTests` (new CHECK lists), `NotificationTemplatesTests` (new template fr/en), `DeskConsentTests`,
    `ContactPreferencesTests` green.
11. Karma: the 409 message on the contacts card and on the desk; the basis select required for a second person; the
    settings radio sends `consentRegrantPolicy`.

## Files likely touched
`M/Services/PatientService.java`, `M/Services/notifications/ContactPreferencesService.java`, new
`M/Services/notifications/ConsentRegrantGuard.java`, `NotificationService.java`, `NotificationDispatcher.java`,
`NotificationTemplates.java`, `M/Enums/NotificationTemplate.java`, `AuditAction.java`, new `RegrantBasis.java`,
`ConsentRegrantPolicy.java`, `M/Models/Patient.java`, `NotificationOutbox.java`, `ClinicSettings.java`,
`M/Models/Dto/ContactPreferencesRequest.java`, `ContactConsentRequest.java`, `ClinicSettingsDTO.java`,
`ClinicSettingsRequest.java`, `M/controller/DeskConsentController.java`, `M/Services/ClinicSettingsService.java`,
`R/db/migration/common/V{next}__consent_regrant.sql`, tests (`T/controller/DeskConsentTests.java`,
`T/Services/notifications/ContactPreferencesTests.java`, `NotificationDispatcherTests.java`, new
`T/controller/ConsentRegrantTests.java`, `T/migration/MigrationTests.java`);
`W/app/components/patient-file/patient-contacts/**`, `W/app/components/front-desk/**` (consent buttons),
`W/app/components/settings/settings.component.*`, `W/app/models/settings.model.ts`, `W/app/i18n/api-errors.ts`,
dictionaries.

Overlap with 1B (§11.7): **yes** — `PatientService.java`, `M/Models/Patient.java` (P1B-BE-0/BE-A; 1B adds the
`*_changed_at` stamps this ticket relies on), `W/components/front-desk/**` (P1B-FE-A), `api-errors.ts` (P1B-FE-0).
Start after 1B.

## Out of scope / open questions
- [PO] Which option the clinic uses (`SECOND_PERSON` default, or `CONFIRM_WITH_REASON`); the third EFVP option — a code
  sent to the **old** contact that the patient reads back — is not built here (it needs the patient-identity work of the
  portal phase).
- [PO] Notice wording; whether to send it when the old contact had no GRANTED consent (default: no, the patient said
  nothing about messages).
- [PO] Window length (30 days default).
- Applied pre-visit proposals (phase 1C) keep their own rule (journal [spec-r3]); they must call the same guard when 1C
  is built.

## Desk part built (w1-consent, 2026-11-27; review fixes by the lead the same day)
Done (no migration, no new column, no new Permission):
- `ContactPreferencesService.checkRegrant`, called by `update` (contact-preferences) **and** `setConsent` (desk `PUT …/contact-consent`)
  before any write: target GRANTED while the current value is not GRANTED, and the actor made **any** e-mail or phone change of
  the patient within `aftercare.consent.regrant-window` (default `P30D`, as above) → `409 SECOND_PERSON_REQUIRED`, message
  `Another staff member must record this consent after a contact change`. A later change by someone else does **not** free the
  first changer (review S4); another staff member who changed nothing records it. Quick create and registration are not changes.
- "Who changed it" comes from the `PATIENT_UPDATED` audit rows (field names `email`/`phone`, same transaction as the change;
  `AuditEventRepository.existsContactChangeBy`), because 1B stamps only `email_changed_at`/`phone_changed_at` without the actor.
  The `contact_changed_by_sub` column is therefore not needed for this part; add it with the rest if the guard must not depend on the audit log.
- Refusal = `ConsentRegrantRefusedException`; the **controllers** (`NotificationController`, `DeskConsentController`, through
  `ConsentRegrantAudit`) audit it after the rollback with `recordAccess` (review N1: no REQUIRES_NEW inside the service
  transaction): `CONTACT_PREFERENCES_UPDATED`, detail `contactConsent; refused=same-person-after-contact-change; from=<OLD>`
  (no new AuditAction, so no CHECK migration).
- Web: `ERROR_CODE_KEYS.SECOND_PERSON_REQUIRED` → `error.code.SECOND_PERSON_REQUIRED` (fr-CA + en-CA text of the table above);
  the desk fix panel and the contacts card already show `errors.text(...)`.
Differences from the text above: no `regrantBasis`/`confirmed` (so a second person needs no basis yet: test 4 is partly
covered), no policy setting, no `CONTACT_CONSENT_REGRANTED` row.
Acceptance tests covered: 1, 2, 3, 6 (+29 d refused, +31 d allowed), 9, 10 (existing suites), 11 partly (409 text) —
`ConsentRegrantTests` 8/8.
Still todo: migration + stamp columns, `regrantBasis`, `CONFIRM_WITH_REASON` policy and settings, the old-contact notice
(`CONTACT_CHANGED_NOTICE`, `recipient_enc`), basis select in the UI, tests 4-5, 7-8, 11 (rest).
