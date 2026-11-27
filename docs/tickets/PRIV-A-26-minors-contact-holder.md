# PRIV-A-26 — Minors 14-17: whose contact is it, who consented, hold sends, 14th-birthday flag

| Field | Value |
|---|---|
| Source | EFVP action A-26 (`docs/compliance/README.md`, `efvp-produit.md` §10, annexe D); risk R-41 (and R-26) |
| Severity / gate | High / Prod |
| Status | todo |
| Type | code |
| Size | L (> 2 days) |
| Depends on | Phase 1B merged. **Must be reconciled with phase 1C** (spec §12 V9 adds `patients.contact_owner` + `ContactOwner { SELF, PARENT_OR_TUTOR, OTHER }` + `PUT /api/patients/{id}/contact-owner`): one owner for the enum and the columns (see Change §0). [PO] P4 (who receives links and messages for a 14-17-year-old; under-14 consent holder) — the build ships the safe default below. |
| Batch | B2 (schema/UX design with 1C; safe defaults exist, no decision blocks the build) |

## Why
LRSSS art. 6 al. 4: the consent of a minor aged 14 or more is given by the minor, so a parent's "yes" to messages has
no effect for a 15-year-old; under 14 the parent or tutor consents. Art. 24: a parent's access to a 14-17-year-old's
information is not automatic. Today nothing tells staff that the phone on a teenager's file is the parent's, so
links, reminders and the whole message thread (contraception, mental health, abortion) can reach the parent (R-41),
and a child's file keeps the parent's contact silently after the 14th birthday.

## Current state (verified in code)
At HEAD `02d00e9`:
- `M/Models/Patient.java:37-41` `email`, `phone`, optional `dateOfBirth`; `:56-64` one `contactConsent` with
  `contactConsentUpdatedAt/BySub/ByName` — no field says whose contact it is or who gave the consent.
- `M/Services/notifications/ContactPreferencesService.java:52-75` (`PUT …/contact-preferences`, `PATIENT_WRITE`;
  refuses only a reset to UNKNOWN `:54-56`) and `:88-110` (`setConsent`, desk `PUT …/contact-consent`; first answer
  only, lead decision [p1a-fix]). Request records: `ContactPreferencesRequest.java:8-9`,
  `ContactConsentRequest.java:7` (String).
- `M/Services/notifications/NotificationService.java:149-168` `enqueue`: checks consent GRANTED, channel enabled,
  recipient, link; nothing about age. Automated triggers `NotificationTriggers.java:28-34` (follow-up enrolled,
  appointment created), reminder jobs `CheckInReminderJob`, `AppointmentReminderJob`.
- No age helper exists; jobs use `JobLockService.tryAcquire(name, lease)` (`JobLockService.java:46`).
- 1C (spec §12, §12.1 age rule: age at the business date of `scheduled_at`; 14-17 → contact and consent steps
  hidden; desk notice `CONTACT_OWNER_TO_CONFIRM`; fix panel three buttons) plans one `contact_owner` for both
  channels.

## Change
0. **Ownership with 1C.** Whichever lands first creates `M/Enums/ContactOwner { SELF, PARENT_OR_TUTOR, OTHER }`
   (1C's names; the README's `PATIENT / PARENT_OR_GUARDIAN / OTHER` maps 1:1). This ticket stores the owner **per
   channel** (`email_owner`, `phone_owner`), because a teenager often has their own phone and a parent's e-mail. If
   1C ships first with `contact_owner`, this migration copies it into both columns and drops it; 1C's
   `PUT …/contact-owner` then takes `{ "channel": "EMAIL" | "PHONE", "contactOwner": … }`. Lead updates spec §12.
1. Migration `V{next}__minor_contacts.sql` (next free V-number at build time):
   ```sql
   ALTER TABLE patients ADD COLUMN email_owner VARCHAR(16);
   ALTER TABLE patients ADD CONSTRAINT patients_email_owner_check CHECK (email_owner IN ('SELF','PARENT_OR_TUTOR','OTHER'));
   ALTER TABLE patients ADD COLUMN phone_owner VARCHAR(16);
   ALTER TABLE patients ADD CONSTRAINT patients_phone_owner_check CHECK (phone_owner IN ('SELF','PARENT_OR_TUTOR','OTHER'));
   ALTER TABLE patients ADD COLUMN contact_consent_given_by VARCHAR(8);
   ALTER TABLE patients ADD CONSTRAINT patients_consent_given_by_check CHECK (contact_consent_given_by IN ('PATIENT','PARENT','OTHER'));
   ALTER TABLE patients ADD COLUMN contact_review_required_at TIMESTAMP(6) WITH TIME ZONE;
   ```
   plus `audit_events_action_check` re-created with all current values + `CONTACT_OWNER_SET`,
   `MINOR_CONTACT_FLAGGED`. Null owner = "not said".
2. `M/Services/Ages.java` (pure): `OptionalInt yearsAt(LocalDate dob, LocalDate date)` (`Period.between`; a 29 Feb
   birthday turns 14 on 1 March in non-leap years); `AgeBand band(dob, date)` → `UNKNOWN`, `UNDER_14`, `MINOR_14_17`,
   `ADULT`. Business date from the Toronto clock.
3. Consent recording (`ContactPreferencesRequest` and desk `ContactConsentRequest` gain `consentGivenBy`, String parsed
   like 1A; `ContactPreferencesRequest` also gains `emailOwner`, `phoneOwner`):
   - band `MINOR_14_17` or `ADULT` + `consentGivenBy=PARENT` → `400` field `consentGivenBy` message
     `a patient aged 14 or more gives their own consent`.
   - band `UNDER_14` + `consentGivenBy=PATIENT` → `400` same field, message `a parent or tutor gives consent under 14`
     ([PO] to confirm, art. 6).
   - band `UNKNOWN` (no birth date): accepted with any value.
   - `consentGivenBy` required when the new value is GRANTED or WITHDRAWN and the band is not ADULT; for adults it
     defaults to PATIENT. Stored with the consent; audit detail gains `by=<value>`.
   - Owner changes audit `CONTACT_OWNER_SET` detail `channel=EMAIL; owner=SELF`.
4. **Hold**: `NotificationService.enqueue` (`:149`), after the consent check: if band is `MINOR_14_17` at the send
   date and the owner of the chosen channel is not `SELF` → manual sends `409 MINOR_CONTACT_UNCONFIRMED`
   (message `Confirm that this contact belongs to the patient`), automated sends skipped (return false, debug log,
   like `NO_CONSENT`). Also hold when `contact_review_required_at` is set, whatever the age.
5. **14th birthday job** `M/Services/jobs/MinorContactJob.java`: daily at 04:10 Toronto, lease `minor-contact`
   (30 min), honours `aftercare.jobs.enabled`: patients whose band is `MINOR_14_17` with any non-null email/phone
   whose owner is not `SELF` and `contact_review_required_at` is null → set it to now, audit
   `MINOR_CONTACT_FLAGGED` (system actor `system:minor-contact`, detail `reason=turned-14` or `reason=owner-not-self`).
   Cleared when staff set the owner(s) of the present channels (any value) through contact-preferences, recorded with
   audit. Logs counts only.
6. **DTOs**: `ContactPreferencesDTO` appended `emailOwner`, `phoneOwner`, `consentGivenBy`, `ageBand`,
   `contactReviewRequired`; `DeskPatientDTO` appended `contactReviewRequired` (boolean); `DeskStateCalculator` notice
   `MINOR_CONTACT_TO_CONFIRM` when band `MINOR_14_17` and a present channel's owner is not `SELF`, or review required.
7. **Web**:
   - Patient file › Contacts (`W/app/components/patient-file/patient-contacts/*` or the notifications tab where
     consent lives): beside e-mail and phone, « Cette coordonnée est : celle du patient · celle d'un parent ou tuteur ·
     autre » (three buttons, `PATIENT_WRITE`); consent form asks « Consentement donné par : le patient · un parent ou
     tuteur · autre » only when the band is not ADULT, with the forbidden option disabled and explained.
   - Arrivals / send-link: on `409 MINOR_CONTACT_UNCONFIRMED` show the fix panel with the three owner buttons; a
     click on « celle du patient » sets the owner and retries the send once (one extra click only for 14-17 files).
   - Strings (`W/app/i18n/dict/patient-file.*.ts`, `front-desk.*.ts`, core error codes):
     - `pf.contact.owner`: « Cette coordonnée est : » / "This contact belongs to:"
     - `pf.contact.ownerSelf`: « celle du patient » / "the patient"
     - `pf.contact.ownerParent`: « celle d'un parent ou tuteur » / "a parent or tutor"
     - `pf.contact.ownerOther`: « autre » / "someone else"
     - `pf.consent.givenBy`: « Consentement donné par : » / "Consent given by:"
     - `pf.consent.byPatient` « le patient » / "the patient"; `pf.consent.byParent` « un parent ou tuteur » / "a parent or tutor"; `pf.consent.byOther` « autre » / "someone else"
     - `pf.consent.minorOwn`: « À 14 ans ou plus, le patient consent lui-même. » / "From age 14, the patient consents for themselves."
     - `chip.notice.MINOR_CONTACT_TO_CONFIRM`: « Coordonnée d'un parent ? » / "Parent's contact?"
     - `error.code.MINOR_CONTACT_UNCONFIRMED`: « Patient de 14 à 17 ans : confirmez que la coordonnée est la sienne avant d'envoyer. » / "Patient aged 14 to 17: confirm the contact is theirs before sending."
     - `pf.contact.reviewTurned14`: « Le patient a eu 14 ans : vérifiez à qui appartiennent les coordonnées. » / "The patient turned 14: check whose contact details these are."

## Acceptance tests
1. JUnit `AgesTests`: 14th birthday exactly, the day before, 29 Feb 2012 → 13 on 2026-02-28 and 14 on 2026-03-01;
   null DOB → UNKNOWN; Toronto midnight boundary with the MutableClock.
2. JUnit `MinorConsentTests` (unique « Zzz-Test » patients, DOB relative to the test clock): age 15 +
   `consentGivenBy=PARENT` → 400 field `consentGivenBy`, consent unchanged; age 15 + PATIENT → 200, stored, audit
   detail has `by=PATIENT`; age 10 + PATIENT → 400; age 10 + PARENT → 200; adult without `consentGivenBy` → 200,
   stored PATIENT; desk `PUT …/contact-consent` follows the same rules.
3. JUnit `MinorHoldTests`: age 16, consent GRANTED by PATIENT, `phone_owner=PARENT_OR_TUTOR` → manual SMS send-link
   409 `MINOR_CONTACT_UNCONFIRMED`, automated appointment link not enqueued (outbox count unchanged); set
   `phone_owner=SELF` → manual send 200; e-mail with owner null → 409 (null is not SELF).
4. JUnit `MinorContactJobTests`: a patient turning 14 today with a phone and no owner gets
   `contact_review_required_at` and one `MINOR_CONTACT_FLAGGED` row; second run flags nothing; a 30-year-old and a
   13-year-old are not flagged; a lock held by another instance → no run; setting the owner clears the flag.
5. JUnit: adults are never held (regression: existing notification tests stay green).
6. JUnit: when 1C's `contact_owner` exists, the migration copies it into both columns (MigrationTests case with a
   pre-seeded row) — only if 1C landed first.
7. `MigrationTests`: CHECKs reject `'MOTHER'`; action loop covers the two new actions.
8. Karma: owner buttons send the right body; the forbidden consent option is disabled with the explanation; the
   Arrivals fix panel retries the send exactly once after « celle du patient ».

## Files likely touched
- `R/db/migration/common/V{next}__minor_contacts.sql`, `M/Enums/ContactOwner.java` (unless 1C created it),
  `M/Models/Patient.java`, new `M/Services/Ages.java`, `M/Services/notifications/ContactPreferencesService.java`,
  `NotificationService.java`, `M/controller/DeskConsentController.java`, `M/Models/Dto/ContactPreferencesRequest.java`,
  `ContactPreferencesDTO.java`, `ContactConsentRequest.java`, `DeskPatientDTO.java`, `M/Services/DeskPatients.java`,
  `M/Services/DeskStateCalculator.java`, new `M/Services/jobs/MinorContactJob.java`, `M/Enums/AuditAction.java`
- `T/Services/AgesTests.java`, new `T/controller/MinorConsentTests.java`, `MinorHoldTests.java`,
  `T/jobs/MinorContactJobTests.java`, `T/controller/DeskConsentTests.java`,
  `T/Services/notifications/ContactPreferencesTests.java`, `T/migration/MigrationTests.java`
- `W/app/components/patient-file/patient-contacts/*`, `patient-notifications/*`, `W/app/components/front-desk/**`,
  `W/app/models/*`, `W/app/shared/status.ts`, `W/app/i18n/dict/*`, `W/app/i18n/api-errors.ts`
- **1B overlap: yes** — `Patient.java`, `DeskPatientDTO`, `DeskPatients`, `AuditAction`, `MigrationTests`
  (P1B-BE-0), `DeskStateCalculator` (P1B-BE-B), front-desk web (P1B-FE-A), patient-file web (P1B-FE-C), models and
  status (P1B-FE-0). **1C overlap: yes** — `contact_owner`, `ContactOwner`, `PUT …/contact-owner`, the
  `CONTACT_OWNER_SET` action and the `CONTACT_OWNER_TO_CONFIRM` notice are all planned in spec §12; agree the shape
  above before either is built.

## Out of scope / open questions
- [PO] P4: who may receive links/messages for a 14-17-year-old, and whether a teenager may name a parent's phone as
  their own channel; build default: only `SELF` channels are used for 14-17.
- [PO] Under-14 consent holder (parent/tutor) and the art. 24 procedure for parental access to 14-17 information
  (no code here).
- [PO] Behaviour when the birth date is unknown; build default: no hold (the date of birth stays optional per A-17),
  but the 1C/desk flows ask for it.
- Delegation by or to minors is phase 3 (A-43).
