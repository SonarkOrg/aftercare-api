# Arrivals, health-card capture, pre-visit and patient access — implementation spec

Date: 2026-11-26. Status: accepted design, nothing implemented yet. Branch for all work: `claude/determined-cray-fucw4d` in
both repos. Subagents never commit or push; the lead verifies live and commits.

This spec merges three designs (front-desk-first, patient-first, risk-first). It is written so that mid-level engineers
can implement the work packages of §9, §15, §21 and §26 **in parallel without talking to each other**: the contract in
this file is the only shared interface. If the code and this file disagree on an existing name, the code wins (check it);
if two packages disagree on a new name, this file wins.

Research tiers used below: **[V]** verified from a primary source, **[S]** search-snippet only, **[PO]** decision owed by
the privacy officer, **[CL]** by a clinician, **[OW]** by the owner. Sources: `docs/research/front-desk-pain-points.md`,
`docs/research/health-card-and-patient-access.md` and the two fact-checks recorded in the `CLAUDE.md` journal.

Abbreviations for paths: `M/` = `aftercare-api/src/main/java/com/aftercare/aftercareapi/`, `T/` =
`aftercare-api/src/test/java/com/aftercare/aftercareapi/`, `R/` = `aftercare-api/src/main/resources/`, `W/` =
`fe-aftercare-web/src/app/`, `S/` = `fe-aftercare-web/src/styles/`.

## Contents

1. Decisions (what was taken from which design, what was rejected)
2. Vocabulary and scope by phase
3. Cross-phase rules (NAM handling, identity levels, audit actors, error body)
4. Phase 1A — desk: data model and migration V7
5. Phase 1A — API
6. Phase 1A — policy, audit, state machines
7. Phase 1A — frontend
8. Phase 1A — seed data
9. Phase 1A — work packages and acceptance criteria
10. Phase 1A — end-to-end test script
11. Phase 1B — pre-visit: data model and migration V8
12. Phase 1B — API
13. Phase 1B — policy, audit, notifications, state machines
14. Phase 1B — frontend
15. Phase 1B — work packages, acceptance criteria, end-to-end script
16. Phase 2 — patient account and portal v1: scope and switches
17. Phase 2 — data model and migration V9
18. Phase 2 — API
19. Phase 2 — policy, audit, notifications, state machines
20. Phase 2 — frontend
21. Phase 2 — work packages, acceptance criteria, end-to-end script
22. Phase 3 — delegation, representatives, correction requests, visibility: scope
23. Phase 3 — data model and migration V10
24. Phase 3 — API, policy, audit, notifications, state machines
25. Phase 3 — frontend
26. Phase 3 — work packages, acceptance criteria, end-to-end script
27. Staff workload check
28. Deliberately not built
29. Open questions and the safe defaults chosen
30. Risks

---

## 1. Decisions

Judging criteria: (1) removes work from the front desk, never adds it; (2) usable by patients including the elderly;
(3) privacy and legal safety in Quebec; (4) fits the existing code with minimal churn; (5) each phase shippable alone.

### 1.1 Taken

| # | Decision | From | Why |
|---|---|---|---|
| D1 | "Check-in" keeps meaning the daily follow-up answer. Reception uses **arrival / « arrivée »** (`arrival`), the patient's advance work is **pre-visit / « Préparer ma visite »** (`previsit`), the account area is **« Mon dossier »** (`portal`). | all three | `/api/check-ins`, `CheckInFeedService`, `FOLLOW_UP_CHECKIN` own the word. |
| D2 | Arrival is a **timestamp** (`appointments.arrived_at` + source + actor), not a new `AppointmentStatus`. | all three | A status would touch about 15 places (CHECK constraint, `OPEN_STATUSES`, metrics, reports, reminder job, `LocalProfileTests`, chips, board groups, `enum-values.ts`, `FIELD_MESSAGE_KEYS`). |
| D3 | **One box, one list**: a dedicated Arrivals screen with today's rows and a single scan-or-type box; Enter marks the highlighted row arrived; a full keyboard map. | front-desk-first | Typing is the product, the scanner is an accelerator; no mode switch. |
| D4 | The Arrivals screen is the route **`/appointments/arrivals`**, a third pill beside Day / Week, in its own lazy module. No eighth top-bar item, no change of landing page. | risk-first (route), front-desk-first (screen) | Stays under the existing "Appointments" nav item and the existing `/appointments/*` interceptor entry; a separate module gives disjoint file ownership. Capture bar inside the existing day board (patient-first) was rejected: it puts three packages into `appointments.component.*`. |
| D5 | **Undo, never confirm** for arrival and walk-in (6-second toast, key `U`); "Annuler l'arrivée" stays on the row all day. | front-desk-first | A confirm is one blocking click per patient. |
| D6 | **Nothing blocks arrival** except a closed appointment or the wrong day. Card and file problems are chips on the row. | all three | The bad case is already 3–5 minutes [V thesis]. |
| D7 | Find-by-card uses a **keyed blind index** (`patients.health_number_hash`, HMAC-SHA-256), not unique. | all three | See §3.1.5. A child under one may be seen on a parent's card [V]; old duplicates must not break the migration. |
| D8 | The index key is **derived** from the existing PHI key with a fixed label (no new secret to provision). | patient-first | Phase 1 must not wait on ops. A separate key adds nothing if the main key leaks (the NAM is decryptable with it) and the index is rebuildable. Rejected for now: separate `PHI_INDEX_KEY` (front-desk-first, risk-first); listed in §29. |
| D9 | One new permission **`HEALTH_CARD_CAPTURE`** for all four roles: look up by NAM, set a NAM where none is on file, set the expiry. Reveal, replace and clear stay clinical. | patient-first, risk-first (name); all three (idea) | Without it card capture at the desk is impossible. Explicit policy decision, see §29 Q1. |
| D10 | **Reception never receives a NAM, not even masked.** Desk DTOs say `card.onFile`, `card.expiry`, `card.status`. | risk-first | The mask shows the four letters and the last two digits; the hidden six digits are the birth date (+50 on the month for female), which the same screen shows. Mask + date of birth + sex = the whole NAM. |
| D11 | Quick patient = **first name, last name, date of birth**. E-mail, phone, gender, address become optional everywhere (`PatientDTO` relaxed too). | patient-first, risk-first | Nine mandatory fields are the largest desk cost in the code. Date of birth stays required at the desk because duplicate detection, the pre-visit identity step and the age rules need it. |
| D12 | Match before create: `409 POSSIBLE_DUPLICATE` (same name key + date of birth) and `409 HEALTH_NUMBER_IN_USE` (same index on another file), each overridable with one deliberate choice that is audited. | risk-first (two codes, reason), front-desk-first (flow) | No silent second file; no hard block. |
| D13 | Reception cannot replace a different NAM that is on file (`409 HEALTH_NUMBER_MISMATCH`); a clinician does it with the existing endpoint. | front-desk-first, patient-first | A different number at the desk most often means the wrong file was picked. |
| D14 | List views are audited **per patient, de-duplicated per (actor, patient, business day)**, in one batch insert. Appointment detail reads get `APPOINTMENT_VIEWED`. | front-desk-first | The hard rule says every read of a patient's data is audited; one aggregate row (patient-first, risk-first) would not name the patient and could not feed the patient's journal later. The batch avoids the recorded REQUIRES_NEW-per-row mistake. |
| D15 | `audit_events.actor_role` snapshot from V7 on. | risk-first | The patient journal (phase 2) must show the role at the time. |
| D16 | The appointment link stays usable until the **end of the appointment's business day** (was: until the start time). | front-desk-first, risk-first | A late patient, and every walk-in, would otherwise have a dead link in the waiting room. Grace minutes as a setting (patient-first) rejected: one more setting for no gain. |
| D17 | Pre-visit **reuses the `APPOINTMENT` access link** and the `/q/{code}` page; no new link kind. | all three | Avoids changes in `usableLink`, `PublicMessageService.patientId`, `patientIdOf`, the notification link gate. |
| D18 | The NAM is **never typed or shown on a public page**; the public identity check is the date of birth in a POST body. | patient-first, risk-first | Hard rules; A-29 art. 9.0.0.1; a public NAM field is an existence oracle. Front-desk-first's optional patient-typed NAM rejected. |
| D19 | After the date of birth is accepted the browser holds a **30-minute session token in memory** (`X-Previsit-Session`); the token is hashed at rest. | patient-first, front-desk-first | A server-side "identity passed" flag (risk-first) would let a forwarded link skip the check later. |
| D20 | A wrong date of birth answers `422 IDENTITY_MISMATCH` with `attemptsLeft`; five failures lock the **pre-visit steps of that appointment** only. The questionnaire, the messages and the desk path keep working. | patient-first (message), risk-first (soft lock) | The link holder already proved possession; a count helps people who mistype. Charging the per-IP failure bucket (front-desk-first) would lock out a whole waiting room that shares one address. |
| D21 | A link holder can only **propose** an e-mail or phone change; staff apply it with one click when the patient is at the desk. The patient's own consent, language, preferred channel and card expiry are written directly. | risk-first | Link + date of birth must not be enough to redirect all future links and the message thread ("reception redirected messages" is a recorded mistake; this is the same hole from the patient side). The one click replaces the spoken "vos coordonnées ont changé ?". |
| D22 | Attendance step: "Oui, je serai là" stamps `confirmed_at`; "Je ne peux pas venir" shows the clinic phone and changes nothing. | patient-first, trimmed | Replaces confirmation calls. Self-cancellation rejected for now (no slot model, cut-off policy undecided), §28. |
| D23 | Helper mode ("Vous aidez un proche ?") is declared, stored (`completed_by_helper`), not verified. | patient-first | The 75-year-old with a basic phone whose daughter helps. |
| D24 | Return visits collapse to one "Rien n'a changé" screen when contact details were confirmed in the last 12 months and the notice version is unchanged. | patient-first, front-desk-first | About 7 patients in 100 need a change. |
| D25 | Second nudge to non-completers is a new template `PREVISIT_NUDGE` with its own job and dedupe key. | patient-first, risk-first | Cleaner than a second stage of `APPOINTMENT_REMINDER`. |
| D26 | Accounts are a **separate security world**: `/api/portal/**`, its own filter chain, opaque session, own policy table; staff tokens never work there and portal sessions never work on staff routes. | all three | `StaffContextFilter` treats every JWT as a staff candidate. |
| D27 | **Two assurance levels**: `BASIC` (self-created from the visit link + a code sent to the contact on file: visits, pre-visit, own answers, messages) and `VERIFIED` (after an in-person identity confirmation by staff: medical summary, documents, access journal, download, sharing). | patient-first | Account creation costs the desk nothing; the whole file needs more than a link and a birth date; the card is not photo ID for under-14s and by default 75+ [V]. |
| D28 | **Step-up**: download, contact change and sign-in-method changes need a passkey assertion or a fresh code (under 10 minutes). | risk-first | SMS codes can be intercepted. |
| D29 | Sign-in is **one-time code first-class, passkey optional**; no passwords. | all three | A basic phone can receive a code that is typed on any browser. |
| D30 | Clinical sections of the portal are behind **per-section switches** that default to off; clinician notes are not shown in v1. | risk-first (3a/3b split), front-desk-first (naming the gap) | Art. 17 holds and art. 20 masking need [CL]/[PO] rules; "see my whole file" is not claimed before it is true. |
| D31 | Individual, documented, time-limited **document hold** with automatic release; no category-wide delay. | patient-first | Art. 17 al. 2 [V]; the 7-day rule is ministry DSQ policy, not clinic law. |
| D32 | Every portal read goes through one resolver (`PortalAccess.resolve(account, patientId, scope)`) and an account is a **person**, not a patient (`portal_accounts.patient_id` nullable). | risk-first | Phase 3 delegation adds rows, not rewrites. |
| D33 | Two delegation types, never merged: patient-granted « personne de confiance » and staff-recorded « représentant légal ». Desk-assisted grant for a patient without a smartphone (code sent to the patient's own phone). | all three; patient-first (desk-assisted) | Law differs for each; wording copies the Carnet santé [V]. |
| D34 | An optional `details` object on the error body carries `candidates` and `attemptsLeft`. | this spec | The existing `ApiError` record has no room for them. |

### 1.2 Rejected

| Rejected | From | Why |
|---|---|---|
| "Arrive on scan" without Enter | front-desk-first | The Enter is the human check that the person matches the name and birth date shown. |
| Card outcome codes at arrival (`NOT_PRESENTED`, `EXCEPTION`, `NOT_REQUIRED`, keys 1–4) | front-desk-first | Extra keystrokes with no consumer (no billing); LRSSS art. 13 necessity. |
| NAM-derived candidates across all patients by surname letters | front-desk-first | The letters come from the birth surname [V]; candidates are limited to files without a NAM whose date of birth equals the date in the NAM. |
| Masked NAM on desk rows | front-desk-first, patient-first | D10. |
| `patient_duplicate_flags` table and admin list | risk-first | Scope. The override is audited (`DUPLICATE_OVERRIDDEN`) and findable in the audit log. |
| Staff lookup rate limit as a hard wall | risk-first (kept, softened) | Kept at 120 NAM lookups per staff member per hour with a message that says to continue by name; it is not a new screen. |
| Immediate contact write from a link + notice to the old address | patient-first, front-desk-first | D21. The notice to the old address is kept for **account** contact changes (phase 2). |
| Uniform 404 for a wrong birth date | front-desk-first | D20. |
| Poster QR with a presence secret in the URL fragment | risk-first | A second page (`/ici`), localStorage and a rotation procedure. Self-arrival (phase 2, optional, off) uses a static 4-digit desk code typed by the patient, capped per link. |
| Self-arrival in phase 1 | all three had it in their phase 2 | Not in the owner's phase-1 list; presence proof is an owner decision. |
| Patient self-cancellation, reschedule, waitlist | patient-first | No slot model; cut-off policy undecided. Recommended next. |
| Category-wide result delays, notes in portal v1, accounts under 14, delegation by 14–17 | — | Law and [PO]/[CL] decisions, §28–29. |
| Kiosk, shared tablet, waiting-room display, OCR, card images, 2D-barcode parser, check-digit validation, RAMQ eligibility, Auth0 or SAG for patients | — | §28. |

---

## 2. Vocabulary and scope by phase

| Concept | Code name | API | Web route | French UI | English UI |
|---|---|---|---|---|---|
| Reception arrival | `arrival` | `/api/appointments/{id}/arrival` | `/appointments/arrivals` | Arrivées · « Marquer l'arrivée » · chip « Sur place » | Arrivals · "Mark arrived" · chip "Here" |
| Walk-in | `walkIn` | `/api/appointments/walk-in` | same screen | Sans rendez-vous | Walk-in |
| Health card | `healthCard` / `card` | `/api/patients/{id}/health-card` | — | Carte d'assurance maladie · numéro d'assurance maladie (NAM) | Health insurance card · health insurance number |
| Pre-check-in | `previsit` | `/api/public/q/{code}/previsit/**` | `/q/{code}` (same page) | Préparer ma visite | Prepare my visit |
| Patient account area | `portal` | `/api/portal/**` | `/portal/**` | Mon dossier | My file |
| Patient-granted delegate | `delegation` (`PATIENT_GRANTED`) | `/api/portal/patients/{pid}/delegations` | `/portal/sharing` | Personne de confiance · Gestion des accès | Trusted person · Access management |
| Legal representative | `delegation` (`LEGAL_REPRESENTATIVE`) | `/api/patients/{id}/representatives` | patient file | Représentant légal | Legal representative |

French avoids gendered past participles on chips (« Sur place », not « Arrivé(e) »). « courriel », never "email".

| Phase | Ships | Migration | Patient-facing change | Needs [PO] before switch-on |
|---|---|---|---|---|
| **1A Desk** | Arrivals screen, card capture by scanner or typing, find-or-create, walk-in, arrival and undo, fast arrival on return, reception "today" board, audit of appointment reads, relaxed patient form | V7 | Only: the visit link works until the end of the appointment day | Nothing blocks. Flagged: Q1 (reception and the NAM, [OW]), NAM for non-insured care ([PO], NAM stays optional) |
| **1B Pre-visit** | Identity step, attendance, contact confirmation or proposal, card expiry, notice and consent, questionnaire, second nudge, desk chips and one-click fixes, QR on the row, settings | V8 | New steps on `/q/{code}` **when the clinic switches `previsit_enabled` on** (default off) | Notice and consent wording (the step is hidden until the clinic enters a text and version); link recipient for 14–17 |
| **2 Account + portal v1** | Portal security chain, code sign-in, passkeys, self-enrolment (basic), desk invite and identity confirmation (verified), read-only file, messages, access journal, download (PDF + FHIR), document holds; optional self-arrival | V9 | `/portal/**` when `portal_enabled` is on (default off) | **Everything**: EFVP (art. 106), §16.3 |
| **3 Sharing** | Patient-granted delegation, desk-assisted grant, legal representatives, transition job, correction and access requests, visibility settings (notes) | V10 | Sharing pages when `delegation_enabled` is on (default off) | **Everything**: §22.2 |

Camera scanning is **not** in any phase of this spec: the research does not support writing a decoder before real cards of
both generations are tested (symbology and payload unpublished [S]). It is listed in §28 as a later option
(lazy self-hosted `zxing-wasm`, about 425 kB gz in its own chunk).

---

## 3. Cross-phase rules

### 3.1 NAM (RAMQ number) handling

1. **Normalisation**: `HealthNumbers.normalize` (upper-case, spaces and hyphens removed). Web: `normalizeRamq`. Nothing
   else is stripped; any other character makes the value invalid.
2. **Validation is structure only**: `HealthNumbers.isValid` = `^[A-Z]{4}\d{8}$`, month 01–12 or 51–62, day 01–31.
   Never a check-digit test (no public algorithm [V absence]); never call the last characters a check digit; never
   compare the four letters with the current name (birth surname [V]); never derive sex or gender from it.
3. **Soft cross-check**: `HealthNumbers.consistentWithBirthDate(normalized, dob)` is true when `YY == dob.year % 100`,
   `MM % 50 == dob.month` and `DD == dob.day`. A mismatch is the warning `CARD_BIRTH_DATE_MISMATCH`; it never rejects
   (an infant may be on a parent's card [V]).
4. **Encryption**: unchanged. `PhiCrypto.encrypt(normalized, patientId)` (AES-256-GCM, AAD `patient:{id}`) into
   `health_number_enc`; `HealthNumbers.mask` into `health_number_masked`. The row must exist before encryption: save,
   then encrypt, in one transaction.
5. **Lookup column (justification)**. `health_number_enc` uses a random IV, so equal numbers give different
   ciphertexts and "find the file for this card" would mean decrypting every row on every scan. A bare SHA-256 is not
   acceptable either: the NAM space is small (letters from a name, a birth date, two digits), so a stolen table could
   be reversed by enumeration. The column is therefore a **keyed** hash:
   `health_number_hash = lowercase hex( HMAC-SHA-256( indexKey, normalized ) )`, 64 characters, where
   `indexKey = HMAC-SHA-256( PHI key bytes, "aftercare/health-number-index/v1" )` is computed once in the `PhiCrypto`
   constructor. Indexed, **not unique**. Written in the same transaction as `health_number_enc`, cleared with it.
   Never returned by any endpoint, never logged. It leaks only equality (two rows with the same NAM), which is the
   feature. Rebuild: `UPDATE patients SET health_number_hash = NULL` and restart (the backfill runner refills it).
6. **Masking**: the masked value is returned only where it is today (`PatientMedicalDTO`, clinical roles) and by the
   audited reveal. **No new DTO carries `healthNumberMasked`** (D10). Phase 2 shows the patient their own masked NAM
   at `VERIFIED` level only.
7. **Never logged, never in a URL**: every request record that carries a NAM overrides `toString` (pattern of
   `HealthNumberRequest`); log lines carry the patient id only; NAM lookups are `POST` with the value in the body;
   `Cache-Control: no-store` on responses of search, quick create and health-card.
8. **Web**: the NAM lives in a component field only; never in the URL, `localStorage`, `sessionStorage`, the page
   title or the console. The box is cleared as soon as the request is sent; a NAM kept for a pending create is dropped
   after 2 minutes or on navigation. The patients page never writes a NAM-shaped term to `?q=`.
9. **Optional and purpose-bound**: the NAM is never a key, a login factor or a public identity check. A clinic may
   only *require* the card for publicly funded services (A-29 art. 9.0.0.1 [V]) and may not keep it (art. 9.1 [V]);
   recording it for other care is a necessity question (LRSSS art. 13) for the privacy officer.
10. **Nothing else from the card is stored**: no image, no camera frame, no raw barcode payload, no sequence number.
    Expiry is stored as year and month. The UI says « format correct » and « expire MM-AAAA », never « valide »
    (no access to the RAMQ eligibility service [S]).
11. **Scan**: a scan is assumed to yield the NAM only. If a scanner sends a longer payload, the client takes the first
    substring matching `[A-Z]{4}\d{8}` that passes `isValidRamq` and discards the rest in memory. No field parser.

### 3.2 Identity levels

| Level | Obtained by | Opens |
|---|---|---|
| L0 link | Possession of `/q/{code}` (today) | One questionnaire, appointment time and place, the message thread, attendance confirmation. Never names, contact values, NAM. |
| L1 link + birth date | L0 + date of birth in a POST body, 5 tries per appointment | Masked contact values; propose contact changes; own consent, language, channel; card expiry. |
| BASIC account | L1 + a code sent to the contact on file (adults), or a desk invite | Visits, pre-visit, own answers, messages, own details. |
| VERIFIED account | BASIC + staff identity confirmation in person | Medical summary, documents, access journal, download, sharing (phase 3). |
| Step-up | Passkey assertion or a fresh code (< 10 min) on a VERIFIED or BASIC session | Download, contact change, sign-in methods, creating a delegation. |
| Staff | Existing JWT + `staff_members` | Unchanged, plus `HEALTH_CARD_CAPTURE`. |

### 3.3 Audit actor conventions

| Actor | `actor_sub` | `actor_name` | `actor_role` (new) |
|---|---|---|---|
| Staff | JWT subject | staff display name | `ADMIN` / `PHYSICIAN` / `NURSE` / `RECEPTION` |
| Patient via link | `patient:link:{linkId}` | `Patient` | null |
| Patient via account | `patient:account:{accountId}` | `Patient` | null |
| Delegate via account | `delegate:account:{accountId}` | account display name | null |
| System | `system:contact-change`, `system:seed`, `system:hn-backfill`, `system:previsit-cleanup`, `system:delegation-transition` | null | null |

`detail` never carries a PHI value: field names, counts, modes, reasons from a closed list only.

### 3.4 Error body

Existing shape `{status, error, message, fieldErrors}`. New optional member **`details`** (object), serialised only when
present (`@JsonInclude(NON_NULL)` on the new record component), so every existing body is byte-for-byte unchanged.

New stable codes: `POSSIBLE_DUPLICATE` (409), `HEALTH_NUMBER_IN_USE` (409), `HEALTH_NUMBER_MISMATCH` (409) in 1A;
`IDENTITY_MISMATCH` (422), `PREVISIT_LOCKED` (423), `IDENTITY_REQUIRED` (403), `PREVISIT_DISABLED` (409) in 1B;
`CODE_INVALID` (422), `NOT_VERIFIED` (403), `STEP_UP_REQUIRED` (403), `SEE_RECEPTION` (409), `PORTAL_DISABLED` (404) in
phase 2; `SCOPE_DENIED` is **not** used (a missing scope answers 404).

Rule for counters that must survive a failure (identity tries, code tries): the service **returns a result object and
never throws** for the failure; the controller builds the error response. A thrown `ApiException` would roll the
counter back.

---

# PHASE 1A — Desk: arrivals and health-card capture

No new public surface. No new clinic setting. Typing works with no hardware; a USB 2D imager in keyboard mode with an
Enter suffix types into the same box.

## 4. Phase 1A — data model and migration V7

File: `R/db/migration/common/V7__arrivals_and_health_card.sql` (portable subset: runs on PostgreSQL and on H2 in
PostgreSQL mode). Exact contents:

```sql
-- patients: card lookup, card expiry, name keys, optimistic lock
ALTER TABLE patients ADD COLUMN health_number_hash VARCHAR(64);
CREATE INDEX idx_patients_health_number_hash ON patients (health_number_hash);
ALTER TABLE patients ADD COLUMN health_card_expiry_year INTEGER;
ALTER TABLE patients ADD COLUMN health_card_expiry_month INTEGER;
ALTER TABLE patients ADD CONSTRAINT patients_health_card_expiry_check CHECK (
    (health_card_expiry_year IS NULL AND health_card_expiry_month IS NULL)
 OR (health_card_expiry_year BETWEEN 2000 AND 2100 AND health_card_expiry_month BETWEEN 1 AND 12));
ALTER TABLE patients ADD COLUMN health_card_expiry_source VARCHAR(8);
ALTER TABLE patients ADD CONSTRAINT patients_health_card_expiry_source_check
    CHECK (health_card_expiry_source IN ('STAFF', 'PATIENT'));
ALTER TABLE patients ADD COLUMN health_card_seen_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE patients ADD COLUMN health_card_seen_by_sub VARCHAR(255);
ALTER TABLE patients ADD COLUMN first_name_key VARCHAR(255);
ALTER TABLE patients ADD COLUMN last_name_key VARCHAR(255);
CREATE INDEX idx_patients_name_key ON patients (last_name_key, first_name_key);
CREATE INDEX idx_patients_first_name_key ON patients (first_name_key);
CREATE INDEX idx_patients_dob ON patients (date_of_birth);
ALTER TABLE patients ADD COLUMN created_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE patients ADD COLUMN version BIGINT DEFAULT 0 NOT NULL;

-- appointments: arrival is a timestamp, not a status
ALTER TABLE appointments ADD COLUMN arrived_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE appointments ADD COLUMN arrival_source VARCHAR(8);
ALTER TABLE appointments ADD CONSTRAINT appointments_arrival_source_check
    CHECK (arrival_source IN ('DESK', 'LINK', 'PORTAL'));
ALTER TABLE appointments ADD COLUMN arrived_by_sub VARCHAR(255);
ALTER TABLE appointments ADD COLUMN arrived_by_name VARCHAR(255);
ALTER TABLE appointments ADD COLUMN walk_in BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE appointments ADD CONSTRAINT appointments_arrival_shape_check CHECK (
    (arrived_at IS NULL AND arrival_source IS NULL) OR (arrived_at IS NOT NULL AND arrival_source IS NOT NULL));

-- audit: role snapshot + new values
ALTER TABLE audit_events ADD COLUMN actor_role VARCHAR(20);
ALTER TABLE audit_events DROP CONSTRAINT IF EXISTS audit_events_action_check;
ALTER TABLE audit_events ADD CONSTRAINT audit_events_action_check CHECK (action IN (
    'PATIENT_FILE_VIEWED','PATIENT_UPDATED','PATIENT_DELETED',
    'HEALTH_NUMBER_SET','HEALTH_NUMBER_CLEARED','HEALTH_NUMBER_REVEALED',
    'MEDICAL_ITEM_ADDED','MEDICAL_ITEM_UPDATED','MEDICAL_ITEM_REMOVED',
    'CONTACT_ADDED','CONTACT_UPDATED','CONTACT_REMOVED',
    'CARE_TEAM_ASSIGNED','CARE_TEAM_UNASSIGNED',
    'NOTE_CREATED','NOTE_EDITED','NOTE_DELETED',
    'DOCUMENT_UPLOADED','DOCUMENT_DOWNLOADED','DOCUMENT_DELETED',
    'MESSAGE_SENT','MESSAGES_VIEWED','AUDIT_LOG_VIEWED',
    'STAFF_CREATED','STAFF_UPDATED','STAFF_DEACTIVATED','STAFF_REACTIVATED',
    'CLINIC_SETTINGS_UPDATED',
    'STAFF_ROLE_CHANGED','STAFF_BOOTSTRAPPED','ACCESS_DENIED',
    'CONTACT_PREFERENCES_UPDATED','NOTIFICATION_REQUESTED','NOTIFICATION_SETTINGS_UPDATED',
    'RETENTION_SETTINGS_UPDATED','RETENTION_DRY_RUN','RETENTION_PURGE',
    'PATIENT_CREATED','PATIENT_SEARCHED','HEALTH_CARD_UPDATED','DUPLICATE_OVERRIDDEN',
    'APPOINTMENT_VIEWED','APPOINTMENT_LIST_VIEWED','APPOINTMENT_ARRIVED','APPOINTMENT_ARRIVAL_UNDONE'));
ALTER TABLE audit_events DROP CONSTRAINT IF EXISTS audit_events_resource_type_check;
ALTER TABLE audit_events ADD CONSTRAINT audit_events_resource_type_check CHECK (resource_type IN (
    'PATIENT','HEALTH_NUMBER','ALLERGY','MEDICATION','PROCEDURE','DIAGNOSIS','EMERGENCY_CONTACT','CARE_TEAM',
    'NOTE','DOCUMENT','MESSAGE','AUDIT_LOG','STAFF','CLINIC_SETTINGS',
    'NOTIFICATION','RETENTION','ENDPOINT',
    'APPOINTMENT'));

-- timeline kinds
ALTER TABLE patient_activity DROP CONSTRAINT IF EXISTS patient_activity_kind_check;
ALTER TABLE patient_activity ADD CONSTRAINT patient_activity_kind_check CHECK (kind IN (
    'NOTE_ADDED','CHECK_IN_SUBMITTED','ALERT_CREATED','ALERT_ACKNOWLEDGED','ALERT_RESOLVED',
    'APPOINTMENT_CREATED','APPOINTMENT_RESCHEDULED','APPOINTMENT_STATUS_CHANGED','APPOINTMENT_INTAKE_SUBMITTED',
    'APPOINTMENT_DELETED','FOLLOW_UP_STARTED','FOLLOW_UP_CLOSED','DOCUMENT_UPLOADED','DOCUMENT_DELETED',
    'MESSAGE_FROM_PATIENT','MESSAGE_TO_PATIENT',
    'APPOINTMENT_ARRIVED','APPOINTMENT_ARRIVAL_UNDONE'));
```

Before writing the file, re-read the three existing CHECK lists in the baseline and V2 and keep every existing value
(the lists above were copied from `AuditAction`, `AuditResource` and `ActivityKind` on 2026-11-26).

Entity changes (`ddl-auto=validate`, so names and lengths must match):

| Entity | New fields |
|---|---|
| `Patient` | `@Column(length = 64) String healthNumberHash`; `Integer healthCardExpiryYear`; `Integer healthCardExpiryMonth`; `@Column(length = 8) String healthCardExpirySource`; `Instant healthCardSeenAt`; `@Column(length = 255) String healthCardSeenBySub`; `@Column(length = 255) String firstNameKey`; `@Column(length = 255) String lastNameKey`; `Instant createdAt`; `@Version @Column(nullable = false) Long version` (with `@Builder.Default private Long version = 0L` is **not** needed: leave null for new entities and let JPA set it) |
| `Appointment` | `Instant arrivedAt`; `@Enumerated(STRING) @Column(length = 8) ArrivalSource arrivalSource`; `@Column(length = 255) String arrivedBySub`; `@Column(length = 255) String arrivedByName`; `@Column(nullable = false) boolean walkIn` (`@Builder.Default = false`) |
| `AuditEvent` | `@Column(length = 20) String actorRole`; keep the existing 8-argument constructor and add a 9-argument one |
| `PatientMapper.patientDTOToEntity` | add `@Mapping(target = …, ignore = true)` for every new `Patient` field except `version` (also ignored: the service compares it by hand) |

New enums: `Enums/ArrivalSource { DESK, LINK, PORTAL }`, `Enums/CardStatus { NONE, UNKNOWN, OK, EXPIRING, EXPIRED }`.
Extended enums: `Permission` gets `HEALTH_CARD_CAPTURE` **directly after `HEALTH_NUMBER_REVEAL`** (declaration order is the
`/api/me` order); `AuditAction` and `AuditResource` get the values above; `ActivityKind` gets
`APPOINTMENT_ARRIVED(TimelineCategory.APPOINTMENT)` and `APPOINTMENT_ARRIVAL_UNDONE(TimelineCategory.APPOINTMENT)`.

Shared pure helpers (exact behaviour, all static, no Spring, no logging):

| Class | Member | Behaviour |
|---|---|---|
| `Services/PhiCrypto` | `String blindIndex(String normalized)` | §3.1.5. The derived key is a second `SecretKeySpec(…, "HmacSHA256")` built in the constructor. Throws `IllegalStateException("Index failed")` on any error, never the input. |
| `Services/HealthNumbers` | `List<LocalDate> birthDates(String normalized, LocalDate today)` | `YY`, `MM % 50`, `DD` from the digits; candidates `1900+YY` and `2000+YY`; keep those that are real dates and not after `today`; newest first. Empty list for an invalid number or an impossible date. |
| | `boolean consistentWithBirthDate(String normalized, LocalDate dob)` | §3.1.3; false when `dob` is null. |
| `Services/NameKeys` | `String of(String raw)` | null or blank → null. Replace `Œ/œ` → `OE`, `Æ/æ` → `AE`; `Normalizer.normalize(NFD)`; drop `\p{M}`; upper-case (`Locale.ROOT`); drop every character outside `[A-Z0-9]`. `"Jean-François"` → `JEANFRANCOIS`, `"O'Brien"` → `OBRIEN`, `"de la Tour"` → `DELATOUR`. Empty result → null. |
| | `List<String> tokens(String query)` | split on whitespace, comma, hyphen; `of` each; drop nulls. |
| `Services/HealthCards` | `CardStatus status(boolean numberOnFile, Integer year, Integer month, LocalDate today)` | no expiry: `numberOnFile ? UNKNOWN : NONE`. `last = YearMonth.of(year, month).atEndOfMonth()`; `last < today` → `EXPIRED`; `last <= today + 60 days` → `EXPIRING`; else `OK`. (Valid through month end is [S]; a card in its last month is `EXPIRING`, never `EXPIRED`.) |
| | `YearMonth parseExpiry(String s)` | accepts exactly `YYYY-MM`, year 2000–2100; otherwise `ApiException.validation("cardExpiry", "must be YYYY-MM")`. |
| | `String formatExpiry(Integer year, Integer month)` | `"2027-03"` or null. |
| `Services/DeskPatients` | `DeskPatientDTO toDto(Patient p, LocalDate today)` | builds the DTO of §5.1 without decrypting anything; `contactMissing = blank(email) && blank(phone)`. |

`AuditService` additions (same file, same conventions):

- every `append` also stores `actor_role`: the single `ROLE_*` authority of the current authentication with the prefix
  removed (`ROLE_RECEPTION` → `RECEPTION`), null when there is no authentication or no such authority (patient and
  system actors). Check the authority prefix in `StaffContextFilter` before writing this.
- `@Transactional(propagation = REQUIRES_NEW) void recordListView(Actor actor, Collection<Long> patientIds, String detail)`:
  writes one `APPOINTMENT_LIST_VIEWED` / `APPOINTMENT` row per patient id **that this actor has not been logged for today**
  (business day of the injected clock), all in this one transaction with `saveAll`. "Already logged" is answered by an
  in-memory LRU set (max 20 000 keys of `sub|patientId|date`, plain `LinkedHashMap` with access order, synchronised)
  and, on a miss, by one query: `select e.patientId from AuditEvent e where e.actorSub = :sub and e.action =
  APPOINTMENT_LIST_VIEWED and e.occurredAt >= :startOfDay and e.patientId in :ids`. Empty `patientIds` → no row.
  `resource_id` is null. Never call it once per row.
- `@Transactional(propagation = REQUIRES_NEW) void recordAccessBatch(Actor actor, AuditAction action, AuditResource resource, Collection<Long> patientIds, String detail)`:
  one row per patient id (or one row with a null patient when the collection is empty), one transaction. Used by search.

Backfill: `Services/jobs/HealthNumberIndexBackfill` — `ApplicationRunner`, all profiles, `@Order(3)` (after the local
seeder), guarded by `JobLockService.tryAcquire("health-number-index", Duration.ofMinutes(10))`, idempotent, pages of 200:

1. rows with `first_name_key IS NULL AND last_name_key IS NULL` and a non-blank name → set both keys;
2. rows with `health_number_enc IS NOT NULL AND health_number_hash IS NULL` → `decrypt`, `blindIndex`, save;
3. log **counts only** (`keys={}`, `indexed={}`, `sharedIndexGroups={}` = number of hash values held by more than one
   patient). Never a NAM, a name or an id list.

It must not run inside the request path and must not fail startup: a row that cannot be decrypted is counted
(`undecryptable={}`) and skipped. Tests construct it and call `run(null)` directly.

## 5. Phase 1A — API

All bodies are JSON. Dates are `YYYY-MM-DD`; local date-times are `yyyy-MM-dd'T'HH:mm:ss` in America/Toronto (same as
`AppointmentDTO.scheduledAt`); instants are ISO-8601 with `Z`. Card expiry is `"YYYY-MM"`. Every response below is sent
with `Cache-Control: no-store`. Staff paths are under `/api/patients…` and `/api/appointments…`, so the web
allow-list (`auth.config.ts`, 21 entries) and its spec **do not change**.

### 5.1 Shared shapes

```jsonc
// CardDTO
{ "onFile": true, "expiry": "2027-03", "status": "OK", "seenAt": "2026-11-26T14:02:11Z" }
//   onFile: a NAM is stored. expiry/seenAt may be null. status: NONE | UNKNOWN | OK | EXPIRING | EXPIRED (§4 HealthCards)

// DeskPatientDTO — the only patient shape on desk endpoints. Never a NAM, never the mask (D10).
{ "id": 12, "version": 3, "firstName": "Marie", "lastName": "Tremblay", "dateOfBirth": "1968-04-12",
  "card": { /* CardDTO */ }, "contactMissing": false }

// ArrivalRowDTO
{ "appointmentId": 77, "scheduledAt": "2026-11-26T10:00:00", "durationMinutes": 30,
  "type": "PRE_OP_CONSULT", "clinician": "Dr Bouchard", "location": "Salle 2",
  "status": "READY", "walkIn": false,
  "patient": { /* DeskPatientDTO */ },
  "questionnaire": "RECEIVED",            // RECEIVED | MISSING (SCHEDULED with no intake)
  "linkUsable": true,                     // AppointmentService.linkUsable
  "arrival": { "arrivedAt": "2026-11-26T14:52:03Z", "source": "DESK", "byName": "Marc Pelletier" },   // or null
  "desk": { "state": "CHECK", "reasons": ["CARD_EXPIRED"], "notices": ["CONSENT_UNKNOWN"] },
  "previsit": null,                       // filled from phase 1B (§12.1)
  "portal": null }                        // filled from phase 2 (§18.5)
```

`specialty`, intake answers, flag texts and `flagCount` are **never** in `ArrivalRowDTO`, for any role: it is a
reception view. `status` is the existing appointment status (reception already receives it today).

`desk` is computed by `DeskStateCalculator` so every screen agrees:

| `state` | When |
|---|---|
| `CLOSED` | status `CANCELLED`, `COMPLETED` or `NO_SHOW` |
| `ARRIVED` | open status and `arrived_at` set |
| `CHECK` | open status, not arrived, at least one **reason** |
| `GO` | open status, not arrived, no reason |

| Reason (flips to `CHECK`) | Condition (1A) |
|---|---|
| `CARD_EXPIRED` | `card.status == EXPIRED` |
| `QUESTIONNAIRE_MISSING` | status `SCHEDULED` and no intake |
| `CONTACT_MISSING` | no e-mail and no phone |
| `DOB_MISSING` | `date_of_birth` is null |

| Notice (information, never flips the state) | Condition (1A) |
|---|---|
| `CARD_NOT_ON_FILE` | `card.status == NONE` |
| `CARD_EXPIRY_UNKNOWN` | `card.status == UNKNOWN` |
| `CARD_EXPIRING` | `card.status == EXPIRING` |
| `CONSENT_UNKNOWN` | `contact_consent == UNKNOWN` and not `contactMissing` |

Reasons and notices are computed for `ARRIVED` rows too (the chips stay visible); they are empty for `CLOSED`.
`CARD_NOT_ON_FILE` is a notice, not a reason, on purpose: the NAM is optional (§3.1.9) and the product must not nag for
it. Clients must ignore values they do not know (later phases add some).

### 5.2 `POST /api/patients/search` — `PATIENT_READ`

Request, exactly one of the two forms:

```jsonc
{ "healthNumber": "TREM 6854 1212" }                       // needs HEALTH_CARD_CAPTURE, else 403 FORBIDDEN
{ "query": "trem mar", "dateOfBirth": "1968-04-12" }       // query and/or dateOfBirth
```

Response `200`:

```jsonc
{ "mode": "HEALTH_NUMBER",                 // HEALTH_NUMBER | NAME
  "matches":    [ { "patient": { /* DeskPatientDTO */ }, "matchedBy": "HEALTH_NUMBER",
                    "todayAppointments": [ { "appointmentId": 77, "scheduledAt": "2026-11-26T10:00:00",
                                             "type": "PRE_OP_CONSULT", "status": "READY", "arrived": false } ] } ],
  "candidates": [ /* same item shape, matchedBy = "CARD_BIRTH_DATE" */ ],
  "warnings":   [ "CARD_BIRTH_DATE_MISMATCH" ] }
```

Rules:

- `healthNumber`: normalise, validate (`400 VALIDATION_FAILED`, field `healthNumber`, message
  `must be a valid RAMQ number (4 letters, 8 digits)`), compute the index, `findByHealthNumberHash` (max 8, by id).
  `matchedBy = HEALTH_NUMBER`. If there is **no** match: `candidates` = patients with `health_number_enc IS NULL` whose
  `date_of_birth` is in `HealthNumbers.birthDates(…)`, max 5, those with an open appointment today first, then by id;
  otherwise `candidates` is empty. `warnings` contains `CARD_BIRTH_DATE_MISMATCH` when exactly one match exists and
  `consistentWithBirthDate` is false for it.
- `query`: `NameKeys.tokens`; fewer than 2 characters in total → `400`, field `query`, message
  `must be at least 2 characters`. A patient matches when **every** token is a prefix of `last_name_key` or
  `first_name_key`. Fetch with the first token (`lastNameKey like :t% or firstNameKey like :t%`, page of 200), filter
  the rest in memory. With `dateOfBirth` the date must be equal too. `dateOfBirth` alone → `findByDateOfBirth`.
  `matchedBy` = `NAME` or `DOB`. Max 8; order: open appointment today first, then `last_name_key`, `first_name_key`, id.
- Neither form, or both → `400`, field `query`, message `query, dateOfBirth or healthNumber is required`.
  (`{}` must answer 400: `AccessMatrixTests` sends it.)
- `todayAppointments`: the patient's appointments whose `scheduled_at` is on the current business day, open statuses
  only, by time.
- NAM lookups are limited to **120 per staff subject per hour** (`aftercare.desk.card-lookups-per-hour`, default 120,
  0 disables; in-memory `BucketMap`/`TokenBucket`, capacity 120, refill 2 per minute). Over the limit: `429
  RATE_LIMITED`, message `Too many card lookups; search by name`, header `Retry-After`. Name searches are not limited.
- Audit: after the read, `recordAccessBatch(actor, PATIENT_SEARCHED, PATIENT, ids of matches and candidates,
  "by=HEALTH_NUMBER; results=1")` (`by=NAME` or `by=DOB` otherwise). The query text is never stored.
- The request record overrides `toString` (`"PatientSearchRequest[***]"`).

### 5.3 `POST /api/patients/quick` — `PATIENT_WRITE` (+ `HEALTH_CARD_CAPTURE` when `healthNumber` is present, else 403)

```jsonc
// request
{ "firstName": "Zzz-Test", "lastName": "Arrivee", "dateOfBirth": "1985-02-27",        // all three required
  "phone": null, "email": null, "preferredLanguage": null,                             // optional
  "healthNumber": "ARRZ85522712", "cardExpiry": "2027-03",                              // optional
  "sharedCardReason": null,            // PARENT_CARD_CHILD_UNDER_1 | OTHER — only to override HEALTH_NUMBER_IN_USE
  "confirmNew": false }                // true to override POSSIBLE_DUPLICATE
// 201
{ "patient": { /* DeskPatientDTO */ }, "warnings": [ "CARD_BIRTH_DATE_MISMATCH" ] }
```

- Validation (`400 VALIDATION_FAILED`, all field errors at once): `firstName`, `lastName` non-blank, max 255;
  `dateOfBirth` required, in the past, not before 1900-01-01 (same messages as `PatientService.validateDateOfBirth`,
  plus `is required`); `phone` when present matches `Fields.PHONE`; `email` when present is an e-mail, max 255;
  `healthNumber` as in §5.2; `cardExpiry` via `HealthCards.parseExpiry`.
- Duplicate guard, before any write:
  1. same `first_name_key` + `last_name_key` + `date_of_birth` on an existing patient and `confirmNew` is not true →
     `409 POSSIBLE_DUPLICATE`, `details.candidates` = up to 5 items in the §5.2 `matches` shape (`matchedBy = "NAME"`);
  2. `healthNumber` present and its index is on an existing patient and `sharedCardReason` is null →
     `409 HEALTH_NUMBER_IN_USE`, `details.candidates` likewise (`matchedBy = "HEALTH_NUMBER"`).
  Both are returned by the controller as a response body, not thrown.
- Write, one transaction: save the patient (`contact_consent = UNKNOWN`; `preferred_channel = SMS` when there is a
  phone and no e-mail, else `EMAIL`; `created_at = now`; name keys) → then, if a NAM was sent, encrypt with the new id,
  mask, index, `health_card_seen_at = now`, `health_card_seen_by_sub`; expiry with source `STAFF`.
- Audit (`recordChange`): `PATIENT_CREATED` / `PATIENT`, detail `source=desk`; with a NAM also `HEALTH_NUMBER_SET` /
  `HEALTH_NUMBER`, detail `source=desk`; with an expiry `HEALTH_CARD_UPDATED`, detail `expiry`; an override writes
  `DUPLICATE_OVERRIDDEN` / `PATIENT`, detail `kind=NAME_DOB` or `kind=HEALTH_NUMBER; reason=PARENT_CARD_CHILD_UNDER_1`.
- `warnings`: `CARD_BIRTH_DATE_MISMATCH` when the NAM date does not fit the date of birth. Never a rejection.
- The request record overrides `toString`.

### 5.4 `PUT /api/patients/{id}/health-card` — `HEALTH_CARD_CAPTURE`

```jsonc
// request — at least one of healthNumber, cardExpiry, seen
{ "healthNumber": "ROYS85522712", "cardExpiry": "2027-03", "seen": true, "sharedCardReason": null }
// 200
{ "card": { /* CardDTO */ }, "warnings": [] }
```

Order of checks: body shape (`400`, field `healthNumber`, message `healthNumber, cardExpiry or seen is required` — so
`{}` answers 400 before the patient lookup) → field formats → patient (`404 NOT_FOUND`, `Patient not found` as the
existing `PatientNotFoundException`) → rules:

| Situation | Result |
|---|---|
| No NAM on file, `healthNumber` valid, index not on another file | set (enc, mask, index); `HEALTH_NUMBER_SET`, detail `source=desk` |
| Same index as on file | no change to the number |
| A different number is on file | `409 HEALTH_NUMBER_MISMATCH`, message `A different health number is on file`; **nothing** is changed (not the expiry either) |
| Index is on another patient, `sharedCardReason` null | `409 HEALTH_NUMBER_IN_USE` with `details.candidates`; nothing changed |
| Index is on another patient, `sharedCardReason` given | set; also `DUPLICATE_OVERRIDDEN`, detail `kind=HEALTH_NUMBER; reason=…` |
| `cardExpiry` present | set year, month, source `STAFF`; `HEALTH_CARD_UPDATED`, detail `expiry` (only when it changed) |
| `seen` true, or `healthNumber` present and accepted | `health_card_seen_at = now`, `health_card_seen_by_sub = actor` (no audit row of its own) |

An expiry in the past is accepted (it is a fact; the status becomes `EXPIRED`). Reception can never replace or clear a
number: that stays `PUT` / `DELETE /api/patients/{id}/health-number` (`CLINICAL_WRITE`), which from now on also
maintain the index; `DELETE` additionally clears expiry, source and seen fields. `warnings` as in §5.3.

### 5.5 `GET /api/appointments/arrivals?date=YYYY-MM-DD` — `APPOINTMENT_READ`

`date` defaults to the current business day; exactly one day. Response `200`:

```jsonc
{ "date": "2026-11-26", "today": true, "serverTime": "2026-11-26T09:41:07",
  "counts": { "expected": 5, "toCheck": 2, "arrived": 3, "walkIns": 1, "closed": 2 },
  "rows": [ /* ArrivalRowDTO, by scheduledAt then appointmentId */ ] }
```

`expected` = `GO` + `CHECK`; `toCheck` = `CHECK`; `walkIns` = rows with `walkIn` (any state). One query for the day's
appointments (existing `findByScheduledAtGreaterThanEqualAndScheduledAtLessThan`), one for intakes
(`findByAppointmentIdIn`); patients come with the appointments (add a fetch join or `@EntityGraph` so the list does
not issue one query per row). Audit after the read: `audit.recordListView(actor, patient ids, "list=arrivals")`.
Bad `date` → `400` (existing type-mismatch handler).

### 5.6 `POST /api/appointments/{id}/arrival` — `APPOINTMENT_WRITE`

No body (a body is ignored). `200` with the `ArrivalRowDTO`.

- `404 NOT_FOUND` (`Appointment not found`).
- `409 INVALID_STATE`, message `Appointment is closed` when the status is not open; message
  `Arrival can only be recorded on the appointment day` when the business date of `scheduled_at` is not today.
- Already arrived → `200`, nothing rewritten, no audit row (idempotent; two desks may press at once — use
  `findByIdForUpdate`).
- Otherwise: `arrived_at = now`, `arrival_source = DESK`, `arrived_by_sub`, `arrived_by_name`
  (`actors.nameForSub`), `updated_at = now`. The status is **not** touched.
- `recordChange`: `APPOINTMENT_ARRIVED` / `APPOINTMENT`, resource id = appointment id, detail `source=DESK`.
- Timeline: `ActivityKind.APPOINTMENT_ARRIVED`, staff actor, summary `Arrived at reception` /
  `Arrivée à l'accueil` (new `ActivityTexts.appointmentArrived()`).

### 5.7 `DELETE /api/appointments/{id}/arrival` — `APPOINTMENT_WRITE`

`200` with the `ArrivalRowDTO`. Not arrived → `200` unchanged. `404` as above. `409 INVALID_STATE` when the status is
not open or the appointment is not today. Clears the four arrival columns. `recordChange`
`APPOINTMENT_ARRIVAL_UNDONE`; timeline `APPOINTMENT_ARRIVAL_UNDONE`, `Arrival undone` / `Arrivée annulée`. A card
captured on the way is not undone.

### 5.8 `POST /api/appointments/walk-in` — `APPOINTMENT_WRITE`

```jsonc
// request
{ "patientId": 12, "type": "GENERAL_CONSULT", "specialty": "ORTHOPEDIC_SURGERY", "clinician": null, "durationMinutes": 30 }
// 201 → ArrivalRowDTO
```

`patientId`, `type`, `specialty` required (`400 VALIDATION_FAILED`); `durationMinutes` optional, 5–480, default 30;
`clinician` max 255. `404 NOT_FOUND` for an unknown patient; `409 NO_ACTIVE_QUESTIONNAIRE` as in `create`.
Creates the appointment with `scheduled_at = now` truncated to the minute, status `SCHEDULED`, `walk_in = true`,
`arrived_at = now`, `arrival_source = DESK`, issues the access link (`accessLinkService.issueForAppointment`), and
does **not** call `triggers.appointmentCreated` (the patient is standing there). It is a separate service method;
`AppointmentService.create` keeps its "must be in the future" rule. Timeline: `APPOINTMENT_CREATED` with
`Walk-in · <type>` / `Sans rendez-vous · <type>`, then `APPOINTMENT_ARRIVED`. Audit: `APPOINTMENT_ARRIVED`,
detail `source=DESK; walk-in`.

A mistaken walk-in is removed with the existing `DELETE /api/appointments/{id}` (allowed while `SCHEDULED` with no
intake); the web toast uses it for undo.

### 5.9 Changes to existing endpoints

| Endpoint | Change |
|---|---|
| `POST /api/patients/register` | `PatientDTO`: only `firstName` and `lastName` stay `@NotBlank`; `email` keeps `@Email @Size(max = 255)`; `phone`, `gender` keep `@Size`; `address` is optional and `Address.city/state/zip` lose `@NotBlank` (keep or add `@Size(max = 255)`). Blank strings are stored as null. New optional query parameter `confirmNew=true`. Same `409 POSSIBLE_DUPLICATE` rule as §5.3 point 1 (it only fires when a date of birth is sent). Sets name keys and `created_at`; `preferred_channel` as §5.3. Writes `PATIENT_CREATED`, detail `source=form` (creation is unaudited today). |
| `PUT /api/patients/{id}` | Same relaxed validation. `PatientDTO.version` (new, `Long`): when sent and different from the stored version → `409 CONFLICT`, message `Patient was changed by someone else`; when absent, no check (old clients). Maintains name keys. Consent-reset and `cancelPending` logic unchanged. |
| `GET /api/patients`, `GET /api/patients/{id}` | `PatientDTO` gains `version`. Nothing about the card. |
| `PUT`, `DELETE /api/patients/{id}/health-number` | maintain / clear the index (§5.4). |
| `GET /api/patients/{id}/medical` | `PatientMedicalDTO` gains `cardExpiry` (`"YYYY-MM"`), `cardStatus`, `cardSeenAt` (appended). |
| `GET /api/appointments`, `GET /api/patients/{id}/appointments` | `AppointmentDTO` gains, **appended at the end of the record**: `Instant arrivedAt`, `ArrivalSource arrivalSource`, `boolean walkIn`. After the read: `audit.recordListView(actor, patient ids, "list=schedule")`. |
| `GET /api/appointments/{id}` | same three fields; after the read `audit.recordAccess(actor, APPOINTMENT_VIEWED, patientId, APPOINTMENT, id, redacted ? "intake=redacted" : "intake")`. |
| `GET /api/appointments/metrics` | `AppointmentMetricsDTO` gains, appended: `int arrived` (open or completed appointments with `arrived_at`), `int walkIns`. Existing counters and `completionRate` keep their meaning. No audit (aggregate). |
| `POST /api/appointments/{id}/access-code` | allowed while the status is `SCHEDULED` **and the link window is open** (§below), was "before `scheduledAt`". |
| Link lifetime | `AppointmentService.linkUsable(Appointment a, Instant now, ZoneId zone)` replaces the two-argument method: open status **and** `now` is before the start of the day after the business date of `scheduled_at`. The four callers pass `clock.getZone()`: `AccessLinkService` (line ~129), `MessageService` (~176), `NotificationDispatcher` (~268), `NotificationService` (~110). Intake submission keeps its own rule (only from `SCHEDULED`, once). |

Error handling plumbing: `ApiError` gets a fifth component `@JsonInclude(JsonInclude.Include.NON_NULL) Map<String, Object>
details`; `ApiException` gets an optional `details` and a factory `conflict(String error, String message, Map<String,
Object> details)`; `GlobalExceptionHandler` passes it through. Every existing call site compiles unchanged (keep the
four-argument constructor on `ApiError` as an explicit secondary constructor).

## 6. Phase 1A — policy, audit, state machines

### 6.1 Permission and `AccessPolicy` rows

`HEALTH_CARD_CAPTURE` → ADMIN (automatic), PHYSICIAN, NURSE, **RECEPTION** in `RolePermissions`. Update the three lists
in `T/security/MeControllerTests` (`ALL` and `CLINICAL`: after `HEALTH_NUMBER_REVEAL`; `RECEPTION`: after
`PATIENT_WRITE`, because the lists follow enum declaration order — check against the test before editing).

Rows, same row at the same index in `AccessPolicy.RULES` and `T/security/AccessMatrix.ROWS` (`ALL` for every row):

| # | Method | Pattern | Permission | Insert directly after |
|---|---|---|---|---|
| 1 | POST | `/api/patients/search` | `PATIENT_READ` | `POST /api/patients/register` |
| 2 | POST | `/api/patients/quick` | `PATIENT_WRITE` | row 1 |
| 3 | PUT | `/api/patients/*/health-card` | `HEALTH_CARD_CAPTURE` | `POST /api/patients/*/health-number/reveal` |
| 4 | POST | `/api/appointments/walk-in` | `APPOINTMENT_WRITE` | `POST /api/appointments` |
| 5 | GET | `/api/appointments/arrivals` | `APPOINTMENT_READ` | `GET /api/appointments/metrics` (so it is **before** `GET /api/appointments/*`) |
| 6 | POST | `/api/appointments/*/arrival` | `APPOINTMENT_WRITE` | `POST /api/appointments/*/send-link` |
| 7 | DELETE | `/api/appointments/*/arrival` | `APPOINTMENT_WRITE` | row 6 |

`AccessMatrixTests` sends `{}` to each path with `*` → `999999`; the handlers must answer, for an allowed role:
rows 1, 2, 3, 4 → 400; row 5 → 200; rows 6, 7 → 404. `AccessPolicyCoverageTests` fails until every row has a handler:
it is the phase gate, expected red between the contract package and the last handler package.

Unchanged on purpose: `PUT`/`DELETE …/health-number` (`CLINICAL_WRITE`), `…/reveal` (`HEALTH_NUMBER_REVEAL`).

### 6.2 Audit events

| Event | Resource | Written | Detail |
|---|---|---|---|
| `PATIENT_SEARCHED` | `PATIENT` | after each search, one row per returned patient, one batch | `by=HEALTH_NUMBER; results=2` |
| `PATIENT_CREATED` | `PATIENT` | quick create, register | `source=desk` / `source=form` |
| `HEALTH_NUMBER_SET` (existing) | `HEALTH_NUMBER` | card attached | `source=desk` (existing clinical path: detail stays null) |
| `HEALTH_CARD_UPDATED` | `HEALTH_NUMBER` | expiry changed | `expiry` |
| `DUPLICATE_OVERRIDDEN` | `PATIENT` | override of either 409 | `kind=…; reason=…` |
| `APPOINTMENT_LIST_VIEWED` | `APPOINTMENT` | arrivals list, schedule list, patient's appointment list; per patient, once per actor per business day | `list=arrivals` / `list=schedule` |
| `APPOINTMENT_VIEWED` | `APPOINTMENT` | appointment detail | `intake` / `intake=redacted` |
| `APPOINTMENT_ARRIVED`, `APPOINTMENT_ARRIVAL_UNDONE` | `APPOINTMENT` | in the write transaction | `source=DESK` (+ `; walk-in`) |

`recordChange` for writes (same transaction), `recordAccess*` from the controller after the read returned.
`T/controller/ConnectionPoolTests` gets a case proving the list audit works with a pool of one.

### 6.3 State machines

**Arrival** (per appointment, independent of `status`):

```
not arrived ──POST arrival (open status, today)──▶ arrived(DESK)
arrived ──DELETE arrival (open status, today)──▶ not arrived
(walk-in) created already arrived(DESK); undo = DELETE /api/appointments/{id} while SCHEDULED with no intake
any ──status → CANCELLED | COMPLETED | NO_SHOW──▶ closed (arrival columns are kept as history)
```

**Card on a patient file**:

```
NONE ──desk: PUT health-card {healthNumber}──▶ UNKNOWN ──{cardExpiry}──▶ OK | EXPIRING | EXPIRED (by date)
NONE ──{cardExpiry} only──▶ OK | EXPIRING | EXPIRED with onFile=false
on file ──same number scanned──▶ unchanged, seen_at refreshed
on file ──different number at the desk──▶ 409 HEALTH_NUMBER_MISMATCH (clinician: PUT health-number replaces; index follows)
on file ──clinician: DELETE health-number──▶ NONE (expiry, source, seen cleared)
```

**Desk state** of a row: §5.1 table (derived, never stored).

## 7. Phase 1A — frontend

### 7.1 Route, module, navigation

- `W/components/appointments/appointments-pages.module.ts`: add, **before** the `:id` route,
  `{ path: 'arrivals', loadChildren: () => import('../front-desk/front-desk.module').then(m => m.FrontDeskModule) }`.
- `W/components/front-desk/front-desk.module.ts`: route `''` → `ArrivalsComponent`, `canActivate: [permissionGuard]`,
  `data: { title: 'page.arrivals', permission: 'APPOINTMENT_READ', parent: { label: 'page.appointments', link: '/appointments' } }`;
  constructor calls `i18n.register('frontDesk', { en: FRONT_DESK_EN, fr: FRONT_DESK_FR })`; imports `SharedModule`,
  `MenusModule`, standalone `SendLinkComponent`.
- Entry points: a third item in the Day / Week `.pill-group` of `appointments.component.html`
  (`<a id="view-arrivals" class="pill-group__item" routerLink="/appointments/arrivals">{{ 'appts.view.arrivals' | t }}</a>`,
  shown with `*appCan="'APPOINTMENT_READ'"`); a `.card__link` "Arrivées du jour" on the dashboard appointments card
  (`#apptCard`). No new top-bar item; the landing page does not change (§29 Q5).
- The Arrivals page shows the same pill group with "Arrivées" pressed, so Day / Week / Arrivals read as three views of
  one page.

### 7.2 Layout (v2, unchanged vocabulary)

`.page` → `.hero` (title « Arrivées », sub-line with the date and « mis à jour à 9 h 42 ») → `.kpis` (four `.kpi`:
Attendus · À vérifier · Sur place · Sans rendez-vous) → `.toolbar` (the box `.search-pill.fd-box`, the pill group,
`.toolbar__spacer`, button « Nouveau patient », button « Raccourcis ») → one `.card.card--list` with three groups:
**Attendus** (`GO` and `CHECK`, by time), **Sur place** (`ARRIVED`, latest arrival first), **Terminés** (`CLOSED`,
collapsed `<details>` like the day board). Rows reuse `article.row.row--expand.arow`. New classes are prefixed
`.fd-` and live in the new file `S/front-desk.css` (with their glass rule **and** the `@supports not
(backdrop-filter)` fallback in the same file). No coloured left border; chips through `shared/status.ts`
(glyph + word); `var(--accent-grad)` for the primary button; no hard-coded brand hex.

Row content: time (`tzDate`), `app-avatar`, name (link to the patient file), date of birth, appointment type
(`enumLabel`), clinician; chips: desk chip (`deskChip`), then reasons (`reasonChip`), then at most two notices and a
`.count-pill` "+n"; right side: primary button « Marquer l'arrivée » (`.btn.btn--primary`, `*appCan="'APPOINTMENT_WRITE'"`)
or, when arrived, « Sur place depuis 9 h 21 » and a `.btn.btn--ghost` « Annuler l'arrivée ». Expanding a row
(`row--expand`) shows the fix panel (§7.5).

### 7.3 The box and the keyboard

One input `#arrival-box`: `type="text"`, `autocomplete="off"`, `autocapitalize="characters"`, `spellcheck="false"`,
`inputmode="text"`, never bound to the URL, never stored. **Focus is always in the box**: on load, after every
action, after a drawer closes, and when a key is pressed while focus is on `body`. Rows are never focus stops for the
keyboard flow; the highlighted row has class `is-active` and `aria-current="true"`, and a `p.sr-only[aria-live=polite]`
line announces the highlight (« Sélection : Marie Tremblay, 10 h, prêt »).

| Key | Action |
|---|---|
| typing | filters today's rows locally (accent-insensitive via `normalizeText`, every token a prefix of first or last name; a date typed as `AAAA-MM-JJ` matches the date of birth). No request. First match is highlighted. |
| `↑` `↓` | move the highlight across visible rows and result rows |
| `Enter` | primary action of the highlighted row (table below). With a NAM-shaped value: card lookup. |
| `Shift+Enter` | open the highlighted patient's file |
| `Esc` | close the open panel or drawer; otherwise clear the box and any pending card |
| `Ctrl+Z` / `⌘Z` | undo, **only while the undo toast is visible** |

There are **no single-letter shortcuts**: a scan or a name can start with any letter. The « Raccourcis » button opens a
small popover (`.menu-pop`) listing the table above.

| Highlighted item | Enter does |
|---|---|
| Expected row (today) | arrive (§7.4) |
| Row already on place | nothing; announces « Déjà sur place » |
| Search result with an appointment today | moves the highlight to that row (second Enter arrives) |
| Search result without an appointment today | opens the walk-in form for that patient |
| « Nouveau patient » (always the last result; the only one when nothing matched) | opens the quick-patient drawer |

When the local filter leaves no row, Enter sends `POST /patients/search` with `{query}` (or `{dateOfBirth}`), and the
results appear under the heading « Autres dossiers » above the « Nouveau patient » item.

Scanner: the scanner types into the box and sends Enter. `scan-input.ts` (pure, with spec) exposes
`extractNam(raw: string): string | null` (§3.1.11) and `isBurst(timestamps: number[]): boolean` (average gap under
35 ms over at least 12 characters), used only to label the audit-free UI hint « Carte lue » vs « Numéro saisi ».
When the box value passes `isValidRamq` (after `extractNam`), Enter: (1) copies the value to an in-memory
`pendingCard = { nam, at }`, (2) clears the box at once and shows « Carte lue ✓ » in its place, (3) calls search with
`{healthNumber}`. `pendingCard` is dropped after 2 minutes, on `Esc`, on navigation and after it was used.
Users without `HEALTH_CARD_CAPTURE` get the inline text « Recherche par carte non permise pour votre rôle » and no
request.

### 7.4 Flows (what the client calls)

| Situation | Calls, in order | Result on screen |
|---|---|---|
| Name typed, row highlighted, Enter | `POST /appointments/{id}/arrival` | row moves to « Sur place »; toast « Arrivée de Marie T. notée · Annuler (Ctrl+Z) » for 6 s; box cleared and focused |
| Card scanned, one match with an open appointment today | search → highlight; Enter → `POST …/arrival`; then, without blocking, `PUT /patients/{id}/health-card {healthNumber, seen:true}` | as above; « Carte reconnue » |
| Card scanned, no match, candidates | search → list « Carte inconnue. Est-ce l'un de ces dossiers ? »; Enter on one → `PUT …/health-card {healthNumber}` → if it has an appointment today `POST …/arrival`, else walk-in form | « Carte ajoutée au dossier » + arrival toast |
| Card scanned, no match, no candidate | message « Aucun dossier avec cette carte. Tapez le nom, ou créez le dossier. »; typing a name filters; Enter on a row whose `card.onFile` is false → `PUT …/health-card` then arrival | same |
| …the chosen file already has another number | `PUT …/health-card` → `409 HEALTH_NUMBER_MISMATCH` → **no arrival call** | banner « Ce dossier contient déjà un autre numéro. Vérifiez le patient ou demandez au personnel clinique. » |
| Arrival done with a card in hand and `card.status` is `UNKNOWN`, `NONE` or `EXPIRED` | focus moves to the toast's field « Expiration (MM-AAAA) »; Enter on empty = skip; a value → `PUT …/health-card {cardExpiry}` | chip updates; focus back to the box |
| New patient | drawer (§7.6) → `POST /patients/quick` → walk-in form opens for the new patient | |
| Walk-in | inline form on the result row: two selects (type, specialty) pre-filled from `localStorage['aftercare.fd.walkIn']` (`{type, specialty}`, not PHI; wrapped in try/catch), Enter → `POST /appointments/walk-in` | row appears in « Sur place » with the tag « Sans rendez-vous »; toast with undo (`DELETE /appointments/{id}`) |
| Undo arrival | `DELETE /appointments/{id}/arrival` | row returns to « Attendus »; toast « Arrivée annulée » |

`parseCardExpiry(text)` (in `shared/ramq.util.ts`) accepts `MMAA`, `MM-AA`, `MM/AA`, `MM-AAAA`, `MM/AAAA`, `AAAA-MM`
and returns `"YYYY-MM"` or null (two-digit years are 20YY).

Polling: `ArrivalService.list()` every 20 s while `document.visibilityState === 'visible'`, paused while a request of
the page is in flight or a drawer is open, and once after each action. The highlight follows the appointment id, so a
row that moves groups never changes what Enter will do. A failed poll keeps the last list and shows « Liste non
actualisée depuis 9 h 42 » (`.banner.banner--warning`), never an empty list.

### 7.5 Fix panel of a row (expanded)

| Chip | Panel content | Uses |
|---|---|---|
| `QUESTIONNAIRE_MISSING` | « Envoyer le lien » and, when `linkUsable` and status `SCHEDULED`, « Nouveau lien » that shows the copy field | existing `app-send-link kind="appointment"`, existing `POST /appointments/{id}/access-code` + `app-access-link` |
| `CONTACT_MISSING` | link « Compléter le dossier » to `/patients/{id}?edit=1` (the existing edit drawer) | — |
| `CARD_EXPIRED`, `CARD_EXPIRING`, `CARD_EXPIRY_UNKNOWN`, `CARD_NOT_ON_FILE` | « expire MM-AAAA » (or « aucune date »); inline field « Expiration (MM-AAAA) » for holders of `HEALTH_CARD_CAPTURE`; for `CARD_NOT_ON_FILE` the hint « Lisez ou tapez la carte dans la zone de recherche, puis choisissez ce dossier » | `PUT …/health-card {cardExpiry}` |
| `CONSENT_UNKNOWN` | « Accepte-t-il les messages de la clinique ? » Oui / Non | existing `PUT /patients/{id}/contact-preferences` (send the current channel and language back unchanged) |
| `DOB_MISSING` | link to the edit drawer | — |

Reception never keys questionnaire answers and still cannot see them. No guidance text about fees is shown in 1A
(it arrives with the settings of 1B, §11).

### 7.6 Quick-patient drawer (`app-quick-patient`)

Existing `.drawer*` classes; Escape, Tab trap and focus return come from a new `FdDrawerDirective`
(`W/components/front-desk/fd-drawer.directive.ts`; the two old drawers are not migrated in this phase).

Fields: Prénom*, Nom* (pre-filled from the box text: last token → `lastName` when two tokens were typed), Date de
naissance* (one text input, placeholder `AAAA-MM-JJ`, digits auto-hyphenated, also accepts `JJ/MM/AAAA`; pre-filled
from `pendingCard` **only when `birthDates` gives exactly one date**, with the helper line « Date lue sur la carte —
vérifiez »). Under « Plus » (collapsed): Téléphone, Courriel, Langue, Expiration de la carte. Card line: with a
`pendingCard`, « Carte lue ✓ » and a « Retirer » link (the number itself is not displayed); without one, an optional
`.mono` field « Numéro d'assurance maladie » (`maxlength=14`, `autocomplete="off"`) for holders of
`HEALTH_CARD_CAPTURE`. Sex or gender is never derived from the NAM and not asked here.

Enter submits. `409 POSSIBLE_DUPLICATE` / `HEALTH_NUMBER_IN_USE`: the candidates (name, date of birth, today's
appointment) appear at the top of the drawer; the focused primary button is « Utiliser ce dossier » (closes the drawer
and highlights that patient or opens the walk-in form); the secondary button « Créer quand même » re-sends with
`confirmNew: true`, or — for `HEALTH_NUMBER_IN_USE` — after choosing one of « Enfant de moins d'un an sur la carte
d'un parent » / « Autre raison » (`sharedCardReason`). Field errors come from `ApiErrorsService.fieldTexts()`.

### 7.7 States

| State | Display |
|---|---|
| Loading | four `.skeleton--kpi`, five `.skeleton--row` |
| No appointment today | `.card.empty`: « Aucun rendez-vous aujourd'hui » + « Lisez une carte ou tapez un nom pour accueillir un patient sans rendez-vous. » |
| Filter with no local row | « Aucun rendez-vous aujourd'hui pour « trem ». Entrée : chercher dans tous les dossiers. » |
| Search with no result | only the « Nouveau patient » item, highlighted |
| List error (first load) | `.banner.banner--error` + « Réessayer » |
| Action error | `.banner.banner--error[role=alert]` with `ApiErrorsService.text(err, 'appts.error.arrive')`; the list reloads on 409 |
| `429` on card lookup | inline under the box: « Trop de recherches par carte. Continuez avec le nom. » |
| Date other than today (`?date=`) | read-only list, no arrive buttons, banner « Les arrivées se notent le jour même. » |
| Offline / request failed | the box keeps its text; Enter retries (arrival is idempotent) |

### 7.8 390 px

KPIs wrap 2 × 2; the box is full width and sticks under the top bar; the pill group scrolls horizontally inside the
toolbar; each row becomes two lines (time + name; chips) with the primary button full width below (44 px high); the
keyboard popover button is hidden (`.hide-sm`); the drawer is full screen; the toast is full width above the bottom
safe area. Nothing overflows horizontally.

### 7.9 Other existing screens (small, additive)

| Screen | Change |
|---|---|
| Day board `appointments.component.html` `#card` | for rows of **today** with an open status: « Marquer l'arrivée » (`.btn.btn--secondary.btn--sm`, id pattern `arrive-{id}`) in the `review`, `ready` and default branches, wrapped in `*appCan="'APPOINTMENT_WRITE'"`; when `arrivedAt` is set the row shows the chip « Sur place » and the row menu offers « Annuler l'arrivée ». No `window.confirm`. |
| `appointment-board.ts` | within each open group, arrived rows sort first; no new group. |
| `app-appointment-badge` | appends `arrivalChip(a)` when `arrivedAt` is set (a second small chip; `appointmentChip()` is untouched). |
| Appointment detail | `#arrive-appt` / `#undo-arrival` in `.btn-row.actions` (today, open status); arrival facts in the `dl.kv` (« Sur place depuis », « Noté par », source via `enum.arrivalSource.*`). |
| Dashboard `#apptCard` | arrived chip on rows; `.card__link` to `/appointments/arrivals`. |
| Patients page create drawer | `isFormValid()` requires first and last name only; on `409 POSSIBLE_DUPLICATE` shows the candidates with « Utiliser ce dossier » (navigates to the file) and « Créer quand même » (`?confirmNew=true`); gender select gains an empty option. |
| Patients page search | a term that passes `isValidRamq` is not written to `?q=` and shows the hint `patients.search.cardHint`. |
| Patient edit drawer | same relaxed validation; sends `version`; on `409 CONFLICT` reloads the patient and shows `pf.edit.conflict`. |
| Medical tab | next to the masked NAM: « expire MM-AAAA » with `cardChip`, and « Carte vue le … »; clinicians may edit the expiry (same `PUT …/health-card`). |

### 7.10 Shared web contract (owned by package P1A-FE-0; other packages code against these signatures)

`W/models/arrival.model.ts`:

```ts
export type CardStatus = 'NONE' | 'UNKNOWN' | 'OK' | 'EXPIRING' | 'EXPIRED';
export interface Card { onFile: boolean; expiry: string | null; status: CardStatus; seenAt: string | null }
export interface DeskPatient { id: number; version: number; firstName: string; lastName: string;
  dateOfBirth: string | null; card: Card; contactMissing: boolean }
export type DeskState = 'GO' | 'CHECK' | 'ARRIVED' | 'CLOSED';
export type ArrivalSource = 'DESK' | 'LINK' | 'PORTAL';
export interface ArrivalInfo { arrivedAt: string; source: ArrivalSource; byName: string | null }
export interface ArrivalRow { appointmentId: number; scheduledAt: string; durationMinutes: number; type: AppointmentType;
  clinician: string | null; location: string | null; status: AppointmentStatus; walkIn: boolean; patient: DeskPatient;
  questionnaire: 'RECEIVED' | 'MISSING'; linkUsable: boolean; arrival: ArrivalInfo | null;
  desk: { state: DeskState; reasons: string[]; notices: string[] };
  previsit: PrevisitSummary | null; portal: PortalSummary | null }       // both `unknown`-typed placeholders in 1A
export interface Arrivals { date: string; today: boolean; serverTime: string;
  counts: { expected: number; toCheck: number; arrived: number; walkIns: number; closed: number }; rows: ArrivalRow[] }
export interface TodayAppointment { appointmentId: number; scheduledAt: string; type: AppointmentType;
  status: AppointmentStatus; arrived: boolean }
export interface PatientMatch { patient: DeskPatient; matchedBy: 'HEALTH_NUMBER' | 'NAME' | 'DOB' | 'CARD_BIRTH_DATE';
  todayAppointments: TodayAppointment[] }
export interface PatientSearchResult { mode: 'HEALTH_NUMBER' | 'NAME'; matches: PatientMatch[]; candidates: PatientMatch[]; warnings: string[] }
export interface QuickPatientRequest { firstName: string; lastName: string; dateOfBirth: string; phone?: string | null;
  email?: string | null; preferredLanguage?: 'FR' | 'EN' | null; healthNumber?: string | null; cardExpiry?: string | null;
  sharedCardReason?: 'PARENT_CARD_CHILD_UNDER_1' | 'OTHER' | null; confirmNew?: boolean }
export interface HealthCardRequest { healthNumber?: string; cardExpiry?: string; seen?: boolean;
  sharedCardReason?: 'PARENT_CARD_CHILD_UNDER_1' | 'OTHER' | null }
export interface WalkInRequest { patientId: number; type: AppointmentType; specialty: Specialty; clinician?: string | null; durationMinutes?: number }
```

`W/models/appointment.model.ts`: `Appointment` gains `arrivedAt: string | null; arrivalSource: ArrivalSource | null;
walkIn: boolean`. `W/models/api-error.model.ts`: the error type gains `details?: { candidates?: PatientMatch[];
attemptsLeft?: number }`. `W/models/me.model.ts`: `Permission` gains `'HEALTH_CARD_CAPTURE'`.

Services (`providedIn: 'root'`, base `environment.apiUrl`, each with a spec using `expectOne`, method, body, `http.verify()`):

| File | Methods |
|---|---|
| `W/Services/Arrival.service.ts` (`ArrivalService`) | `list(date?: string): Observable<Arrivals>` (GET `/appointments/arrivals`), `arrive(id): Observable<ArrivalRow>` (POST `/appointments/{id}/arrival`, body `{}`), `undo(id): Observable<ArrivalRow>` (DELETE), `walkIn(body: WalkInRequest): Observable<ArrivalRow>` (POST `/appointments/walk-in`) |
| `W/Services/PatientDesk.service.ts` (`PatientDeskService`) | `search(body: { healthNumber: string } \| { query?: string; dateOfBirth?: string }): Observable<PatientSearchResult>`, `quickCreate(body: QuickPatientRequest): Observable<{ patient: DeskPatient; warnings: string[] }>`, `setHealthCard(patientId, body: HealthCardRequest): Observable<{ card: Card; warnings: string[] }>` |

`W/shared/status.ts` new builders (all return `ChipSpec`, keys in core):

| Builder | Mapping |
|---|---|
| `deskChip(state: DeskState)` | `GO` → good `chip.desk.GO`; `CHECK` → warning `chip.desk.CHECK`; `ARRIVED` → good `chip.desk.ARRIVED`; `CLOSED` → neutral `chip.desk.CLOSED` |
| `cardChip(card: Card)` | `OK` good; `EXPIRING` warning; `EXPIRED` critical; `UNKNOWN` info; `NONE` neutral — keys `chip.card.<STATUS>` |
| `reasonChip(code: string): ChipSpec \| null` | `CARD_EXPIRED` critical; `QUESTIONNAIRE_MISSING`, `CONTACT_MISSING`, `DOB_MISSING`, `CONTACT_CHANGE_PENDING` warning; notices `CARD_EXPIRING` warning, `CARD_NOT_ON_FILE` neutral, the others info; unknown code → `null` (not rendered). Keys `chip.reason.<CODE>` |
| `arrivalChip(a: { arrivedAt: string \| null })` | good `chip.desk.ARRIVED`, or `null` |

`W/shared/ramq.util.ts` additions: `extractNam(raw)`, `birthDatesFromRamq(nam, todayIso): string[]` (same rule as
`HealthNumbers.birthDates`), `parseCardExpiry(text)`, `formatCardExpiry("2027-03") → "03-2027"`. Each with spec cases.

`W/shared/icon/icon.component.ts`: add `'id-card' | 'user-plus' | 'undo'` to `IconName` and three inline SVG cases
(24 × 24, stroke style of the existing set).

Core dictionary keys (`W/i18n/dict/core.en.ts` / `core.fr.ts`; French uses U+00A0 before `:`):

| Key | en-CA | fr-CA |
|---|---|---|
| `page.arrivals` | Arrivals | Arrivées |
| `appts.view.arrivals` | Arrivals | Arrivées |
| `appts.arrive` | Mark arrived | Marquer l'arrivée |
| `appts.undoArrival` | Undo arrival | Annuler l'arrivée |
| `appts.arrivedSince` | Here since {time} | Sur place depuis {time} |
| `appts.arrivedBy` | Recorded by | Noté par |
| `appts.walkInTag` | Walk-in | Sans rendez-vous |
| `appts.live.arrived` | Arrival of {name} recorded | Arrivée de {name} notée |
| `appts.live.arrivalUndone` | Arrival of {name} undone | Arrivée de {name} annulée |
| `appts.error.arrive` | The arrival could not be saved. | L'arrivée n'a pas pu être enregistrée. |
| `dashboard.appts.arrivalsLink` | Today's arrivals | Arrivées du jour |
| `chip.desk.GO` | Ready | Prêt |
| `chip.desk.CHECK` | To check | À vérifier |
| `chip.desk.ARRIVED` | Here | Sur place |
| `chip.desk.CLOSED` | Closed | Terminé |
| `chip.card.NONE` | No card on file | Pas de carte au dossier |
| `chip.card.UNKNOWN` | Card on file, no expiry date | Carte au dossier, sans date d'expiration |
| `chip.card.OK` | Card on file | Carte au dossier |
| `chip.card.EXPIRING` | Card expires soon | Carte bientôt expirée |
| `chip.card.EXPIRED` | Card expired | Carte expirée |
| `chip.reason.CARD_EXPIRED` | Card expired | Carte expirée |
| `chip.reason.QUESTIONNAIRE_MISSING` | Questionnaire missing | Questionnaire manquant |
| `chip.reason.CONTACT_MISSING` | No contact details | Aucun moyen de contact |
| `chip.reason.DOB_MISSING` | Date of birth missing | Date de naissance manquante |
| `chip.reason.CARD_NOT_ON_FILE` | No card on file | Pas de carte au dossier |
| `chip.reason.CARD_EXPIRY_UNKNOWN` | Card expiry unknown | Expiration de la carte inconnue |
| `chip.reason.CARD_EXPIRING` | Card expires soon | Carte bientôt expirée |
| `chip.reason.CONSENT_UNKNOWN` | Consent not answered | Consentement sans réponse |
| `error.code.POSSIBLE_DUPLICATE` | A similar file already exists. | Un dossier semblable existe déjà. |
| `error.code.HEALTH_NUMBER_IN_USE` | This card is already on another file. | Cette carte figure déjà dans un autre dossier. |
| `error.code.HEALTH_NUMBER_MISMATCH` | This file already has a different number. Check the patient or ask clinical staff. | Ce dossier contient déjà un autre numéro. Vérifiez le patient ou demandez au personnel clinique. |
| `error.field.cardExpiry` | Enter the expiry as MM-YYYY. | Entrez l'expiration au format MM-AAAA. |
| `enum.arrivalSource.DESK` | At the desk | À l'accueil |
| `enum.arrivalSource.LINK` | By the patient (link) | Par le patient (lien) |
| `enum.arrivalSource.PORTAL` | By the patient (My file) | Par le patient (Mon dossier) |
| `patients.duplicate.title` | Possible duplicate | Doublon possible |
| `patients.duplicate.use` | Use this file | Utiliser ce dossier |
| `patients.duplicate.createAnyway` | Create anyway | Créer quand même |
| `patients.search.cardHint` | To search by card, use the Arrivals screen. | Pour chercher par carte, utilisez l'écran Arrivées. |

Also: `ERROR_CODE_KEYS` gets the three codes; `FIELD_MESSAGE_KEYS` gets `'cardExpiry|must be YYYY-MM'` →
`error.field.cardExpiry`; `EnumGroup` / `ENUM_VALUES` get `arrivalSource`. If a French and an English value end up
identical, change the wording rather than adding to `SAME_IN_BOTH`.

New lazy i18n scope **`frontDesk`** (files `W/i18n/dict/front-desk.en.ts`, `front-desk.fr.ts`, constants
`FRONT_DESK_EN` / `FRONT_DESK_FR`, type `FrontDeskKey`), wired in the six places: `i18n.types.ts` (`TKey`, `Scope`),
`i18n.service.ts` (`preload` signature and loop, the pseudo loop in `setScope`), `testing/i18n-testing.module.ts`,
`i18n/dictionaries.spec.ts` (`PAIRS` and the name condition), `scripts/i18n-check.mjs` (`scopeOf`, and `fileScope`
for `components/front-desk/`). Key namespaces inside the scope: `fd.hero.*`, `fd.kpi.*`, `fd.box.*`, `fd.group.*`,
`fd.row.*`, `fd.fix.*`, `fd.card.*`, `fd.quick.*`, `fd.duplicate.*`, `fd.walkIn.*`, `fd.toast.*`, `fd.keys.*`,
`fd.empty.*`, `fd.error.*`; 1B adds `fd.previsit.*`, `fd.change.*`, `fd.qr.*`; phase 2 adds `fd.portal.*`.
`patientFile` scope additions: `pf.medical.cardExpiry`, `pf.medical.cardSeen`, `pf.edit.conflict`.

Specs every new page must join: `i18n/i18n.pseudo.spec.ts`, `i18n/fr-ui.spec.ts`, `testing/role-matrix.spec.ts`
(the grid gets `HEALTH_CARD_CAPTURE` for all four roles; per-button visibility is asserted in each package's own
component specs), `testing/page-harness.ts` `respond()` for `GET /appointments/arrivals`,
`testing/fixtures.ts` (`ROLE_PERMISSIONS`, `arrivalRow(over)`, `arrivals(over)`, `deskPatient(over)`,
`appointment()` with the three new fields). `auth.config.spec.ts` is unchanged.

Budget: the initial bundle must stay under 650 kB (633.58 kB recorded). Eager additions are three icons, about forty
core strings, four chip builders and a small CSS file; everything else is in the lazy chunk. Run `npm run build` and
report the number.

## 8. Phase 1A — seed data (`LocalDataSeeder`, only on an empty database)

Add to `seedPatients()` three **open appointments today** (the three existing ones today are all closed):

| Patient | Type / specialty | Time today | Final status | Intake | Purpose |
|---|---|---|---|---|---|
| Marie Tremblay | `PRE_OP_CONSULT` / `VISCERAL_SURGERY` | 10:00 | `READY` | `benignConsult("Consultation de contrôle", false)` | `GO` row, card on file |
| Jean Gagnon | `GENERAL_CONSULT` / `ORTHOPEDIC_SURGERY` | 14:30 | `SCHEDULED` | none | `CHECK` (questionnaire missing, card expired) |
| Sophie Roy | `PRE_OP_CONSULT` / `ORTHOPEDIC_SURGERY` | 16:00 | `SCHEDULED` | none | no card on file → attach by scan |

Add to `seedFileData()`: Marie's card expiry = the month 24 months after today (source `STAFF`); Jean's = the month
before today (expired). Sophie keeps no NAM and no expiry. The seeder sets no hash and no name keys: the backfill
runner (`@Order(3)`) fills them at the same startup. `LocalProfileTests`: appointments 7 → 10; add assertions that
after the backfill both seeded NAMs have a hash and all three patients have name keys. A local database needs a reset
to show the new rows (documented reset: drop and recreate `aftercare`).

Test card for the scripts: Sophie Roy, born 1985-02-27 → a NAM of the right shape is `ROYS85522712`
(month 52 = February + 50). Obviously-named test patient for creation: « Zzz-Test Arrivee », born 1990-01-15,
NAM `ARRZ90011599`.

## 9. Phase 1A — work packages

Two contract packages go first (each is small); then three backend and three web packages run **at the same time**.
A package edits only the files it owns. "Create" = new file.

### P1A-BE-0 — backend contract (first)

Owns:
- create `R/db/migration/common/V7__arrivals_and_health_card.sql`
- create `M/Enums/ArrivalSource.java`, `M/Enums/CardStatus.java`; edit `M/Enums/Permission.java`, `AuditAction.java`,
  `AuditResource.java`, `ActivityKind.java`
- edit `M/config/security/RolePermissions.java`, `M/config/security/AccessPolicy.java` (the seven rows of §6.1)
- edit `M/Models/Patient.java`, `M/Models/Appointment.java`, `M/Models/AuditEvent.java`, `M/Mappers/PatientMapper.java`
- edit `M/Exceptions/ApiError.java`, `ApiException.java`, `GlobalExceptionHandler.java` (`details`)
- edit `M/Services/PhiCrypto.java` (`blindIndex`), `M/Services/HealthNumbers.java`, `M/Services/AuditService.java`
- create `M/Services/NameKeys.java`, `HealthCards.java`, `DeskPatients.java`
- create `M/Models/Dto/CardDTO.java`, `DeskPatientDTO.java`, `ArrivalRowDTO.java`, `ArrivalsDTO.java`,
  `PatientMatchDTO.java` (the shapes of §5.1–5.2, as records)
- edit `T/security/AccessMatrix.java`, `T/security/MeControllerTests.java`, `T/migration/MigrationTests.java`
  (rename the test to `v1ToV7AreAppliedSuccessfully`, list to `"7"`, add `HEALTH_CARD_UPDATED` etc. to the constraint
  loop), `T/Services/PhiCryptoTests.java`, `T/Services/HealthNumbersTests.java`
- create `T/Services/NameKeysTests.java`, `T/Services/HealthCardsTests.java`, `T/controller/AuditBatchTests.java`

Acceptance:
- `mvn test` green except `AccessPolicyCoverageTests` (rows without handlers — expected until BE-A and BE-B land).
- `blindIndex` is deterministic, 64 lowercase hex characters, differs from `SHA-256(normalized)`, differs between two
  PHI keys, and its input never appears in an exception message.
- `birthDates("TREM68541212", 2026-11-26)` = `[1968-04-12]`; a `YY` of `20` gives two dates, newest first.
- `HealthCards.status`: last day of the expiry month is `EXPIRING`, the day after is `EXPIRED`.
- `recordListView` called twice for the same actor, patients and day writes the rows once; with a pool of one it does
  not deadlock; `actor_role` is `RECEPTION` for a reception call and null for a `patient:link:*` actor.
- Existing error bodies are unchanged (no `details` member when it is null).

### P1A-BE-A — patients and card (after BE-0; parallel with BE-B, BE-C)

Owns:
- create `M/controller/PatientDeskController.java` (§5.2–5.4)
- create `M/Services/PatientSearchService.java`, `PatientDeskService.java`, `HealthCardService.java`,
  `M/Services/jobs/HealthNumberIndexBackfill.java`, `M/config/DeskProperties.java`
- create `M/Models/Dto/PatientSearchRequest.java`, `PatientSearchResponse.java`, `QuickPatientRequest.java`,
  `QuickPatientResponse.java`, `HealthCardRequest.java`, `HealthCardResponse.java`
- edit `M/Services/PatientService.java`, `M/Services/PatientFileService.java`, `M/Models/PatientDTO.java`,
  `M/Models/Address.java`, `M/Models/Dto/PatientMedicalDTO.java`, `M/controller/UserController.java`,
  `M/Repositories/PatientRepository.java`, `M/config/PropertiesConfig.java`, `R/application.yml`
  (`aftercare.desk.card-lookups-per-hour: 120`)
- create `T/controller/PatientSearchTests.java`, `QuickPatientTests.java`, `HealthCardTests.java`,
  `DeskRedactionTests.java`, `T/Services/HealthNumberIndexBackfillTests.java`
- edit `T/PatientControllerTests.java`, `T/controller/PatientFileControllerTests.java`,
  `T/Services/notifications/RecipientsTests.java`

Depends on: BE-0. Shares nothing with BE-B.

Acceptance:
- Search by a seeded NAM returns that patient with `matchedBy = HEALTH_NUMBER`; an unknown, well-formed NAM returns
  `matches: []` with the same response shape; candidates are only files **without** a NAM whose date of birth is the
  card's date; at most 8 and 5.
- No response of these three endpoints contains the strings `healthNumber`, `healthNumberMasked`, the NAM or its
  mask (assert on the raw JSON), for every role (`DeskRedactionTests`).
- RECEPTION: search by NAM 200; `PUT health-card` on an empty file 200; on a file with another number 409 and the
  stored ciphertext is unchanged; `POST …/reveal` still 403; `PUT …/health-number` still 403.
- A role without `HEALTH_CARD_CAPTURE` cannot exist today, so the 403 branch is unit-tested on the service with a
  mocked security context.
- `quick`: three fields create a patient; with a NAM the row has `health_number_enc` decryptable with AAD
  `patient:{newId}`, a hash equal to `blindIndex`, and `health_card_seen_at`; a failure after the insert rolls the
  patient back; same name + date of birth → 409 with candidates, `confirmNew` → 201 and one `DUPLICATE_OVERRIDDEN`.
- Audit: one `PATIENT_SEARCHED` row per result; the detail never contains the query; `auditRows` of a created patient
  contain `PATIENT_CREATED`.
- `PUT …/health-number` (clinical) updates the hash; `DELETE` nulls hash, expiry, source and seen.
- `register` accepts a body with only first and last name; `invalidEmailReturnsBadRequest` still passes;
  `missingAddressReturnsBadRequest` becomes `missingAddressIsAccepted`; a patient with no e-mail yields
  `NO_RECIPIENT` for the e-mail channel.
- `PUT /api/patients/{id}` with a stale `version` → 409 `CONFLICT`; without `version` → 200.
- The 121st NAM lookup within the hour answers 429 with `Retry-After`; a name search still works.
- Backfill: idempotent (second run changes nothing), fills keys and hashes, logs counts only (capture the log in the
  test and assert it contains no seeded NAM and no patient name).
- Test data is obviously named (« Zzz-Test … ») and the report says what was created.

### P1A-BE-B — arrivals (after BE-0; parallel with BE-A, BE-C)

Owns:
- create `M/controller/ArrivalController.java` (§5.5–5.8), `M/Services/ArrivalService.java`,
  `M/Services/DeskStateCalculator.java`, `M/Models/Dto/WalkInRequest.java`
- edit `M/Services/AppointmentService.java` (`linkUsable`, `toDto`, `metrics`, `regenerateCode`),
  `M/controller/AppointmentController.java` (audit calls), `M/Models/Dto/AppointmentDTO.java`,
  `M/Models/Dto/AppointmentMetricsDTO.java`, `M/Repositories/AppointmentRepository.java`,
  `M/Services/ActivityTexts.java`, `M/Services/AccessLinkService.java`, `M/Services/MessageService.java`,
  `M/Services/notifications/NotificationDispatcher.java`, `M/Services/notifications/NotificationService.java`
- create `T/controller/ArrivalTests.java`, `ArrivalRedactionTests.java`, `AppointmentAuditTests.java`
- edit `T/controller/AppointmentControllerTests.java`, `T/controller/ConnectionPoolTests.java`,
  `T/Services/AccessLinkServiceTests.java`, `T/Services/ActivityTextsTests.java`,
  `T/controller/ActivityFrenchTextsTests.java`, and any notification test that pins "link dies at the start time"

Depends on: BE-0 (entities, `DeskPatients`, `HealthCards`, `AuditService.recordListView`).

Acceptance:
- Arrive: 200, `arrived_at` set, status unchanged, one audit row, one timeline row; second call 200 with no new rows;
  closed status 409; an appointment tomorrow 409; unknown id 404.
- Undo: clears the columns; a second undo is 200 with no new rows.
- Walk-in: 201, `walk_in = true`, arrived, an access link exists and is usable, **no** outbox row was created
  (`notification_outbox` count unchanged), `create` still rejects a past `scheduledAt`.
- `GET arrivals`: rows ordered by time; `counts` add up; the JSON contains no `specialty`, `flagCount`, `intake` or
  NAM for any role (`ArrivalRedactionTests`); desk state and reasons follow §5.1 for: ready + card OK → `GO`;
  scheduled without intake → `CHECK [QUESTIONNAIRE_MISSING]`; expired card → `CARD_EXPIRED`; cancelled → `CLOSED`.
- The arrivals list for 20 appointments runs a bounded number of SQL statements (no N+1; assert with Hibernate
  statistics or a statement counter).
- Audit: the first `GET arrivals` of an actor writes one `APPOINTMENT_LIST_VIEWED` per patient; the next ten polls
  write none; `GET /api/appointments/{id}` writes `APPOINTMENT_VIEWED`; a 404 writes nothing.
- Link lifetime: usable at `scheduledAt + 1 h` on the same business day; unusable at 00:00 the next day; a cancelled
  appointment's link is unusable at once; `AccessLinkServiceTests` updated; the dispatcher still refuses to send for a
  closed appointment.
- `AppointmentDTO` JSON has `arrivedAt`, `arrivalSource`, `walkIn`; metrics has `arrived`, `walkIns`; existing
  metrics assertions unchanged.

### P1A-BE-C — seed and docs (after BE-0; parallel)

Owns: edit `M/config/LocalDataSeeder.java`, `T/config/LocalProfileTests.java`, `aftercare-api/README.md` (migration
list up to V7, the new endpoints, the scanner setup note: keyboard mode, Enter suffix, test with Caps Lock on).
Needs from BE-A only that the backfill runner exists for the two new `LocalProfileTests` assertions; write them last.

Acceptance: §8; re-running the seeder is still a no-op; `LocalProfileTests` green; all `AppointmentStatus` values
still seeded.

### P1A-FE-0 — web contract (first)

Owns:
- create `W/models/arrival.model.ts`; edit `W/models/appointment.model.ts`, `W/models/me.model.ts`,
  `W/models/api-error.model.ts`
- create `W/Services/Arrival.service.ts` (+ spec), `W/Services/PatientDesk.service.ts` (+ spec)
- edit `W/shared/status.ts`, `W/shared/ramq.util.ts` (+ spec), `W/shared/icon/icon.component.ts`
- edit `W/i18n/dict/core.en.ts`, `core.fr.ts`, `W/i18n/api-errors.ts`, `W/i18n/enum-key.ts`, `W/i18n/enum-values.ts`,
  `W/i18n/i18n.types.ts`, `W/i18n/i18n.service.ts`, `W/i18n/dictionaries.spec.ts`,
  `W/testing/i18n-testing.module.ts`, `fe-aftercare-web/scripts/i18n-check.mjs`
- create `W/i18n/dict/front-desk.en.ts`, `front-desk.fr.ts` with the single key `fd.hero.title`
  (« Arrivals » / « Arrivées du jour »); **from then on these two files belong to P1A-FE-A**
- edit `W/testing/fixtures.ts`, `W/testing/role-matrix.spec.ts` (grid only), `W/testing/page-harness.ts`
- create `S/front-desk.css` (empty, with the header comment) and add `@import './styles/front-desk.css';` as the last
  line of `fe-aftercare-web/src/styles.css`; **the CSS file then belongs to P1A-FE-A**

Acceptance: `npm run build` under budget; `npm run i18n:check` 0 findings; unit tests green; every key of the §7.10
table exists in both languages; `reasonChip('SOMETHING_NEW')` returns null.

### P1A-FE-A — Arrivals module (parallel)

Owns:
- everything under `W/components/front-desk/` (create): `front-desk.module.ts`, `arrivals/arrivals.component.{ts,html,spec.ts}`,
  `arrival-box/arrival-box.component.{ts,html,spec.ts}`, `arrival-row/arrival-row.component.{ts,html,spec.ts}`,
  `quick-patient/quick-patient.component.{ts,html,spec.ts}`, `walk-in/walk-in.component.{ts,html,spec.ts}`,
  `undo-toast/undo-toast.component.{ts,html,spec.ts}`, `fd-drawer.directive.ts` (+ spec), `scan-input.ts` (+ spec),
  `desk-search.ts` (+ spec: parse the box text into `{healthNumber}` / `{query, dateOfBirth}`, local row filter)
- `W/i18n/dict/front-desk.en.ts`, `front-desk.fr.ts` (after FE-0), `S/front-desk.css` (after FE-0)
- its entries in `W/i18n/i18n.pseudo.spec.ts` and `W/i18n/fr-ui.spec.ts` (**append one `describe` block each; no
  other package edits these two files in 1A**)

Depends on: §7.10 signatures only. Until P1A-FE-B adds the route, test the page through its spec and by temporarily
navigating in the harness; do not edit the routing file.

Acceptance:
- Typing three letters filters rows without a request; Enter arrives the highlighted row with one `POST`; the toast
  shows for 6 s; `Ctrl+Z` calls `DELETE`; focus is back in the box after each of these.
- A NAM-shaped value: the box is emptied before the request leaves; the NAM never appears in `location`,
  `localStorage`, `sessionStorage`, `document.title` or `console` (spec with spies); `pendingCard` is null after
  2 minutes (fake timers).
- `409 HEALTH_NUMBER_MISMATCH` on attach → no arrival request is sent.
- Quick patient: three fields + Enter sends the §5.3 body; `409` shows candidates with « Utiliser ce dossier »
  focused; « Créer quand même » re-sends with `confirmNew: true`.
- Polling stops when the tab is hidden and when the component is destroyed; a poll that changes a row's group keeps
  the highlight on the same appointment id.
- Every string comes from the dictionaries (pseudo-locale spec passes); French rendering spec passes; status is
  glyph + word; no coloured left border; all targets ≥ 44 px; screenshots at 1440 × 900 and 390 × 844 in both
  languages show no horizontal scroll.
- For RECEPTION, NURSE, PHYSICIAN and ADMIN the arrive button, the box and « Nouveau patient » are visible.

### P1A-FE-B — existing appointment screens (parallel)

Owns: `W/components/appointments/appointments-pages.module.ts` (the `arrivals` route), `appointments.component.{ts,html,spec.ts}`,
`appointment-board.ts` (+ spec), `W/components/appointment-detail/**`, `W/components/dashboard/dashboard.component.{ts,html,spec.ts}`,
`W/shared/appointment-badge/**`. Button visibility per role is tested in this package's own component specs with
`providePermissions(role)`; `W/testing/role-matrix.spec.ts` belongs to FE-0 alone. Uses `ArrivalService` from FE-0.

Acceptance: §7.9 rows 1–5; the `arrivals` route is declared before `:id` (a spec navigates to
`/appointments/arrivals` and does not load the detail module); arrive from the day board updates the row without a
full reload; no `window.confirm` is added; the button is hidden without `APPOINTMENT_WRITE` (role matrix);
`appointmentChip()` is unchanged.

### P1A-FE-C — patient screens (parallel)

Owns: `W/components/patients/**`, `W/components/patient-file/patient-edit/**`,
`W/components/patient-file/patient-medical/**`, `W/Services/Patient.service.ts` (+ spec; `addPatient(p, confirmNew?)`),
`W/Services/PatientFile.service.ts` (+ spec), `W/models/patient.model.ts` (`version`),
`W/models/medical.model.ts` (`cardExpiry`, `cardStatus`, `cardSeenAt` on the medical model),
`W/i18n/dict/patient-file.en.ts`, `patient-file.fr.ts`.

Acceptance: §7.9 rows 6–9; a patient can be created with first and last name only; a NAM-shaped search term is not
written to `?q=`; the edit drawer survives a 409 by reloading; the Medical tab shows « expire 03-2027 » with the
right chip.

### Integration gate for 1A (lead)

`mvn test` fully green including `AccessPolicyCoverageTests`; `npm run build` (budget), `npm run i18n:check`
(0 findings), unit tests; database reset; the script of §10 as RECEPTION in French and in English at 1440 × 900 and
390 × 844; check that the API log of the whole script contains no NAM (`grep -E '[A-Z]{4}[0-9]{8}'` on the log).

## 10. Phase 1A — end-to-end test script

Setup: reset the local database, start the API (`local` profile) and the web app; dev identity
`{role:'RECEPTION'}`. Seeded today: Marie 10:00 (`GO`), Jean 14:30 (`CHECK`), Sophie 16:00 (`CHECK`).

| # | As RECEPTION | Expected |
|---|---|---|
| 1 | Open Appointments, click the pill « Arrivées » | URL `/appointments/arrivals`; focus in the box; KPIs Attendus 3 · À vérifier 2 · Sur place 0 · Sans rendez-vous 0; three rows under « Attendus »; three closed rows collapsed |
| 2 | Type `trem` | only Marie's row is visible and highlighted; no network request |
| 3 | Press Enter | row moves to « Sur place » with the time; toast with « Annuler »; box empty and focused; KPI Sur place 1 |
| 4 | Press Ctrl+Z within 6 s | row back under « Attendus »; then repeat steps 2–3 |
| 5 | Type `TREM68541212`, Enter (or scan a test barcode of that value) | the box empties at once and shows « Carte lue ✓ »; Marie's row is highlighted with « Carte reconnue » and « Déjà sur place » |
| 6 | Type `ROYS85522712`, Enter | « Carte inconnue. Est-ce l'un de ces dossiers ? » lists Sophie Roy (born 1985-02-27) |
| 7 | Enter | card attached, Sophie marked on place; focus is in « Expiration (MM-AAAA) » |
| 8 | Type `0327`, Enter | chip « Carte au dossier »; focus back in the box |
| 9 | Type `gagn`, Enter | Jean on place; his chips still show « Carte expirée » and « Questionnaire manquant »; nothing blocked the arrival |
| 10 | Expand Jean's row, click « Nouveau lien » | the copy field with the link appears; opening it in a private window shows the questionnaire even though 14:30 may have passed |
| 11 | Type `ARRZ90011599`, Enter | « Aucun dossier avec cette carte » and the item « Nouveau patient » highlighted |
| 12 | Enter; type `Zzz-Test`, `Arrivee`; the date shows 1990-01-15 with « Date lue sur la carte — vérifiez »; Enter | patient created; the walk-in form opens |
| 13 | Choose type and specialty, Enter | new row under « Sur place » with « Sans rendez-vous »; KPI Sans rendez-vous 1 |
| 14 | Open « Nouveau patient » again, enter the same name and date, Enter | « Doublon possible » with the existing file and « Utiliser ce dossier » focused |
| 15 | Open Patients, type `TREM68541212` in the search | the URL has no `q=`; the hint about the Arrivals screen is shown |
| 16 | Open the day board | Marie, Jean, Sophie show the chip « Sur place »; rows of tomorrow have no arrive button |
| 17 | Switch dev identity to ADMIN, open Marie's file → access log | entries: list viewed (once), patient searched, appointment arrived, each with « Dev Reception » |
| 18 | As RECEPTION, call `POST /api/patients/{id}/health-number/reveal` with the dev token | 403 |
| 19 | Repeat steps 1–3 at 390 × 844 | no horizontal scroll; the button is full width |

What the patient sees in 1A: nothing new, except that the link of step 10 still works after the appointment time
until midnight. The test patient « Zzz-Test Arrivee » stays in the local database; say so in the report.

---

# PHASE 1B — Pre-visit (« Préparer ma visite »)

Ships after 1A (it fills `ArrivalRowDTO.previsit` and adds chips). The whole feature is behind the clinic switch
`previsit_enabled`, **default off**: with the switch off, `/q/{code}` behaves exactly as today. The notice-and-consent
step is shown only once the clinic has entered a notice text and version (the wording is the privacy officer's).

## 11. Phase 1B — data model and migration V8

File: `R/db/migration/common/V8__previsit.sql`:

```sql
CREATE TABLE appointment_previsits (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    appointment_id BIGINT NOT NULL,                      -- no FK; deleted with the appointment by the service
    started_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    attendance_confirmed_at TIMESTAMP(6) WITH TIME ZONE,
    completed_by_helper BOOLEAN DEFAULT FALSE NOT NULL,
    identity_failures INTEGER DEFAULT 0 NOT NULL,
    identity_locked_at TIMESTAMP(6) WITH TIME ZONE,
    identity_passed_at TIMESTAMP(6) WITH TIME ZONE,
    session_hash VARCHAR(64),
    session_expires_at TIMESTAMP(6) WITH TIME ZONE,
    contact_done_at TIMESTAMP(6) WITH TIME ZONE,
    contact_changed BOOLEAN DEFAULT FALSE NOT NULL,
    card_done_at TIMESTAMP(6) WITH TIME ZONE,
    consent_done_at TIMESTAMP(6) WITH TIME ZONE,
    notice_version VARCHAR(20),
    completed_at TIMESTAMP(6) WITH TIME ZONE,
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    version BIGINT DEFAULT 0 NOT NULL,
    CONSTRAINT uk_previsits_appointment UNIQUE (appointment_id)
);

CREATE TABLE patient_change_requests (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    patient_id BIGINT NOT NULL,
    appointment_id BIGINT NOT NULL,
    field VARCHAR(8) NOT NULL,
    new_value VARCHAR(255),                              -- set to NULL as soon as the request is no longer PENDING
    status VARCHAR(10) NOT NULL,
    submitted_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    submitted_by VARCHAR(255) NOT NULL,                  -- patient:link:{linkId}
    decided_at TIMESTAMP(6) WITH TIME ZONE,
    decided_by_sub VARCHAR(255),
    decided_by_name VARCHAR(255),
    CONSTRAINT patient_change_requests_field_check CHECK (field IN ('EMAIL', 'PHONE')),
    CONSTRAINT patient_change_requests_status_check CHECK (status IN ('PENDING', 'APPLIED', 'REJECTED', 'REPLACED', 'EXPIRED')),
    CONSTRAINT patient_change_requests_value_check CHECK (status = 'PENDING' OR new_value IS NULL)
);
CREATE INDEX idx_change_requests_patient_status ON patient_change_requests (patient_id, status);
CREATE INDEX idx_change_requests_appointment ON patient_change_requests (appointment_id);

ALTER TABLE patients ADD COLUMN demographics_confirmed_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE patients ADD COLUMN notice_version VARCHAR(20);
ALTER TABLE patients ADD COLUMN notice_ack_at TIMESTAMP(6) WITH TIME ZONE;

ALTER TABLE clinic_settings ADD COLUMN previsit_enabled BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE clinic_settings ADD COLUMN previsit_nudge_hours INTEGER;
ALTER TABLE clinic_settings ADD COLUMN privacy_notice_version VARCHAR(20);
ALTER TABLE clinic_settings ADD COLUMN privacy_notice_fr VARCHAR(4000);
ALTER TABLE clinic_settings ADD COLUMN privacy_notice_en VARCHAR(4000);
ALTER TABLE clinic_settings ADD COLUMN card_guidance_fr VARCHAR(500);
ALTER TABLE clinic_settings ADD COLUMN card_guidance_en VARCHAR(500);
ALTER TABLE clinic_settings ADD COLUMN previsit_updated_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE clinic_settings ADD COLUMN previsit_updated_by_sub VARCHAR(255);
ALTER TABLE clinic_settings ADD COLUMN previsit_updated_by_name VARCHAR(255);
```

plus, in the same file, the three constraints re-created with **all** V7 values and:

- `audit_events_action_check` += `PREVISIT_STEP_COMPLETED`, `PREVISIT_COMPLETED`, `PREVISIT_LOCKED`,
  `CHANGE_REQUEST_SUBMITTED`, `CHANGE_REQUEST_APPLIED`, `CHANGE_REQUEST_REJECTED`, `CONTACT_CONFIRMED`,
  `PREVISIT_SETTINGS_UPDATED`;
- `audit_events_resource_type_check` += `PREVISIT`, `CHANGE_REQUEST`;
- `patient_activity_kind_check` += `PREVISIT_COMPLETED`;
- `notification_outbox_template_key_check` (drop and re-add) = the four existing values + `PREVISIT_NUDGE`.

Entities: `Models/AppointmentPrevisit` (`@Version`), `Models/PatientChangeRequest`; `Patient` and `ClinicSettings`
get the new fields (Java defaults equal to the SQL defaults). `IntegrationTest.resetNotificationSettings` must also
reset: `previsit_enabled = false, previsit_nudge_hours = null, privacy_notice_version = null, privacy_notice_fr = null,
privacy_notice_en = null, card_guidance_fr = null, card_guidance_en = null, previsit_updated_at = null,
previsit_updated_by_sub = null, previsit_updated_by_name = null`. `MigrationTests`: list to `"8"`.

Retention of `appointment_previsits` and of decided change requests is a privacy-officer item; until decided they are
kept, and `new_value` is already nulled.

## 12. Phase 1B — API

### 12.1 Shared shapes

```jsonc
// PrevisitPublicDTO — member "previsit" of PublicSessionDTO (GET /api/public/q/{code}); null for FOLLOW_UP_CHECKIN
// and when previsit_enabled is false. Readable with the link alone (L0): no name, no contact value.
{ "state": "STARTED",                       // NONE | STARTED | COMPLETE
  "steps": { "attendance": "DONE",          // TODO | DONE
             "identity": "TODO",            // TODO | LOCKED | UNAVAILABLE (no date of birth on file)
             "contact": "TODO", "card": "TODO",          // TODO | DONE
             "consent": "HIDDEN",           // TODO | DONE | HIDDEN (no notice configured)
             "questionnaire": "DONE" },     // TODO | DONE (an intake exists)
  "returning": false,                       // contact confirmed < 12 months ago AND notice version unchanged
  "clinic": { "name": "Clinique Saint-Laurent", "phone": "514-555-0100" } }   // phone may be null

// PrevisitSummaryDTO — needs a valid X-Previsit-Session (L1)
{ "previsit": { /* PrevisitPublicDTO */ },
  "firstName": "Marie",
  "contact": { "emailMasked": "m•••@e•••.com", "phoneMasked": "••• ••• ••01",        // null when none on file
               "preferredChannel": "EMAIL", "language": "FR", "pending": ["PHONE"] }, // fields with a PENDING proposal
  "card": { "onFile": true, "expiry": "2027-03", "status": "OK", "guidance": null }, // guidance: clinic text for EXPIRED/EXPIRING, in the page language chosen by ?lang=fr|en
  "consent": { "contactConsent": "UNKNOWN", "noticeVersion": "2026-11", "noticeText": "…", "acknowledged": false } }
                                                                                      // consent is null when the step is HIDDEN

// PrevisitRowDTO — member "previsit" of ArrivalRowDTO; null when previsit_enabled is false
{ "state": "STARTED", "attendanceConfirmedAt": "2026-11-25T23:10:00Z", "byHelper": false, "identityLocked": false,
  "pendingChanges": [ { "id": 5, "field": "PHONE", "newValue": "514-555-0199" } ] }
```

Masks: e-mail = first character of the local part + `•••@` + first character of the domain + `•••` + the last label
(`.com`); phone = `••• ••• ••` + last two digits. Never the full value on a public endpoint.

Step rules: `contact`, `card`, `consent` can only be done with a session. `state = COMPLETE` when `contact`, `card`
and `questionnaire` are `DONE` and `consent` is `DONE` or `HIDDEN`; `STARTED` when any step is done; else `NONE`.
`completed_at` is set on the transition to `COMPLETE` (also by the questionnaire submit when it is the last step).
"Prepared" (used by reminders) = `COMPLETE`, **or** an intake exists and the L1 steps cannot be done (pre-visit
disabled, identity `UNAVAILABLE` or `LOCKED`).

### 12.2 Public endpoints (all under `/api/public/q/{code}/…`: the per-code rate bucket applies; all `no-store`)

An unknown, revoked or expired code answers the existing uniform `404 NOT_FOUND` "Link is invalid or expired" on every
endpoint. A `FOLLOW_UP` link, or a clinic with pre-visit off, answers `409 PREVISIT_DISABLED` on the `previsit/*`
endpoints. Actor for audit: `patient:link:{linkId}`, name `Patient`.

| Endpoint | Level | Request | Success | Errors |
|---|---|---|---|---|
| `GET /api/public/q/{code}` (existing) | L0 | — | `PublicSessionDTO` + `previsit` | 404 |
| `POST …/previsit/attendance` | L0 | `{ "attending": true, "byHelper": false }` | `200` `PrevisitPublicDTO`; stamps `attendance_confirmed_at` (first time only) and `completed_by_helper` | `400` when `attending` is not true |
| `POST …/previsit/identity` | L0 → L1 | `{ "dateOfBirth": "1968-04-12" }` | `200 { "session": "<43 base64url chars>", "expiresInSeconds": 1800, "summary": PrevisitSummaryDTO }` | `422 IDENTITY_MISMATCH` with `details.attemptsLeft` (4…1); `423 PREVISIT_LOCKED` (this and every later call); `409 PREVISIT_DISABLED` when identity is `UNAVAILABLE`; `400` bad date |
| `GET …/previsit?lang=fr` | L1 | header `X-Previsit-Session` | `200 PrevisitSummaryDTO` | `403 IDENTITY_REQUIRED` (missing, wrong or expired session) |
| `PUT …/previsit/contact` | L1 | `{ "unchanged": true }` **or** `{ "email": "…", "phone": "…", "preferredChannel": "SMS", "language": "EN" }` (any subset) | `200 PrevisitSummaryDTO` | `400 VALIDATION_FAILED` (`email`, `phone` by `Fields.PHONE`, `preferredChannel` → `no contact on file for this channel`); `403` |
| `PUT …/previsit/card` | L1 | `{ "expiry": "2027-03" }`, `{ "unchanged": true }` or `{ "unknown": true }` | `200 PrevisitSummaryDTO` | `400` (`cardExpiry`); `403` |
| `PUT …/previsit/consent` | L1 | `{ "noticeVersion": "2026-11", "contactConsent": "GRANTED" }` (`GRANTED` or `WITHDRAWN`) | `200 PrevisitSummaryDTO` | `400` (`noticeVersion` → `is not the current notice`); `409 PREVISIT_DISABLED` when the step is `HIDDEN`; `403` |
| `POST /api/public/q/{code}` (existing) | L0 | questionnaire response | unchanged; afterwards recompute `completed_at` | unchanged |

Behaviour:

- **Identity**. Correct date → `identity_passed_at = now`, a new 32-byte random session (base64url); only
  `SHA-256(session)` and `session_expires_at = now + 30 min` are stored; a new success replaces the previous session.
  Wrong date → `identity_failures + 1`, committed (the service returns a result object, §3.4); at 5 →
  `identity_locked_at = now`, audit `PREVISIT_LOCKED`. The lock is per appointment and permanent for it: the
  questionnaire, the messages and the desk keep working, and a regenerated link does **not** reset it. Compare dates
  in constant time over the ISO strings. The per-IP failure bucket is not charged (it counts 404 only).
- **Contact**. `unchanged: true`, or a body whose e-mail and phone equal the values on file → `contact_done_at`,
  `patients.demographics_confirmed_at = now`. A different e-mail or phone → one `patient_change_requests` row per
  field, `PENDING`; an earlier `PENDING` row of the same patient and field becomes `REPLACED` (value nulled);
  `contact_changed = true`; `contact_done_at` set; `demographics_confirmed_at` **not** stamped; audit
  `CHANGE_REQUEST_SUBMITTED`, detail `field=PHONE`. The patient record's e-mail and phone are **not** touched (D21).
  `preferredChannel` (only to a channel that has a value on file) and `language` are written directly through the
  same service method the staff endpoint uses (`ContactPreferencesService`), consent unchanged.
- **Card**. `expiry` → `patients.health_card_expiry_*` with source `PATIENT` when it differs from the stored value;
  `unchanged` / `unknown` write nothing. Always sets `card_done_at`. The NAM is never asked, shown or accepted here.
- **Consent**. Requires the current `privacy_notice_version`. Writes `patients.notice_version`, `notice_ack_at`,
  `appointment_previsits.notice_version`, `consent_done_at`, and the contact consent through
  `ContactPreferencesService` with the link actor (existing audit `CONTACT_PREFERENCES_UPDATED`).
- Every completed step writes `PREVISIT_STEP_COMPLETED` / `PREVISIT`, resource id = appointment id, detail
  `step=CONTACT; changed=true; helper=false` (field names only). Completion writes `PREVISIT_COMPLETED` and the
  timeline kind `PREVISIT_COMPLETED` (`Pre-visit completed` / `Pré-visite terminée`, actor type `PATIENT`).
- `SecurityConfig.corsConfigurationSource`: add `X-Previsit-Session` to the allowed headers (today only
  `Authorization` and `Content-Type` are allowed; without this the browser preflight fails).
- Rate limits: `R/application.yml` per-IP bucket goes from 60 to **120 per minute** (a waiting room shares one
  address and one pre-visit is about eight requests); per-code stays 30 per minute; failed-per-IP unchanged.
  **Go-live precondition for switching pre-visit on in production: `RATE_LIMIT_TRUSTED_PROXIES` is configured**
  (otherwise every patient shares the proxy's address). Still a known gap.
- Never returned by any public endpoint: last name, date of birth, full contact values, the NAM or its mask,
  anything about other appointments.

### 12.3 Staff endpoints

| Endpoint | Permission | Request → response | Notes |
|---|---|---|---|
| `POST /api/patients/{id}/change-requests/{rid}/apply` | `PATIENT_WRITE` | — → `200 DeskPatientDTO` | Applies through **the same code path as `PatientService.update`** (extract `applyContactChange(patientId, field, value, actor)`: consent reset to `UNKNOWN` when it was `GRANTED`, `outboxRepository.cancelPending` for that channel, `PATIENT_UPDATED` with the field name). Then status `APPLIED`, value nulled, `demographics_confirmed_at = now`, audit `CHANGE_REQUEST_APPLIED`, detail `field=PHONE`. `404` unknown patient or request (or request of another patient); `409 INVALID_STATE` when not `PENDING`. |
| `POST /api/patients/{id}/change-requests/{rid}/reject` | `PATIENT_WRITE` | — → `200 DeskPatientDTO` | status `REJECTED`, value nulled, audit `CHANGE_REQUEST_REJECTED`. Same errors. |
| `POST /api/patients/{id}/contact-confirmation` | `PATIENT_WRITE` | — → `200 DeskPatientDTO` | `demographics_confirmed_at = now`; audit `CONTACT_CONFIRMED` / `PATIENT`. `404`. |
| `GET /api/settings/previsit` | `SETTINGS_MANAGE` | → `PrevisitSettingsDTO` | |
| `PUT /api/settings/previsit` | `SETTINGS_MANAGE` | `PrevisitSettingsDTO` without the `updated*` members → the stored DTO | Validation: `previsitNudgeHours` null or 2–72; `privacyNoticeVersion` max 20, and when it is set both notice texts are required (max 4000, plain text); guidance texts max 500. Audit `PREVISIT_SETTINGS_UPDATED` / `CLINIC_SETTINGS`, detail = changed field names. |

```jsonc
// PrevisitSettingsDTO
{ "previsitEnabled": false, "previsitNudgeHours": null,
  "privacyNoticeVersion": null, "privacyNoticeFr": null, "privacyNoticeEn": null,
  "cardGuidanceFr": null, "cardGuidanceEn": null,
  "updatedAt": null, "updatedByName": null }
```

Explicit policy decision (the "contact details" rule of the hard rules): all four roles, RECEPTION included, may apply
or reject a patient's proposal, because the same roles can already edit the contact fields with the same safeguards;
the proposal is shown only on the arrivals row, i.e. when the patient is expected in person.

Changes to 1A endpoints: `ArrivalsDTO` gains `"guidance": { "cardFr": "…", "cardEn": "…" }` (nullable members);
`ArrivalRowDTO.previsit` is filled; `DeskStateCalculator` adds:

| Code | Kind | Condition |
|---|---|---|
| `CONTACT_CHANGE_PENDING` | reason | at least one `PENDING` change request for this appointment |
| `CONTACT_CONFIRM_DUE` | notice | pre-visit enabled, no pending change, and `demographics_confirmed_at` is null or older than 12 months |
| `ATTENDANCE_CONFIRMED` | notice | `attendance_confirmed_at` set |
| `PREVISIT_BY_HELPER` | notice | `completed_by_helper` |
| `IDENTITY_LOCKED` | notice | `identity_locked_at` set |

`AppointmentService.delete` also deletes the pre-visit row and the change requests of that appointment.
`PrevisitCleanupJob` (daily at 03:40 Toronto, job lock `previsit-cleanup`, actor `system:previsit-cleanup`): `PENDING`
requests whose appointment is closed or whose appointment day ended more than 7 days ago become `EXPIRED` (value
nulled). The 7 days are a placeholder [PO].

## 13. Phase 1B — policy, audit, notifications, state machines

### 13.1 `AccessPolicy` / `AccessMatrix` rows

| Method | Pattern | Permission | Roles | Insert directly after |
|---|---|---|---|---|
| POST | `/api/patients/*/change-requests/*/apply` | `PATIENT_WRITE` | ALL | `GET /api/patients/*/notifications` |
| POST | `/api/patients/*/change-requests/*/reject` | `PATIENT_WRITE` | ALL | previous row |
| POST | `/api/patients/*/contact-confirmation` | `PATIENT_WRITE` | ALL | previous row |
| GET | `/api/settings/previsit` | `SETTINGS_MANAGE` | ADMIN_ONLY | `PUT /api/settings/retention` |
| PUT | `/api/settings/previsit` | `SETTINGS_MANAGE` | ADMIN_ONLY | previous row |

`{}` on `999999`: the three POST rows answer 404; `PUT /api/settings/previsit` with `{}` answers 200 or 400 (never
401/403 for ADMIN). The web allow-list already covers `/patients/*` and `/settings/*`. `SecurityTests`: the new
public paths neither need nor accept a JWT.

### 13.2 Notification templates

Placeholders stay the five allowed ones. No date, time, type or specialty. All texts are **placeholders until the
privacy officer and a Quebec translator sign them off**. ` ` before `:` in French, as in the existing constants.

| Template | Change | SMS / body, fr-CA | SMS / body, en-CA | Subject fr-CA | Subject en-CA |
|---|---|---|---|---|---|
| `APPOINTMENT_LINK` | wording | `{clinicName} : Bonjour {firstName}, préparez votre visite en quelques minutes : {link}` | `{clinicName}: Hi {firstName}, prepare your visit in a few minutes: {link}` | `{clinicName} – Préparez votre visite` | `{clinicName} - Prepare your visit` |
| `APPOINTMENT_REMINDER` | wording | `{clinicName} : Bonjour {firstName}, rappel : il reste des étapes à faire avant votre visite : {link}` | `{clinicName}: Reminder - Hi {firstName}, a few steps remain before your visit: {link}` | `{clinicName} – Rappel : préparez votre visite` | `{clinicName} - Reminder: prepare your visit` |
| `PREVISIT_NUDGE` | **new** | `{clinicName} : Bonjour {firstName}, dernier rappel : quelques questions avant votre visite : {link}` | `{clinicName}: Hi {firstName}, last reminder: a few questions before your visit: {link}` | `{clinicName} – Dernier rappel avant votre visite` | `{clinicName} - Last reminder before your visit` |

- `AppointmentReminderJob`: the skip rule "an intake exists" becomes "the appointment is *prepared*" (§12.1).
- `PrevisitNudgeJob` (new, every 15 minutes, job lock `previsit-nudge`): runs only when `previsit_enabled` and
  `previsit_nudge_hours` is not null; candidates = open appointments with `scheduled_at` in `(now, now + hours]` that
  were created before `scheduled_at − hours` and are not prepared; `notifications.enqueueAutomated(PREVISIT_NUDGE,
  patientId, null, appointmentId, "PREVISIT_NUDGE:" + appointmentId)`. Counts toward the cap of 4 automated messages
  per patient per day; quiet hours apply.
- `NotificationDispatcher.notApplicable`: `APPOINTMENT_REMINDER` and `PREVISIT_NUDGE` are not applicable when the
  appointment is prepared at send time.
- `NotificationTemplatesTests` iterates `NotificationTemplate.values()`: the new template must have all four texts.
- No "your card expires" message: the warning lives inside the pre-visit page, so no health detail travels by SMS.

### 13.3 State machines

**Pre-visit of an appointment**: `NONE → STARTED → COMPLETE` (§12.1); never goes back (a later pending change does
not un-complete it).

**Identity step**: `TODO ──correct date──▶ session (30 min) ──expiry──▶ TODO`;
`TODO ──5th wrong date──▶ LOCKED (final for this appointment)`; `UNAVAILABLE` when the file has no date of birth.

**Change request**: `PENDING ──apply──▶ APPLIED` · `PENDING ──reject──▶ REJECTED` · `PENDING ──newer proposal for
the same field──▶ REPLACED` · `PENDING ──cleanup job──▶ EXPIRED`. Final states never change.

## 14. Phase 1B — frontend

### 14.1 Patient page `/q/:code` (existing `PatientQuestionnaireModule`)

`PatientQuestionnaireComponent` gains a stepper **only** for `kind === 'APPOINTMENT_INTAKE'` with a non-null
`session.previsit`; `FOLLOW_UP_CHECKIN` is untouched. States:
`loading | invalid | intro | identity | contact | card | consent | form | submitting | done | already | error`.

| Screen | Content | Next |
|---|---|---|
| `intro` | « Préparez votre visite à {clinique} — environ 3 minutes. » Appointment date and place (as today). Tick box « J'aide un proche à remplir ». Two buttons: « Oui, je serai là » (primary) and « Je ne peux pas venir ». Language toggle. | Yes → `POST attendance` → next TODO step. No → a panel « Appelez la clinique au {phone} pour annuler ou déplacer. » (nothing is sent). |
| `identity` | « Pour protéger le dossier, entrez la date de naissance du patient. » Three `<select>` (jour, mois, année) — not a native date input. Link « Passer cette étape » (goes to the questionnaire). | `POST identity`. `422` → « La date ne correspond pas. Il vous reste {n} essais. » `423` → « Nous terminerons à l'accueil. Vous pouvez quand même remplir le questionnaire. » + button to the questionnaire. |
| `contact` | Masked values: « Courriel : m•••@e•••.com », « Cellulaire se terminant par 01 ». « C'est toujours bon » (primary) / « Modifier » (two inputs; helper text « Le changement sera confirmé à l'accueil lors de votre visite. »). Channel and language choices. A missing value is asked plainly. | `PUT contact` |
| `card` | « Votre carte d'assurance maladie sera-t-elle valide le jour de la visite ? » With an expiry on file: « Expiration au dossier : mars 2027 » and « C'est exact » / « Modifier »; without: two selects (mois, année) and « Je ne sais pas ». If expired or expiring: the clinic's guidance text when there is one, and « Apportez votre carte. À voir à l'accueil. » Never the number. | `PUT card` |
| `consent` (hidden when `HIDDEN`) | The notice text (scrollable, 18 px), then « Acceptez-vous que la clinique communique avec vous par courriel ou texto ? » Oui / Non. | `PUT consent` |
| `form` | The existing `app-questionnaire-form`, unchanged. Content is a placeholder until a clinician validates it. | existing submit |
| `done` | « Vous êtes prêt(e). À votre arrivée, donnez votre nom à l'accueil ou présentez votre carte. » What remains, if anything (« Il reste : confirmer vos coordonnées »). The messages tab as today. | — |

Rules: progress in words (« Étape 2 de 5 », counting only the steps this patient has); one question per screen; one
primary button at the bottom; « Retour » always available; steps already `DONE` are skipped on reopening (resume
where the patient stopped); when `returning` is true, `contact`, `card` and `consent` collapse into one screen
« Rien n'a changé » (one tap sends `contact {unchanged}`, `card {unchanged}` and — only if the notice version is
unchanged — nothing for consent) with a « Modifier » link; a `403 IDENTITY_REQUIRED` in the middle (session expired)
returns to `identity` with « Pour continuer, confirmez de nouveau la date de naissance » and keeps what was typed;
every error state offers a next step and the clinic phone; the same "invalid" message for unknown and expired links.
The session token lives in a private field of the service instance (not storage, not URL).

Files: new small components in the same module — `pq-step-intro`, `pq-step-identity`, `pq-step-contact`,
`pq-step-card`, `pq-step-consent`, `pq-done`; texts in a new record pair `patient-previsit.i18n.ts`
(`PREVISIT_TEXT`, fr/en), added to `dictionaries.spec.ts` `PAIRS`; the stray hard-coded `'non lus' : 'unread'` moves
into `QUESTIONNAIRE_TEXT`. Only `.pq-*` / `.q-*` classes in `S/patient.css` (18 px base, 48 px controls, 560 px
column); no `t` pipe and none of the shared components that use it. `PublicQuestionnaire.service.ts` gains
`attendance`, `verifyIdentity`, `previsit`, `saveContact`, `saveCard`, `saveConsent`; `models/public-session.model.ts`
gains the optional `previsit` and the summary types. The spec that runs the real interceptor with a throwing
`StaffAuth` is extended to every new call. At 390 px everything is one column; selects are full width.

### 14.2 Desk (Arrivals module) and settings

| Where | Change |
|---|---|
| Row chips | new core keys `chip.reason.CONTACT_CHANGE_PENDING` (Contact change proposed / Nouvelles coordonnées proposées), `chip.reason.CONTACT_CONFIRM_DUE` (Contact details to confirm / Coordonnées à confirmer), `chip.reason.ATTENDANCE_CONFIRMED` (Attendance confirmed / Présence confirmée — tone good), `chip.reason.PREVISIT_BY_HELPER` (Filled in by a helper / Rempli par un proche), `chip.reason.IDENTITY_LOCKED` (Online check blocked / Vérification en ligne bloquée); `chip.desk.GO` stays « Prêt » |
| Fix panel | `CONTACT_CHANGE_PENDING`: one line per proposal « Nouveau cellulaire proposé : 514-555-0199 » with « Appliquer » (primary) / « Refuser »; `CONTACT_CONFIRM_DUE`: « Coordonnées toujours exactes ? » + « Confirmé »; `CARD_EXPIRED` / `CARD_EXPIRING`: the clinic guidance text from `Arrivals.guidance` under the expiry line |
| « Nouveau lien » panel | adds a QR of the link beside the copy field, rendered client-side by a small MIT QR library loaded with a dynamic `import()` inside the lazy chunk (measure it with `npm pack` first; no CDN; the code never leaves the browser). If the lead rejects the dependency, the panel keeps the copy field and « Envoyer le lien ». |
| Services | `PatientDeskService.applyChange(patientId, requestId)`, `rejectChange(…)`, `confirmContact(patientId)`; `Settings.service.ts`: `previsit()`, `savePrevisit(body)` |
| Settings page (`PagesModule`, scope `pages`) | a card « Pré-visite » in the existing settings tabs: switch « Activer la pré-visite », second reminder (hours, empty = off), notice version + two text areas marked « Texte à valider par le responsable de la protection des renseignements », card guidance fr/en marked « À valider avec votre agence de facturation ». Keys `settings.previsit.*` |

## 15. Phase 1B — work packages, acceptance criteria, end-to-end script

### P1B-BE-0 — contract (first)

Owns: create `R/db/migration/common/V8__previsit.sql`; create `M/Models/AppointmentPrevisit.java`,
`M/Models/PatientChangeRequest.java`, `M/Repositories/AppointmentPrevisitRepository.java`,
`PatientChangeRequestRepository.java`; edit `M/Models/Patient.java`, `M/Models/ClinicSettings.java`,
`M/Mappers/PatientMapper.java`, `M/Enums/AuditAction.java`, `AuditResource.java`, `ActivityKind.java`,
`NotificationTemplate.java`, `M/config/security/AccessPolicy.java`; create `M/Models/Dto/PrevisitPublicDTO.java`,
`PrevisitSummaryDTO.java`, `PrevisitRowDTO.java`, `PrevisitSettingsDTO.java`; edit `M/Models/Dto/ArrivalRowDTO.java`
(type of `previsit`), `ArrivalsDTO.java` (`guidance`), `PublicSessionDTO.java` (`previsit`); create
`M/Services/PrevisitStatus.java` (component: `PrevisitPublicDTO publicView(Appointment)`, `boolean
isPrepared(Long appointmentId)`, `PrevisitRowDTO rowView(Appointment)`), `M/Services/ContactMasks.java`; edit
`T/security/AccessMatrix.java`, `T/migration/MigrationTests.java`, `T/support/IntegrationTest.java`; create
`T/Services/ContactMasksTests.java`, `T/Services/PrevisitStatusTests.java`. Because `NotificationTemplate` gains a
value, this package also adds the four `PREVISIT_NUDGE` strings to `M/Services/notifications/NotificationTemplates.java`
(§13.2) so `NotificationTemplatesTests` stays green; **the wording changes of the two existing templates belong to
P1B-BE-C, which owns that file afterwards.**

Acceptance: `mvn test` green except coverage of the five new rows; masks never contain more than the first character
and the last label / last two digits; `isPrepared` truth table of §12.1.

### P1B-BE-A — public pre-visit API (parallel)

Owns: create `M/controller/PublicPrevisitController.java`, `M/Services/PrevisitService.java`, request records
(`PrevisitIdentityRequest`, `PrevisitContactRequest`, `PrevisitCardRequest`, `PrevisitConsentRequest`,
`PrevisitAttendanceRequest`); edit `M/Services/PublicQuestionnaireService.java`, `M/config/SecurityConfig.java`
(CORS header), `R/application.yml` (per-IP 120); create `T/controller/PublicPrevisitTests.java`; edit
`T/config/SecurityTests.java`, `T/config/PublicRateLimitTests.java`, `T/controller/PublicQuestionnaireControllerTests.java`.

Acceptance:
- With `previsit_enabled = false` the JSON of `GET /api/public/q/{code}` has `"previsit": null` and every
  `previsit/*` call answers 409; all existing public tests pass unchanged.
- Wrong date four times → 422 with `attemptsLeft` 4, 3, 2, 1; fifth → 423; the counter survives each failed request
  (assert in the database); a correct date after the lock is still 423; the questionnaire `POST` still works.
- The session is stored hashed; a second successful identity invalidates the first token; an expired token → 403.
- A changed phone creates one `PENDING` row and leaves `patients.phone` unchanged and no outbox row cancelled;
  `unchanged` stamps `demographics_confirmed_at`.
- No public response contains the last name, the date of birth, a full e-mail or phone, or a NAM (assert on raw JSON).
- A preflight `OPTIONS` with `Access-Control-Request-Headers: x-previsit-session` is accepted for the configured origin.
- 60 identity failures from one address on valid links do not produce a 429 for a different, valid link from the same
  address (the failure bucket is not charged).
- Audit rows use the actor `patient:link:{id}` and carry field names only.

### P1B-BE-B — desk side and settings (parallel)

Owns: create `M/Services/ChangeRequestService.java`, `M/Services/jobs/PrevisitCleanupJob.java`; edit
`M/controller/PatientDeskController.java` (three endpoints), `M/Services/PatientService.java`
(`applyContactChange` extracted, used by `update`), `M/Services/ArrivalService.java`,
`M/Services/DeskStateCalculator.java`, `M/Services/AppointmentService.java` (`delete` cleanup),
`M/controller/SettingsController.java`, `M/Services/ClinicSettingsService.java`; create
`T/controller/ChangeRequestTests.java`, `T/controller/PrevisitSettingsTests.java`; edit `T/controller/ArrivalTests.java`.

Acceptance: applying a phone proposal as RECEPTION changes the phone, resets a `GRANTED` consent to `UNKNOWN`,
cancels pending SMS outbox rows, nulls `new_value`, and writes `PATIENT_UPDATED` + `CHANGE_REQUEST_APPLIED`; a second
apply → 409; a request of another patient → 404; the arrivals row shows `CONTACT_CHANGE_PENDING` before and not
after; `CONTACT_CONFIRM_DUE` disappears after `contact-confirmation`; settings validation of §12.3; RECEPTION gets 403
on both settings endpoints; the cleanup job expires only the requests described.

### P1B-BE-C — reminders (parallel)

Owns: `M/Services/notifications/NotificationTemplates.java` (after BE-0), `AppointmentReminderJob.java`,
`NotificationDispatcher.java`; create `M/Services/notifications/PrevisitNudgeJob.java`; edit
`T/Services/notifications/NotificationTemplatesTests.java`, `ReminderJobTests.java`, `NotificationDispatcherTests.java`;
create `T/Services/notifications/PrevisitNudgeJobTests.java`.

Acceptance: the placeholder whitelist test passes; with pre-visit on, an appointment with an intake but no contact
step still gets the 48-hour reminder, and a `COMPLETE` one gets neither reminder nor nudge; the nudge is sent once
(dedupe), not inside quiet hours, not for an appointment booked inside the window, and not at all when
`previsit_nudge_hours` is null; a row that became prepared between enqueue and send is `SKIPPED` / `NOT_APPLICABLE`.

### P1B-FE-A — patient page (parallel)

Owns: everything under `W/components/patient-questionnaire/**`, `W/Services/PublicQuestionnaire.service.ts` (+ spec),
`W/models/public-session.model.ts`, `S/patient.css`, `W/i18n/dictionaries.spec.ts` (the `PAIRS` entry).

Acceptance: §14.1; with `previsit: null` the page renders exactly as before (existing specs untouched and green); no
call ever asks `StaffAuth` for a token; the session token is in no storage and no URL (spies); French and English
texts have parity and Quebec typography; 390 × 844 and 1440 × 900 screenshots of every step; controls ≥ 48 px;
contrast AA.

### P1B-FE-B — desk and settings (parallel)

Owns: `W/components/front-desk/**`, `W/i18n/dict/front-desk.*.ts`, `S/front-desk.css`, `W/models/arrival.model.ts`
(`PrevisitSummary`, `guidance`), `W/shared/status.ts` (tones of the five new codes), `W/i18n/dict/core.*.ts` (the five
keys), `W/Services/PatientDesk.service.ts` (+ spec), `W/components/settings/**`, `W/Services/Settings.service.ts`
(+ spec), `W/models/settings.model.ts`, `W/i18n/dict/pages.*.ts`, `W/testing/fixtures.ts`, `fe-aftercare-web/package.json`
(only if the QR dependency is approved).

Acceptance: §14.2; « Appliquer » sends one request and the chip disappears without a reload; the settings card is
visible to ADMIN only; budget and `i18n:check` pass.

### End-to-end script, phase 1B

Setup: database reset; as ADMIN open Settings → « Pré-visite », switch it on, second reminder 24, notice version
`test-1` with any placeholder text in both languages, card guidance « Texte d'essai ». Jean's seeded link for
tomorrow: `/q/dev-jean-intake-code-0000000000000000000000` (born 1959-11-03).

| # | Who | Action | Expected |
|---|---|---|---|
| 1 | Patient | open Jean's link in a private window | intro screen, « Étape 1 de 5 », no name, no contact value |
| 2 | Patient | « Oui, je serai là » | identity screen with three selects |
| 3 | Patient | enter 1959-11-04 | « La date ne correspond pas. Il vous reste 4 essais. » |
| 4 | Patient | enter 1959-11-03 | contact screen with masked e-mail and « se terminant par 02 » |
| 5 | Patient | « Modifier », new cellulaire `418-555-0199`, continue | card screen; helper line said the change is confirmed at the desk |
| 6 | Patient | card: the seeded expiry (last month) is shown with the guidance text; « Modifier » → a month next year | consent screen |
| 7 | Patient | read the notice, « Oui » | questionnaire |
| 8 | Patient | fill and submit | « Vous êtes prêt(e). » |
| 9 | Patient | reload the link | done screen directly (nothing is asked twice) |
| 10 | RECEPTION | Arrivals, `?date=` tomorrow | Jean's row: « À vérifier », chips « Nouvelles coordonnées proposées », « Présence confirmée »; card chip no longer « expirée » |
| 11 | RECEPTION | (set the clock or re-seed so the appointment is today) expand the row, « Appliquer » | chip disappears; Jean's file shows the new phone; contact consent is back to « sans réponse » in the file |
| 12 | RECEPTION | type `gagn`, Enter | arrival recorded; nothing else was asked |
| 13 | ADMIN | Jean's access log | entries by « Patient » for each step, with field names only; « Dev Reception » applied the change |
| 14 | Patient | on a second seeded link, enter a wrong date five times | « Nous terminerons à l'accueil… »; the questionnaire button still works |
| 15 | ADMIN | switch pre-visit off; reopen any link | the page is the old questionnaire page |

---

# PHASE 2 — Patient account and « Mon dossier » v1

## 16. Phase 2 — scope and switches

### 16.1 What ships

| Area | Content |
|---|---|
| Security world | A third filter chain for `/api/portal/**` with an opaque session cookie; its own policy table and tests |
| Sign-in | One-time code by e-mail or SMS (baseline); passkeys (optional package); no passwords |
| Account creation | (a) self-enrolment from the visit link after the birth-date step → `BASIC`; (b) desk invite by QR (10 minutes) or by message (72 hours) → `BASIC`, or `VERIFIED` when staff recorded how identity was checked; (c) "Identité vérifiée" at a later arrival → `VERIFIED` |
| Portal sections | Home · Visits (with pre-visit) · My answers · Messages · My details · Medical summary* · Documents* · Who accessed my file · Download (PDF + FHIR R4 JSON) · Security. *behind clinic switches, default off |
| Staff side | Card « Mon dossier en ligne » in the patient file; "identity verified" on the arrivals row for patients who asked; document hold; settings card |
| Optional | Self-arrival « Je suis arrivé(e) » from the link page and the portal home (package P2-BE-X / P2-FE-X), default off |

Not in v1: clinician notes (phase 3 with a release rule), delegation (phase 3), correction requests as a workflow
(phase 3; v1 shows who to write to), accounts for patients under 14 (LRSSS art. 21 [V]).

### 16.2 Clinic switches (all default **off**; V9 columns on `clinic_settings`)

| Column | Meaning |
|---|---|
| `portal_enabled` | Off: every `/api/portal/**` call answers `404`, the web route shows « Service non offert », no invite button |
| `portal_self_enrol_enabled` | Lets an adult create a `BASIC` account from the visit link |
| `portal_show_medical` | Shows allergies, medications, procedures, diagnoses and care team to `VERIFIED` accounts [CL][PO] |
| `portal_show_documents` | Shows documents (subject to individual holds) to `VERIFIED` accounts [CL][PO] |
| `self_arrival_enabled`, `self_arrival_code_enc`, `self_arrival_opens_minutes` (default 60) | Optional self-arrival |
| `privacy_officer_contact` (`VARCHAR(200)`) | Shown under « Demande officielle d'accès ou de rectification » |

Age constants in `Services/portal/PortalRules` (not settings): `MIN_ACCOUNT_AGE = 14`; `MIN_SELF_ENROL_AGE = 18`;
`MIN_DESK_INVITE_AGE = 18` — **to be lowered to 14 only after the privacy officer decides** how a 14–17 patient's own
contact is established (the contact on file is often a parent's; art. 24 [V]). A patient with no date of birth on
file is not eligible.

### 16.3 What the privacy officer must decide before `portal_enabled` is switched on in production

1. The privacy impact assessment (EFVP, LRSSS art. 106 [V]) covering the portal and the structured export.
2. Patient credentials are stored in our own database (not Auth0, not SAG — SAG is not known to be available to a
   private vendor).
3. Assurance: is link + birth date + a code to the contact on file enough for `BASIC`? Which identity methods count
   for `VERIFIED` (`PHOTO_ID`, `HEALTH_CARD_WITH_PHOTO`, `KNOWN_TO_CLINIC`)? The health card alone is not photo ID for
   under-14s and by default 75+ [V].
4. Sign-in codes and security notices are sent outside the marketing-style consent gate and outside quiet hours
   (patient-initiated, transactional). Safe default until decided: self-enrolment from a link needs
   `contact_consent = GRANTED`; an invite by message needs it too (otherwise the QR is offered).
5. The access journal: which events are shown, whether list views are collapsed to one line per day, whether staff
   roles are shown for sensitive services. Names are a statutory right (art. 18 [V]); art. 103 logging is not in force.
   The journal must not be described as a complete log (several reads are still unlogged, see §30).
6. Retention of sessions, challenges, invites and portal audit rows.
7. Medical summary and documents: switch on or not; maximum length of an individual hold (placeholder: 30 days);
   who may set one [CL].
8. Accounts for 14–17-year-olds.
9. Whether every customer clinic is an LRSSS « cabinet privé de professionnel » (assumed, not verified).

## 17. Phase 2 — data model and migration V9

File: `R/db/migration/common/V9__patient_portal.sql`. Tables (portable subset; every `id` is
`BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY`; timestamps are `TIMESTAMP(6) WITH TIME ZONE`):

| Table | Columns | Constraints / indexes |
|---|---|---|
| `portal_accounts` | `id`, `patient_id BIGINT` (null for a delegate-only account), `display_name VARCHAR(120) NOT NULL`, `language VARCHAR(8)`, `assurance VARCHAR(10) NOT NULL`, `verified_at`, `verified_by_sub VARCHAR(255)`, `verified_by_name VARCHAR(255)`, `verified_method VARCHAR(24)`, `verification_requested_at`, `status VARCHAR(10) NOT NULL`, `failed_sign_ins INTEGER DEFAULT 0 NOT NULL`, `created_via VARCHAR(12) NOT NULL`, `created_at NOT NULL`, `last_sign_in_at`, `version BIGINT DEFAULT 0 NOT NULL` | `uk_portal_accounts_patient UNIQUE (patient_id)`; CHECKs `portal_accounts_assurance_check` (`BASIC`,`VERIFIED`), `portal_accounts_status_check` (`ACTIVE`,`LOCKED`,`CLOSED`), `portal_accounts_created_via_check` (`LINK`,`DESK_QR`,`DESK_MESSAGE`,`DELEGATE`), `portal_accounts_verified_method_check` (`PHOTO_ID`,`HEALTH_CARD_WITH_PHOTO`,`KNOWN_TO_CLINIC`), `portal_accounts_language_check` (`FR`,`EN`) |
| `portal_identifiers` | `id`, `account_id BIGINT NOT NULL`, `kind VARCHAR(8) NOT NULL`, `value_enc VARCHAR(1024) NOT NULL`, `value_hash VARCHAR(64) NOT NULL`, `value_masked VARCHAR(80) NOT NULL`, `verified_at NOT NULL`, `created_at NOT NULL` | `uk_portal_identifiers_hash UNIQUE (value_hash)`; `portal_identifiers_kind_check` (`EMAIL`,`PHONE`); index on `account_id` |
| `portal_passkeys` | `id`, `account_id`, `credential_id VARCHAR(512) NOT NULL`, `public_key VARCHAR(2048) NOT NULL`, `sign_count BIGINT DEFAULT 0 NOT NULL`, `label VARCHAR(60)`, `created_at`, `last_used_at` | `uk_portal_passkeys_credential UNIQUE (credential_id)`; index on `account_id` |
| `portal_challenges` | `id`, `purpose VARCHAR(16) NOT NULL`, `account_id`, `patient_id`, `identifier_hash VARCHAR(64)`, `channel VARCHAR(8)`, `code_hash VARCHAR(64) NOT NULL`, `new_value_enc VARCHAR(1024)`, `expires_at NOT NULL`, `attempts INTEGER DEFAULT 0 NOT NULL`, `consumed_at`, `created_at NOT NULL` | `portal_challenges_purpose_check` (`ENROL`,`SIGN_IN`,`STEP_UP`,`VERIFY_CONTACT`,`PASSKEY`,`DESK_GRANT`); indexes on `identifier_hash`, `account_id` |
| `portal_sessions` | `id`, `account_id NOT NULL`, `token_hash VARCHAR(64) NOT NULL`, `csrf_hash VARCHAR(64) NOT NULL`, `created_at`, `last_seen_at`, `expires_at`, `step_up_at`, `revoked_at` | `uk_portal_sessions_token UNIQUE (token_hash)`; index on `account_id` |
| `portal_invites` | `id`, `patient_id NOT NULL`, `kind VARCHAR(12) NOT NULL`, `token_hash VARCHAR(64) NOT NULL`, `token_enc VARCHAR(512)` (message invites only; cleared on use or expiry), `identity_method VARCHAR(24)`, `failures INTEGER DEFAULT 0 NOT NULL`, `created_by_sub`, `created_by_name`, `created_at`, `expires_at`, `used_at` | `uk_portal_invites_token UNIQUE (token_hash)`; `portal_invites_kind_check` (`DESK_QR`,`DESK_MESSAGE`); index on `patient_id` |

Altered tables: `patient_documents` + `patient_hold_until DATE`, `patient_hold_reason VARCHAR(500)`,
`patient_hold_by_sub VARCHAR(255)`, `patient_hold_by_name VARCHAR(255)`, `patient_hold_set_at`; `clinic_settings` +
the §16.2 columns and `portal_updated_at`, `portal_updated_by_sub`, `portal_updated_by_name` (add them all to
`IntegrationTest.resetNotificationSettings`).

Constraints re-created with all V8 values plus — `audit_events_action_check`: `PORTAL_INVITE_ISSUED`,
`PORTAL_ACCOUNT_CREATED`, `PORTAL_SIGN_IN`, `PORTAL_CODE_SENT`, `PORTAL_IDENTITY_VERIFIED`, `PORTAL_ACCOUNT_LOCKED`,
`PORTAL_ACCOUNT_UNLOCKED`, `PORTAL_FILE_VIEWED`, `PORTAL_JOURNAL_VIEWED`, `PORTAL_EXPORTED`, `PORTAL_CONTACT_CHANGED`,
`PORTAL_CREDENTIAL_CHANGED`, `PORTAL_SESSIONS_REVOKED`, `DOCUMENT_HOLD_SET`, `DOCUMENT_HOLD_RELEASED`,
`PORTAL_SETTINGS_UPDATED`; `audit_events_resource_type_check`: `PORTAL_ACCOUNT`.

Secrets at rest: session tokens, CSRF values, invite tokens and codes are stored only as keyed hashes —
`PhiCrypto.keyedHash(String label, String value)` (new; HMAC-SHA-256 with a key derived from the PHI key and the
label, exactly like §3.1.5; `blindIndex(n)` becomes `keyedHash("aftercare/health-number-index/v1", n)`). Labels:
`aftercare/portal-session/v1`, `aftercare/portal-csrf/v1`, `aftercare/portal-invite/v1`, `aftercare/portal-code/v1`
(value = `challengeId + ":" + code`), `aftercare/portal-identifier/v1` (value = lower-cased trimmed e-mail, or the
E.164 phone from `Recipients`). Identifier values are encrypted with `encryptWithContext(value,
"portal-identifier:" + accountId)`; invite tokens for messages with `"portal-invite:" + patientId`.

## 18. Phase 2 — API

### 18.1 Security chain

- New `SecurityFilterChain` `@Order(1)`, `securityMatcher("/api/portal/**")`, stateless, **no** JWT resource server,
  `PortalSessionFilter` before `AuthorizationFilter`, `PublicRateLimitFilter` on `/api/portal/auth/**` and
  `/api/portal/enrol/**` (per-IP buckets; extend the filter's prefix handling), everything else decided by
  `PortalAccessPolicy` (§19.2), unmatched portal paths denied.
- Session: 32 random bytes, base64url, in the cookie `__Host-aftercare_portal` (`HttpOnly; Secure; SameSite=Strict;
  Path=/`). 15 minutes idle (`last_seen_at`), 12 hours absolute. Every non-GET request must carry the header
  `X-Portal-CSRF` equal to the value returned by `GET /api/portal/me` (stored hashed). A missing or bad session →
  `401` with the standard error body (`error: "UNAUTHENTICATED"`).
- CORS: register a second configuration for `/api/portal/**` with `allowCredentials(true)`, the configured
  `cors.allowed-origins`, headers `Content-Type`, `X-Portal-CSRF`. Deployment requirement: the web app and the API
  are **same-site** (same registrable domain), otherwise the cookie is not sent; `FRONTEND_BASE_URL` is still a known gap.
- A staff JWT on `/api/portal/**` is ignored (→ 401). The portal cookie is never read by the staff or public chains.
  `SecurityTests` proves both directions. `AccessPolicyCoverageTests` skips `/api/portal/` exactly as it skips
  `/api/public/`; `PortalPolicyCoverageTests` (new) asserts every `/api/portal/**` mapping has a `PortalAccessPolicy`
  row and vice versa.
- `portal_enabled = false` → every `/api/portal/**` request answers `404 PORTAL_DISABLED`.
- Actor for audit: `patient:account:{accountId}` (name `Patient`) when acting on the account's own patient,
  `delegate:account:{accountId}` (display name) otherwise.

### 18.2 Sign-in, enrolment, account (all JSON; `no-store`)

| Endpoint | Auth | Request → response | Notes |
|---|---|---|---|
| `POST /api/portal/auth/code` | none | `{ "identifier": "marie.tremblay@example.com" }` → always `202 {}` | Same response and a fixed minimum duration (400 ms) whether or not an `ACTIVE` account has this identifier. If one has: `SIGN_IN` challenge (6 digits, 10 minutes, 5 attempts), code sent to that identifier. Caps: 5 sends per identifier per hour, 20 per IP per hour (silently dropped beyond). |
| `POST /api/portal/auth/code/verify` | none | `{ "identifier", "code" }` → `200 PortalMeDTO` + cookie | `422 CODE_INVALID` for wrong, expired, consumed, unknown identifier and locked account alike. 5 wrong codes on one challenge consume it; 10 consecutive failures lock the account (`PORTAL_ACCOUNT_LOCKED`, staff unlock). Success: `PORTAL_SIGN_IN`, `step_up_at = now`. |
| `POST /api/portal/auth/passkey/options`, `POST /api/portal/auth/passkey` | none | WebAuthn assertion with discoverable credentials → `200 PortalMeDTO` + cookie | `422 CODE_INVALID` uniform. Sets `step_up_at`. (Optional package.) |
| `POST /api/portal/auth/sign-out` | session | → `204`, cookie cleared, session revoked | |
| `POST /api/public/q/{code}/account` | `X-Previsit-Session` (L1) | `{ "channel": "EMAIL" }` → `202 { "sentTo": "m•••@e•••.com" }` | Allowed when: `portal_enabled` and `portal_self_enrol_enabled`, age ≥ 18, no account yet, a value on file for that channel, `contact_consent = GRANTED`. Any other case → `409 SEE_RECEPTION` (one message: « Demandez votre accès à l'accueil »). `ENROL` challenge. |
| `POST /api/public/q/{code}/account/verify` | L1 | `{ "code" }` → `201 PortalMeDTO` + cookie | Creates the account (`BASIC`, `created_via = LINK`), one verified identifier (the contact used), `PORTAL_ACCOUNT_CREATED`; sends the security notice to the **other** channel when there is one. `422 CODE_INVALID`. |
| `POST /api/portal/enrol/invite` | none | `{ "token", "dateOfBirth" }` → `200 { "enrolment": "<token>", "contacts": [ { "channel": "EMAIL", "masked": "…" } ] }` | Unknown, used, expired token or wrong date → the same `404 NOT_FOUND`; 5 failures kill the invite. `enrolment` is a 15-minute token (hashed). |
| `POST /api/portal/enrol/invite/code` | enrolment token | `{ "enrolment", "channel" }` → `202` | sends an `ENROL` code to the contact on file |
| `POST /api/portal/enrol/invite/verify` | enrolment token | `{ "enrolment", "code" }` → `201 PortalMeDTO` + cookie | `assurance = VERIFIED` when the invite has an `identity_method`, else `BASIC`; `created_via` from the invite kind |
| `GET /api/portal/me` | session | → `PortalMeDTO` | |
| `POST /api/portal/me/verification-request` | session, `BASIC` | → `204` | stamps `verification_requested_at`; the arrivals row then shows the notice `PORTAL_VERIFICATION_REQUESTED` |
| `POST /api/portal/auth/step-up/code`, `…/step-up/verify` `{code}`; `…/step-up/passkey/options`, `…/step-up/passkey` | session | → `200 { "stepUpValidUntil": "…" }` | fresh for 10 minutes |
| `PUT /api/portal/me/contact` | session + step-up | `{ "kind": "PHONE", "value": "514-555-0199" }` → `202` | `VERIFY_CONTACT` challenge; the code goes to the **new** value |
| `POST /api/portal/me/contact/verify` | session + step-up | `{ "code" }` → `200 PortalMeDTO` | replaces the identifier; for the account's own patient also calls `PatientService.applyContactChange` (same consent reset and outbox cancel); sends the security notice to the **old** value; `PORTAL_CONTACT_CHANGED`. `409 CONFLICT` when the value belongs to another account. |
| `POST /api/portal/me/passkeys/options`, `POST /api/portal/me/passkeys`, `DELETE /api/portal/me/passkeys/{id}` | session + step-up | | `PORTAL_CREDENTIAL_CHANGED` + security notice |
| `POST /api/portal/me/sessions/revoke-all` | session | → `204` | `PORTAL_SESSIONS_REVOKED` |

```jsonc
// PortalMeDTO
{ "account": { "id": 4, "displayName": "Marie Tremblay", "language": "FR", "assurance": "BASIC",
               "verificationRequested": false, "hasPasskey": false,
               "identifiers": [ { "kind": "EMAIL", "masked": "m•••@e•••.com" } ] },
  "csrf": "…", "stepUpValidUntil": null,
  "profiles": [ { "patientId": 1, "relation": "SELF", "firstName": "Marie", "lastName": "Tremblay",
                  "sections": ["VISITS", "ANSWERS", "MESSAGES", "PROFILE"] } ],
  "clinic": { "name": "…", "phone": "…", "privacyContact": "…" } }
```

`sections` is computed by `PortalAccess`: `BASIC` → `VISITS, ANSWERS, MESSAGES, PROFILE`; `VERIFIED` adds `JOURNAL`,
`DOWNLOAD`, and `MEDICAL` / `DOCUMENTS` when their switches are on. The web app shows only these.

### 18.3 File endpoints (session; `{pid}` is always resolved by `PortalAccess.resolve(account, pid, section)`)

A patient the account has no right to → `404` (never 403, so existence is not revealed). A section that needs
`VERIFIED` on a `BASIC` account → `403 NOT_VERIFIED`. A switched-off section → `404`. Each successful call writes
`PORTAL_FILE_VIEWED` / `PATIENT`, detail = the section name (journal: `PORTAL_JOURNAL_VIEWED`; export:
`PORTAL_EXPORTED`, detail `format=FHIR`).

| Endpoint | Section | Response |
|---|---|---|
| `GET /api/portal/patients/{pid}/visits` | `VISITS` | `{ "upcoming": [VisitDTO], "past": [VisitDTO] }` — `VisitDTO = { appointmentId, scheduledAt, durationMinutes, type, location, state: "UPCOMING" \| "DONE" \| "CANCELLED" \| "MISSED", arrived, previsit: PrevisitPublicDTO \| null, previsitLink: bool, selfArrival: "HIDDEN" \| "AVAILABLE" \| "DONE" }` |
| `GET|PUT|POST /api/portal/patients/{pid}/visits/{appointmentId}/previsit/**` | `VISITS` | the same bodies and rules as §12.2 without the birth-date step (the session is at least L1); contact changes here are still **proposals** for a `BASIC` account and direct only through `PUT /me/contact` |
| `GET /api/portal/patients/{pid}/answers` | `ANSWERS` | `[ { "id": "intake-5" \| "checkin-12", "kind": "INTAKE" \| "CHECK_IN", "submittedAt", "title": { "fr", "en" } } ]`, newest first |
| `GET /api/portal/patients/{pid}/answers/{answerId}` | `ANSWERS` | `{ "questionnaire": <FHIR Questionnaire>, "response": <FHIR QuestionnaireResponse> }` (no staff flags, no rule outcomes) |
| `GET /api/portal/patients/{pid}/messages?before=`, `POST …/messages`, `POST …/messages/read` | `MESSAGES` | the public thread DTOs and limits (10 per hour, 30 per 24 hours); the thread is open while the patient has any open follow-up or appointment, as today |
| `GET /api/portal/patients/{pid}/profile` | `PROFILE` | `{ firstName, lastName, dateOfBirth, email, phone, address, preferredChannel, language, contactConsent, card: { onFile, expiry, status, masked }, emergencyContacts: [ { name, relationship, phone } ] }` — `BASIC`: `email` and `phone` masked, `card.masked` null; `VERIFIED`: full contact values and the masked NAM |
| `PUT /api/portal/patients/{pid}/preferences` | `PROFILE` | `{ preferredChannel, language, contactConsent }` → profile; through `ContactPreferencesService` |
| `GET /api/portal/patients/{pid}/medical` | `MEDICAL` | `{ allergies, medications, procedures, diagnoses, careTeam }` — the staff DTO fields minus `createdBy*` subs |
| `GET /api/portal/patients/{pid}/documents` | `DOCUMENTS` | `[ { id, category, filename, uploadedAt, sizeBytes, contentType } ]` for released documents; a held one appears as `{ "held": true, "availableOn": "2026-12-10" }` with no title |
| `GET /api/portal/patients/{pid}/documents/{id}/content` | `DOCUMENTS` | the bytes, `no-store`; `404` when held, deleted or foreign; staff audit action `DOCUMENT_DOWNLOADED` is reused with the portal actor |
| `GET /api/portal/patients/{pid}/access-log?page=&size=` | `JOURNAL` | `PageResponse<{ occurredAt, who: { kind: "STAFF" \| "SELF" \| "DELEGATE" \| "SYSTEM", name }, role, what }>` |
| `POST /api/portal/patients/{pid}/export` | `DOWNLOAD` + step-up | `{ "format": "PDF" \| "FHIR" }` → the file, streamed, never stored; `Content-Disposition: attachment; filename="mon-dossier-2026-11-26.pdf"` (or `.json`, `application/fhir+json`); `403 STEP_UP_REQUIRED` |

Journal rules: source is `audit_events` for that patient. `who.name` = `actor_name` for staff rows; `actor_sub` is
**never** returned; `patient:link:*` and the caller's own account → `SELF`; other accounts → `DELEGATE` with the
display name; `system:*` → `SYSTEM`. `role` = `actor_role` (null before V7). `what` is a stable code derived from the
action (`FILE_VIEWED`, `LIST_VIEWED`, `CARD_NUMBER_VIEWED`, `CARD_UPDATED`, `RECORD_UPDATED`, `DOCUMENT_VIEWED`,
`DOCUMENT_ADDED`, `MESSAGE`, `APPOINTMENT`, `ACCESS_MANAGEMENT`, `OTHER`), translated by the web app. `detail` is
never returned (reveal reasons are free text). The page states: « Cette liste montre les consultations enregistrées
depuis {date}. Pour la liste officielle, adressez-vous au responsable de la protection des renseignements. »

Export content = exactly the sections this account may see at that moment. FHIR R4 `Bundle` (`type: collection`):
`Patient`, `Appointment`, `QuestionnaireResponse` (intakes and daily check-ins), `Communication` (messages), and — when
visible — `AllergyIntolerance`, `MedicationStatement`, `Procedure`, `Condition`, `DocumentReference` (metadata, no
bytes). The PDF is the readable version of the same data (a PDF alone is not portability [V, public-sector guidance]).

### 18.4 Optional self-arrival (package X)

`POST /api/public/q/{code}/arrival` (L0) and `POST /api/portal/patients/{pid}/visits/{appointmentId}/arrival`
(`VISITS`), body `{ "deskCode": "4821" }` → `200 { "arrivedAt": "…" }`, `arrival_source = LINK` / `PORTAL`,
**no staff confirmation**. Available when `self_arrival_enabled`, the appointment is today, open, not arrived, `now`
is within `self_arrival_opens_minutes` before the start and the end of the business day, and the row's desk state is
`GO`. Otherwise `409 SEE_RECEPTION` (one message: « Passez à l'accueil, s'il vous plaît »), and the row gains the
notice `SELF_ARRIVAL_ATTEMPTED` so the secretary knows what the patient saw. A wrong `deskCode` →
`422 CODE_INVALID` with `details.attemptsLeft`; after 3 wrong codes for an appointment → `SEE_RECEPTION`. The desk
code is four digits set once by an admin (stored encrypted, context `clinic:self-arrival-code`) and printed once.
Whether presence proof by a static code is acceptable is an owner decision (§29 Q9).

### 18.5 Staff endpoints

| Endpoint | Permission | Request → response |
|---|---|---|
| `GET /api/patients/{id}/portal-access` | `PATIENT_READ` | → `{ eligible, ineligibleReason: "UNDER_14" \| "MINOR_PENDING_POLICY" \| "NO_DATE_OF_BIRTH" \| "PORTAL_DISABLED" \| null, hasAccount, assurance, status, createdAt, lastSignInAt, verificationRequestedAt, verifiedAt, verifiedByName, pendingInvite: { kind, expiresAt } \| null }` |
| `POST /api/patients/{id}/portal-invite` | `PORTAL_INVITE` | `{ "kind": "DESK_QR" \| "DESK_MESSAGE", "channel": "EMAIL" \| "SMS", "identityMethod": null \| "PHOTO_ID" \| "HEALTH_CARD_WITH_PHOTO" \| "KNOWN_TO_CLINIC" }` → `201 { kind, expiresAt, url (DESK_QR only, returned once), sentTo (masked, DESK_MESSAGE only) }`. A new invite revokes the previous one. Errors: `409 INVALID_STATE` (account exists / not eligible), existing `NO_CONSENT`, `NO_RECIPIENT`, `CHANNEL_DISABLED` for a message. `HEALTH_CARD_WITH_PHOTO` means staff saw a card that carries a photo (labelled « Carte d'assurance maladie avec photo »); a card without a photo is not an identity method. Audit `PORTAL_INVITE_ISSUED`, detail `kind=DESK_QR; identity=PHOTO_ID`. |
| `POST /api/patients/{id}/portal-access/verify` | `PORTAL_INVITE` | `{ "identityMethod" }` → portal-access DTO; `BASIC → VERIFIED`; `PORTAL_IDENTITY_VERIFIED`; security notice to the patient. `409 INVALID_STATE` without an active account. |
| `POST /api/patients/{id}/portal-access/lock`, `…/unlock` | `PORTAL_MANAGE` | `{ "reason": "…" }` (3–200) → DTO; lock revokes all sessions |
| `PUT /api/documents/{id}/patient-hold` | `CLINICAL_WRITE` | `{ "until": "2026-12-10", "reason": "…" }` — `until` after today and at most 30 days ahead [PO placeholder], reason 3–500 → `DocumentDTO` (+ `patientHoldUntil`, `patientHoldByName`); `DOCUMENT_HOLD_SET`. The hold ends by itself on that date (computed, no job). |
| `DELETE /api/documents/{id}/patient-hold` | `CLINICAL_WRITE` | → `DocumentDTO`; `DOCUMENT_HOLD_RELEASED` |
| `GET`, `PUT /api/settings/portal` | `SETTINGS_MANAGE` | the §16.2 switches (the desk code is write-only: the GET returns `selfArrivalCodeSet: true/false`) |

`ArrivalRowDTO.portal` = `{ "hasAccount": true, "assurance": "BASIC", "verificationRequested": true }`; new notice
`PORTAL_VERIFICATION_REQUESTED` (never a reason: it never flips a row to `CHECK`).

Invite URL: `{frontend-base-url}/portal/invite#t=<token>` — the token is in the **fragment**, so it reaches no server
log. The QR encodes that URL and is rendered in the browser.

## 19. Phase 2 — policy, audit, notifications, state machines

### 19.1 Staff permissions and rows

`PORTAL_INVITE` (ADMIN, PHYSICIAN, NURSE, RECEPTION — reception pending §29 Q8) and `PORTAL_MANAGE` (ADMIN), appended
after `HEALTH_CARD_CAPTURE` in `Permission`; `RolePermissions`, the `MeControllerTests` lists, the web union,
`ROLE_PERMISSIONS` and the role-matrix grid follow.

| Method | Pattern | Permission | Roles | Insert after |
|---|---|---|---|---|
| GET | `/api/patients/*/portal-access` | `PATIENT_READ` | ALL | `POST /api/patients/*/contact-confirmation` |
| POST | `/api/patients/*/portal-invite` | `PORTAL_INVITE` | ALL | previous |
| POST | `/api/patients/*/portal-access/verify` | `PORTAL_INVITE` | ALL | previous |
| POST | `/api/patients/*/portal-access/lock` | `PORTAL_MANAGE` | ADMIN_ONLY | previous |
| POST | `/api/patients/*/portal-access/unlock` | `PORTAL_MANAGE` | ADMIN_ONLY | previous |
| PUT | `/api/documents/*/patient-hold` | `CLINICAL_WRITE` | CLINICAL | `POST /api/documents/*/delete` |
| DELETE | `/api/documents/*/patient-hold` | `CLINICAL_WRITE` | CLINICAL | previous |
| GET | `/api/settings/portal` | `SETTINGS_MANAGE` | ADMIN_ONLY | `PUT /api/settings/previsit` |
| PUT | `/api/settings/portal` | `SETTINGS_MANAGE` | ADMIN_ONLY | previous |

All are under prefixes already in the web allow-list.

### 19.2 `PortalAccessPolicy`

`config/security/PortalAccessPolicy`: an ordered list of `Rule(HttpMethod, pattern, Auth, Section, boolean stepUp)`
with `Auth ∈ { NONE, ENROLMENT, SESSION }`; one row per endpoint of §18.2–18.4; anything unlisted under
`/api/portal/**` is denied. `T/security/PortalMatrix` + `PortalPolicyTests` exercise every row as: no cookie (401 for
`SESSION` rows), a `BASIC` session, a `VERIFIED` session, a `VERIFIED` session without step-up (403
`STEP_UP_REQUIRED` on step-up rows), **another patient's** `VERIFIED` session (404 on every `{pid}` row), a locked
account (401), a staff JWT (401), a non-GET without the CSRF header (403).

### 19.3 Messages sent by the portal

They are **not** outbox notifications: they are sent at once through the existing senders (`SenderRegistry`), from a
new `Services/portal/PortalMessenger`, with texts in `Services/portal/PortalMessages` (its own whitelist test:
placeholders `clinicName`, `firstName`, `code`, `link`, `clinicPhoneSentenceFr/En` only; no health information).
Channel switches in `ClinicSettings` are respected (`CHANNEL_DISABLED`). Each send writes `PORTAL_CODE_SENT` (detail:
`purpose=SIGN_IN; channel=SMS`). Texts are placeholders until [PO]/translator sign-off.

| Message | fr-CA | en-CA |
|---|---|---|
| Code (SMS / e-mail body) | `{clinicName} : votre code est {code}. Il expire dans 10 minutes. Ne le partagez avec personne.` | `{clinicName}: your code is {code}. It expires in 10 minutes. Do not share it with anyone.` |
| Code (subject) | `{clinicName} – Votre code de connexion` | `{clinicName} - Your sign-in code` |
| Invite | `{clinicName} : Bonjour {firstName}, voici votre invitation à Mon dossier, valide 72 heures : {link}` | `{clinicName}: Hi {firstName}, here is your invitation to My file, valid for 72 hours: {link}` |
| Invite (subject) | `{clinicName} – Votre accès à Mon dossier` | `{clinicName} - Your access to My file` |
| Notice: account created | `{clinicName} : un accès en ligne à votre dossier vient d'être créé. Si ce n'est pas vous, communiquez avec la clinique{clinicPhoneSentenceFr}.` | `{clinicName}: online access to your file was just created. If this was not you, contact the clinic{clinicPhoneSentenceEn}.` |
| Notice: sign-in details changed | `{clinicName} : vos coordonnées de connexion ont été modifiées. Si ce n'est pas vous, communiquez avec la clinique{clinicPhoneSentenceFr}.` | `{clinicName}: your sign-in details were changed. If this was not you, contact the clinic{clinicPhoneSentenceEn}.` |
| Notice: identity confirmed | `{clinicName} : votre identité a été confirmée. Tout votre dossier est maintenant accessible dans Mon dossier.` | `{clinicName}: your identity was confirmed. Your whole file is now available in My file.` |
| Notice (subject) | `{clinicName} – Avis de sécurité` | `{clinicName} - Security notice` |

### 19.4 State machines

**Invite**: `ISSUED ──redeemed with the right birth date + code──▶ USED` · `ISSUED ──expiry (10 min QR / 72 h
message) | 5 failures | newer invite──▶ DEAD`.

**Account**: `(none) ──link enrolment | invite without identity method──▶ ACTIVE/BASIC ──staff verify──▶
ACTIVE/VERIFIED`; `(none) ──invite with identity method──▶ ACTIVE/VERIFIED`; `ACTIVE ──10 failed sign-ins | staff
lock──▶ LOCKED ──staff unlock──▶ ACTIVE`; `any ──patient deleted | staff close (phase 3: death)──▶ CLOSED`.
`VERIFIED` never drops back to `BASIC`.

**Challenge**: `OPEN ──right code──▶ CONSUMED` · `OPEN ──5 wrong codes | 10 minutes──▶ DEAD`.

**Session**: `ACTIVE ──15 min idle | 12 h | sign-out | revoke-all | lock──▶ ENDED`; step-up is a timestamp valid
10 minutes.

**Document for the patient**: `VISIBLE ──clinician sets hold (until, reason)──▶ HELD ──date reached | release──▶
VISIBLE`; a deleted document is never visible.

## 20. Phase 2 — frontend

### 20.1 Routes

`W/app-routing.module.ts`: add **before the shell route**
`{ path: 'portal', loadChildren: () => import('./components/portal/portal.module').then(m => m.PortalModule) }`.
Inside `PortalModule` (own layout component `PortalShellComponent`, no staff shell):

| Path | Component | Guard |
|---|---|---|
| `portal/sign-in` | `PortalSignInComponent` (identifier → code; « Utiliser une clé d'accès » when supported) | — |
| `portal/invite` | `PortalInviteComponent` (token from `location.hash`, removed with `history.replaceState`; birth date → channel → code) | — |
| `portal` | `PortalHomeComponent` | `portalAuthGuard` (calls `GET /portal/me`; 401 → `/portal/sign-in`) |
| `portal/visits`, `portal/visits/:appointmentId` | list; pre-visit steps reusing the `pq-step-*` components | guard |
| `portal/answers`, `portal/answers/:id` | list; read-only `app-questionnaire-form` | guard |
| `portal/messages` | thread (pattern of `patient-messages`) | guard |
| `portal/profile` | details, preferences, card line | guard |
| `portal/medical`, `portal/documents` | only when the section is in `profiles[].sections` | guard |
| `portal/journal`, `portal/download`, `portal/security` | | guard |
| `portal/**` | redirect to `portal` | |

The app-level `**` → `/dashboard` redirect never sees `/portal/*` because the portal module has its own wildcard.

### 20.2 Rules

- `I18nService.boot()` early return covers `/q/` **and** `/portal`; the portal uses its own record pairs
  `portal-auth.i18n.ts` and `portal-file.i18n.ts` (fr/en, namespaces `signIn.*`, `invite.*`, `home.*`, `visits.*`, `answers.*`,
  `messages.*`, `profile.*`, `medical.*`, `documents.*`, `journal.*`, `download.*`, `security.*`, `stepUp.*`,
  `errors.*`), added to `dictionaries.spec.ts` `PAIRS`; no `t` pipe and no shared staff component that uses it.
- Classes `.pp-*` in a new `S/portal.css` (18 px base, 48 px controls, 640 px column, tokens only, AA contrast);
  if a glass surface is used, its rule and fallback are in the same file. Works at 390 px: one column, tiles stacked.
- `W/Services/PortalApi.service.ts`: all calls to `${environment.apiUrl}/portal/...` with `withCredentials: true` and
  `X-Portal-CSRF` on writes. `/portal/*` is **not** in `staffApiAllowedList`; a spec runs the real staff interceptor
  with a throwing `StaffAuth` and proves no token is requested. `auth.config.ts` and its 21-entry spec are unchanged.
- Home for an elderly user: the next visit in large type, then big tiles with a word and an icon each; a `BASIC`
  account sees the banner « Pour voir tout votre dossier, faites confirmer votre identité à votre prochaine visite »
  with the button « Demander la confirmation »; sections not available are not shown at all.
- Step-up: a dialog « Pour votre sécurité, entrez le code que nous venons de vous envoyer » (or the passkey prompt)
  opened by a `403 STEP_UP_REQUIRED`, then the original action is retried once.
- Sign-in page says the same sentence for every identifier: « Si un compte existe, un code vient d'être envoyé. »
- Empty and error states: every list has an empty text; `401` → sign-in with « Votre session a expiré »; `404` on a
  section → home; network error → « Réessayer »; the clinic phone is on every error screen.
- WebAuthn through the browser API (`navigator.credentials`), no client library.
- Link page: the `done` screen of `/q/:code` gains « Créer mon accès à Mon dossier » when the session allows it
  (new member `previsit.canEnrol` of `PrevisitSummaryDTO`), with the channel choice and the code field.

### 20.3 Staff side

| Where | Change |
|---|---|
| Patient file (`PatientFileModule`, scope `patientFile`, keys `pf.portal.*`) | card « Mon dossier en ligne »: status chip (none / basic / verified / locked), last sign-in, « Inviter » (`*appCan="'PORTAL_INVITE'"`: QR dialog with a 10-minute countdown, or « Envoyer par courriel / texto »; optional select « Identité vérifiée par »), « Identité vérifiée » for a `BASIC` account, « Verrouiller » (`PORTAL_MANAGE`) |
| Documents tab | per document, for `CLINICAL_WRITE`: « Retenir pour le patient jusqu'au … » (date + reason) and « Libérer »; a held document shows a neutral chip « Retenu jusqu'au … » |
| Arrivals row | notice chip `chip.reason.PORTAL_VERIFICATION_REQUESTED` (Online access to confirm / Accès en ligne à confirmer); fix panel: select « Identité vérifiée par » + button « Confirmer »; never blocks « Marquer l'arrivée » |
| Settings | card « Mon dossier » with the §16.2 switches, each with the line « Décision du responsable de la protection des renseignements requise » |

## 21. Phase 2 — work packages, acceptance criteria, end-to-end script

| Package | Owns (create unless "edit") | Depends on | Acceptance (summary) |
|---|---|---|---|
| **P2-BE-0 contract** (first) | `R/…/V9__patient_portal.sql`; entities and repositories for the six tables under `M/Models/portal/`, `M/Repositories/portal/`; edit `PatientDocument`, `ClinicSettings`, `Permission`, `RolePermissions`, `AuditAction`, `AuditResource`, `AccessPolicy`, `PhiCrypto` (`keyedHash`); `M/config/security/PortalAccessPolicy.java`; `M/Services/portal/PortalRules.java`; DTO records `M/Models/Dto/portal/*`; edit `ArrivalRowDTO` (`portal` type); edit `T/security/AccessMatrix`, `MeControllerTests`, `AccessPolicyCoverageTests` (skip `/api/portal/`), `MigrationTests`, `IntegrationTest`; create `T/security/PortalMatrix.java` | 1B | migration applies on H2 and PostgreSQL; `keyedHash` labels give different outputs; `blindIndex` output unchanged for existing rows |
| **P2-BE-A auth** | edit `M/config/SecurityConfig.java` (chain, CORS), `PublicRateLimitFilter`; `M/config/security/PortalSessionFilter.java`; `M/Services/portal/PortalSessionService`, `PortalChallengeService`, `PortalAccountService`, `PortalMessenger`, `PortalMessages`; `M/controller/portal/PortalAuthController`, `PortalEnrolController`, `PortalMeController`, `PublicPortalEnrolController`; tests `PortalAuthTests`, `PortalEnrolTests`, `PortalPolicyTests`, `PortalPolicyCoverageTests`, `PortalMessagesTests`; edit `SecurityTests` | BE-0 | `auth/code` answers 202 with equal bodies and near-equal time for a known and an unknown identifier; a code works once; 5 wrong codes kill the challenge; the cookie has the five attributes; idle and absolute expiry (clock); staff JWT → 401 on portal, portal cookie has no effect on `/api/patients`; non-GET without CSRF → 403; `portal_enabled = false` → 404 everywhere; under-18 link enrolment → `SEE_RECEPTION`; invite: wrong birth date and unknown token give byte-identical 404s; tokens, codes and sessions are never stored in clear (assert on table contents) |
| **P2-BE-B passkeys** (optional, after A) | `pom.xml` (one WebAuthn server library, lead approves), `M/Services/portal/PortalPasskeyService`, `M/controller/portal/PortalPasskeyController`, tests | BE-A | registration needs step-up; assertion signs in and sets step-up; a cloned-counter assertion is refused; relying-party id = host of `aftercare.frontend-base-url` |
| **P2-BE-C file API** | `M/Services/portal/PortalAccess.java` (the resolver), `PortalFileService`, `PortalJournalService`; `M/controller/portal/PortalFileController`; edit `M/Services/PrevisitService.java` (portal entry without the birth-date step); tests `PortalFileTests`, `PortalJournalTests` | BE-0 | another patient's id → 404 on every route; `BASIC` → 403 on verified sections; switches off → 404; the journal never contains a `sub` or a `detail` (assert on raw JSON, including a seeded reveal with a reason); every read writes one audit row with the portal actor; held document: list shows `held`, content → 404 |
| **P2-BE-D export** | `pom.xml` (one PDF library, lead approves), `M/Services/portal/PortalExportService`, `FhirBundleBuilder`, `M/controller/portal/PortalExportController`, tests | BE-C (`PortalAccess`) | step-up required; the bundle validates structurally (resource types, references resolve inside the bundle); switched-off sections are absent; nothing is written to disk; `PORTAL_EXPORTED` written |
| **P2-BE-E staff side** | `M/controller/PortalStaffController`, `M/Services/portal/PortalInviteService`; edit `DocumentService`, `DocumentController`, `DocumentDTO`, `SettingsController`, `ClinicSettingsService`, `ArrivalService`, `DeskStateCalculator`; tests `PortalStaffTests`, `DocumentHoldTests` | BE-0 | RECEPTION can invite and verify, cannot lock; under-14 → not eligible; a second invite kills the first; the QR URL is returned once and holds the token only in the fragment; hold longer than 30 days → 400; the arrivals row shows the notice only after a verification request |
| **P2-BE-X self-arrival** (optional) | `M/Services/SelfArrivalService`, `M/controller/PublicSelfArrivalController`, `M/controller/portal/PortalSelfArrivalController` (own files; its `PortalAccessPolicy` row is already added by BE-0), tests | BE-C, 1B | §18.4 rules; no staff click needed; refused cases answer one code; 3 wrong desk codes → `SEE_RECEPTION` |
| **P2-FE-0 contract** (first) | edit `W/app-routing.module.ts`, `W/i18n/i18n.service.ts` (boot skip), `W/i18n/dictionaries.spec.ts`, `fe-aftercare-web/src/styles.css`; create `S/portal.css`, `W/models/portal.model.ts`, `W/Services/PortalApi.service.ts` (+ spec incl. the no-staff-token proof), `W/components/portal/portal.module.ts` with `PortalShellComponent` and `portalAuthGuard`, two record files `W/components/portal/portal-auth.i18n.ts` (`signIn.*`, `invite.*`, `security.*`, `stepUp.*`, `errors.*`) and `portal-file.i18n.ts` (the other namespaces), each created with one key and both registered in `PAIRS`; **afterwards the first belongs to P2-FE-A and the second to P2-FE-B** | — | `/portal` loads outside the staff shell without a staff login; the initial bundle is unchanged within noise |
| **P2-FE-A auth pages** | `W/components/portal/auth/**`, `portal-auth.i18n.ts`; edit `W/components/patient-questionnaire/**` (enrol button) | FE-0 | flows of §18.2; the invite token is read from the fragment and removed from the address bar; same sentence for every identifier; 390 px and 1440 px screenshots |
| **P2-FE-B portal sections** | `W/components/portal/file/**`, `portal-file.i18n.ts` | FE-0 | only `sections` are shown; `403 STEP_UP_REQUIRED` opens the dialog and retries once; empty and error states; AA; 390 px |
| **P2-FE-C staff side** | `W/components/patient-file/portal-card/**`, the documents tab component, `W/components/front-desk/**`, `W/components/settings/**`, `W/models/me.model.ts`, `W/testing/fixtures.ts`, `W/testing/role-matrix.spec.ts`, `W/i18n/dict/core.*`, `patient-file.*`, `pages.*`, `front-desk.*`, `W/shared/status.ts` | — | §20.3; buttons per role; `i18n:check` 0; budget |

End-to-end script, phase 2 (setup: reset; as ADMIN switch on pre-visit, `portal_enabled`,
`portal_self_enrol_enabled`; `LoggingEmailSender` prints codes in the API log — local profile only):

| # | Who | Action | Expected |
|---|---|---|---|
| 1 | Patient (Jean, link) | finish the pre-visit, then « Créer mon accès à Mon dossier », choose courriel | « Code envoyé à j•••@e•••.com » |
| 2 | Patient | enter the code from the log | lands on `/portal`; tiles: Visites, Mes réponses, Messages, Mes coordonnées; banner about confirming identity |
| 3 | Patient | open « Qui a consulté mon dossier » by URL `/portal/journal` | redirected home (section not available) |
| 4 | Patient | « Demander la confirmation » | banner changes to « Demande envoyée » |
| 5 | RECEPTION | Arrivals: Jean's row shows « Accès en ligne à confirmer »; expand, choose « Pièce avec photo », « Confirmer »; then mark the arrival | chip gone; arrival was never blocked |
| 6 | Patient | reload | tiles now include Qui a consulté, Télécharger (and Dossier médical / Documents only if the admin switched them on) |
| 7 | Patient | « Qui a consulté » | rows with « Dev Reception », role, « a consulté la liste des rendez-vous », « a confirmé votre identité »; own actions as « Vous »; no technical identifier anywhere |
| 8 | Patient | « Télécharger » → FHIR | step-up dialog; after the code a `.json` file downloads; a second download within 10 minutes asks nothing |
| 9 | Patient | sign out; sign in with an unknown e-mail | same sentence as for a known one; no code in the log |
| 10 | RECEPTION | Marie's file → « Inviter » → QR | QR with a countdown; opening the URL on another device asks the birth date, then a code |
| 11 | NURSE | Marie's documents: hold one until next week with a reason | Marie's portal (verified, documents on) shows « Un document sera disponible le … » |
| 12 | ADMIN | switch `portal_enabled` off | `/portal` shows « Service non offert »; `/api/portal/me` → 404 |
| 13 | Anyone | send a staff dev token to `/api/portal/me`; send the portal cookie to `/api/patients` | 401 and 401 |

---

# PHASE 3 — Sharing, representatives, correction requests, visibility

## 22. Phase 3 — scope

### 22.1 What ships

| Area | Content |
|---|---|
| Patient-granted access « personne de confiance » | A `VERIFIED` adult chooses a person, sections and an end date; the person creates **their own** account; revocable at once; every access by the delegate appears in the patient's journal |
| Desk-assisted grant | For a patient without a smartphone or account: staff enter the delegate and the sections, a code goes to the **patient's own** phone or e-mail on file, the patient reads it out, staff type it. About 30 seconds, only on the patient's request |
| Legal representatives « représentant légal » | Recorded by an administrator: parent or tutor of a child under 14 (art. 23), tutor or mandatary of an incapable adult (art. 26), parent of a 14–17 only with a recorded art. 24 opinion, need-limited caregiver (art. 22 + C.c.Q. art. 15). Type, date and review date of the document are recorded; **no image** |
| Transitions | Nightly job: parental access ends on the 14th birthday; dated grants expire; everything ends when the file is marked deceased |
| Requests | « Demander une correction » and « Demande officielle d'accès » from the portal → a list for the privacy officer with the 30-day date (art. 32, 34 [V]) |
| Visibility | Clinician notes: shown to the patient only when a clinician released that note (switch `portal_show_notes`, default off); settings card for all portal section switches |

Two delegation kinds, never merged:

| | `PATIENT_GRANTED` | `LEGAL_REPRESENTATIVE` |
|---|---|---|
| Created by | the patient (portal, step-up) or staff with the patient's code (desk-assisted) | staff with `PORTAL_MANAGE` (ADMIN), never RECEPTION |
| For | capable adult 18+; 14–17 only if `delegation_minor_enabled` (default off, [PO]) | bases `PARENT_UNDER_14`, `TUTOR`, `MANDATARY`, `ART_24_OPINION`, `CARE_CONSENT_ART_22` |
| Scopes | any subset of `VISITS`, `MESSAGES`, `ANSWERS`, `MEDICAL`, `DOCUMENTS`, `DOWNLOAD` | all six for `PARENT_UNDER_14`, `TUTOR`, `MANDATARY`; chosen by the administrator for `ART_24_OPINION` and `CARE_CONSENT_ART_22` |
| Never delegable | `JOURNAL`, `PROFILE` writes, sharing management, security, requests | same (journal for a tutor or mandatary: [PO], default no) |
| Duration | end date required; default 90 days, maximum 12 months; renewable | until `review_at`, the 14th birthday (`PARENT_UNDER_14`), or staff end it |
| Ends | patient revokes; delegate renounces; expiry; death; account closed | staff end it; 14th birthday; death; `representation_block` (DPJ, art. 23) |

### 22.2 Needs the privacy officer before `delegation_enabled` is switched on

1. Whether a 14–17 patient may grant access (RAMQ reportedly forbids it in the Carnet santé [S]); default off.
2. How an art. 24 opinion (after consulting the minor, and the DPJ where applicable) is recorded and by whom; which
   information is excluded (art. 24 al. 2).
3. What evidence of representation is kept (this spec: type, date, review date, who checked; no image).
4. How a 14–17 patient's confidential care is kept out of what a parent sees (messages, notifications, journal).
5. Whether the desk-assisted grant (a code read out by the patient) is a sufficient record of consent.
6. Whether a tutor or mandatary sees the access journal.
7. The deceased flag and the after-death regime (art. 27–31): this spec only ends all access; requests go to the
   privacy officer.
8. Note release: rule for older notes, third-party content (art. 20), who may release [CL].
9. Wording of the delegate invitation (it must not name the patient in a message that may reach the wrong person).

## 23. Phase 3 — data model and migration V10

File: `R/db/migration/common/V10__delegated_access.sql`.

| Table | Columns | Constraints / indexes |
|---|---|---|
| `portal_delegations` | `id`, `patient_id NOT NULL`, `delegate_account_id` (null until accepted), `delegate_name VARCHAR(120) NOT NULL`, `kind VARCHAR(24) NOT NULL`, `basis VARCHAR(24) NOT NULL`, `scopes VARCHAR(120) NOT NULL` (comma-separated, validated in Java), `status VARCHAR(10) NOT NULL`, `starts_at`, `expires_at`, `review_at DATE`, `document_type VARCHAR(40)`, `document_date DATE`, `note VARCHAR(500)`, `created_by VARCHAR(255) NOT NULL` (actor string), `created_by_name VARCHAR(255)`, `created_at`, `ended_at`, `ended_by VARCHAR(255)`, `end_reason VARCHAR(24)`, `version BIGINT DEFAULT 0 NOT NULL` | CHECKs: kind (`PATIENT_GRANTED`,`LEGAL_REPRESENTATIVE`); basis (`CONSENT`,`PARENT_UNDER_14`,`TUTOR`,`MANDATARY`,`ART_24_OPINION`,`CARE_CONSENT_ART_22`); status (`PENDING`,`ACTIVE`,`ENDED`); end_reason (`REVOKED`,`RENOUNCED`,`EXPIRED`,`AGE_14`,`DECEASED`,`STAFF_ENDED`,`BLOCKED`,`DECLINED`); indexes on `patient_id`, `delegate_account_id` |
| `portal_delegation_invites` | `id`, `delegation_id NOT NULL`, `token_hash VARCHAR(64) NOT NULL`, `identifier_hash VARCHAR(64) NOT NULL`, `identifier_enc VARCHAR(1024)` (cleared on use), `channel VARCHAR(8)`, `expires_at` (7 days), `used_at`, `failures INTEGER DEFAULT 0 NOT NULL` | `uk_delegation_invites_token UNIQUE (token_hash)` |
| `privacy_requests` | `id`, `patient_id NOT NULL`, `account_id`, `kind VARCHAR(16) NOT NULL`, `text VARCHAR(2000) NOT NULL`, `received_at NOT NULL`, `due_at DATE NOT NULL` (received + 30 days), `status VARCHAR(10) NOT NULL`, `closed_at`, `closed_by_sub`, `closed_by_name`, `outcome VARCHAR(16)`, `outcome_note VARCHAR(1000)` | CHECKs: kind (`ACCESS`,`RECTIFICATION`); status (`OPEN`,`CLOSED`); outcome (`GRANTED`,`PARTIAL`,`REFUSED`); index on `(status, due_at)` |

Altered: `patients` + `deceased_at DATE`, `representation_block BOOLEAN DEFAULT FALSE NOT NULL`; `care_notes` +
`patient_visible_at`, `patient_visible_by_sub VARCHAR(255)`, `patient_visible_by_name VARCHAR(255)`; `clinic_settings` +
`delegation_enabled BOOLEAN DEFAULT FALSE NOT NULL`, `delegation_minor_enabled BOOLEAN DEFAULT FALSE NOT NULL`,
`portal_show_notes BOOLEAN DEFAULT FALSE NOT NULL` (reset list of `IntegrationTest` again).

Constraints re-created with all V9 values plus — audit actions: `DELEGATION_GRANTED`, `DELEGATION_ACCEPTED`,
`DELEGATION_ENDED`, `REPRESENTATIVE_RECORDED`, `REPRESENTATIVE_ENDED`, `PRIVACY_REQUEST_RECEIVED`,
`PRIVACY_REQUEST_CLOSED`, `NOTE_VISIBILITY_CHANGED`, `PATIENT_DECEASED_SET`; audit resources: `DELEGATION`,
`PRIVACY_REQUEST`.

## 24. Phase 3 — API, policy, audit, notifications, state machines

### 24.1 Portal endpoints (`PortalAccessPolicy` rows; `{pid}` resolved as in phase 2)

| Endpoint | Who | Request → response |
|---|---|---|
| `GET /api/portal/patients/{pid}/delegations` | `SELF`, `VERIFIED` | → `[ { id, kind, basis, delegateName, scopes, status, startsAt, expiresAt, endedAt, endReason } ]` (representatives are listed read-only) |
| `POST /api/portal/patients/{pid}/delegations` | `SELF`, `VERIFIED`, step-up | `{ "delegateName", "delegateIdentifier" (e-mail or mobile), "scopes": ["VISITS","MESSAGES"], "expiresAt": "2027-02-24" }` → `201`; `400` (empty scopes, date not within 12 months); `409 INVALID_STATE` (switch off, patient under 18 and minors not enabled, more than 5 active grants). Creates `PENDING` + invite; sends the delegate invitation; `DELEGATION_GRANTED`, detail `scopes=…; until=…` |
| `POST /api/portal/patients/{pid}/delegations/{id}/revoke` | `SELF` | → `200`; effective at once (the resolver checks status on every request); `DELEGATION_ENDED`, `reason=REVOKED`; notice to the delegate |
| `POST /api/portal/delegations/accept` | any session | `{ "token" }` → `200 PortalMeDTO` (the patient now appears in `profiles` with `relation: "DELEGATE"` and the granted `sections`). The session's verified identifier must equal the identifier the patient entered, else `404`. `DELEGATION_ACCEPTED` |
| `POST /api/portal/enrol/delegation`, `…/delegation/code`, `…/delegation/verify` | none → enrolment | same three steps as the invite flow of §18.2 for a person **without** an account: token → code to the identifier the patient entered → a delegate-only account (`patient_id` null, `created_via = DELEGATE`, `BASIC`) that has already accepted |
| `POST /api/portal/delegations/{id}/renounce` | the delegate | → `200`; `reason=RENOUNCED` |
| `GET /api/portal/patients/{pid}/requests`, `POST …/requests` | `SELF` (any assurance) | `{ "kind": "RECTIFICATION", "text": "…" }` (10–2000 characters) → `201 { id, kind, receivedAt, dueAt, status }`; `PRIVACY_REQUEST_RECEIVED` |
| `GET /api/portal/patients/{pid}/notes` | `MEDICAL` scope, `portal_show_notes` | released notes only: `[ { notedAt, authorName, authorRole, text } ]` |

Delegate URL: `{frontend-base-url}/portal/delegation#t=<token>` (fragment). A delegate's `sections` never contain
`JOURNAL` or `PROFILE` writes; a delegate with `DOWNLOAD` exports only the delegated sections.
`PortalAccess.resolve` order: own patient → active delegation with the section, `starts_at ≤ now < expires_at`,
patient not deceased, not blocked, and for `PARENT_UNDER_14` the patient is still under 14 **at request time**
→ otherwise 404.

### 24.2 Staff endpoints and rows

| Method, pattern | Permission | Roles | Request → response |
|---|---|---|---|
| `GET /api/patients/*/delegations` | `PATIENT_READ` | ALL | → the list of §24.1 plus `createdByName`, `documentType`, `documentDate`, `reviewAt` (no identifiers) |
| `POST /api/patients/*/delegations/desk-grant/start` | `PORTAL_INVITE` | ALL (reception [PO]) | `{ delegateName, delegateIdentifier, scopes, expiresAt, channel }` → `202 { grantId, sentTo (masked, the **patient's** contact) }`; `NO_RECIPIENT` when the patient has no contact on file |
| `POST /api/patients/*/delegations/desk-grant/confirm` | `PORTAL_INVITE` | ALL | `{ grantId, patientCode }` → `201` delegation (`PENDING`, invite sent to the delegate); `422 CODE_INVALID`; audit `DELEGATION_GRANTED`, detail `desk-assisted` |
| `POST /api/patients/*/representatives` | `PORTAL_MANAGE` | ADMIN_ONLY | `{ basis, delegateName, delegateIdentifier, documentType, documentDate, reviewAt, scopes?, note }` → `201`; `REPRESENTATIVE_RECORDED`, detail `basis=TUTOR` (never the document content); `409 INVALID_STATE` for `PARENT_UNDER_14` on a patient aged 14+ or with `representation_block` |
| `POST /api/patients/*/representatives/*/end` | `PORTAL_MANAGE` | ADMIN_ONLY | `{ reason }` → `200`; `REPRESENTATIVE_ENDED` |
| `POST /api/patients/*/deceased` | `PORTAL_MANAGE` | ADMIN_ONLY | `{ date }` → `200`; ends every delegation and closes the account; `PATIENT_DECEASED_SET` [PO] |
| `PUT /api/notes/*/patient-visibility` | `CLINICAL_WRITE` | CLINICAL | `{ "visible": true }` → `CareNoteDTO`; `NOTE_VISIBILITY_CHANGED` |
| `GET /api/privacy-requests` | `PORTAL_MANAGE` | ADMIN_ONLY | `?status=OPEN` → page, soonest `dueAt` first |
| `POST /api/privacy-requests/*/close` | `PORTAL_MANAGE` | ADMIN_ONLY | `{ outcome, note }` → `200`; `PRIVACY_REQUEST_CLOSED` |
| `GET`, `PUT /api/settings/sharing` | `SETTINGS_MANAGE` | ADMIN_ONLY | the three V10 switches |

`/api/privacy-requests` is the **only new staff prefix of the whole spec**: the package that adds it also adds
`/privacy-requests` and `/privacy-requests/*` to `staffApiAllowedList` and updates the exact-list assertion in
`auth.config.spec.ts` (21 → 23 entries).

### 24.3 Messages (`PortalMessages`, placeholders until [PO]/translator)

| Message | fr-CA | en-CA |
|---|---|---|
| Delegate invitation | `{clinicName} : une personne souhaite vous donner accès à son dossier en ligne. Pour accepter, d'ici 7 jours : {link}` | `{clinicName}: someone would like to give you access to their online file. To accept, within 7 days: {link}` |
| To the patient: access granted | `{clinicName} : un accès à votre dossier en ligne a été accordé. Si ce n'est pas vous, communiquez avec la clinique{clinicPhoneSentenceFr}.` | `{clinicName}: access to your online file was granted. If this was not you, contact the clinic{clinicPhoneSentenceEn}.` |
| To the patient and the delegate: access ended | `{clinicName} : un accès à un dossier en ligne a pris fin.` | `{clinicName}: an access to an online file has ended.` |
| Desk-grant code (to the patient) | `{clinicName} : pour autoriser l'accès demandé à l'accueil, donnez ce code à la réception : {code}. Si vous n'avez rien demandé, ne le donnez pas.` | `{clinicName}: to authorise the access requested at the front desk, give this code to reception: {code}. If you did not ask for this, do not share it.` |

### 24.4 Job and state machines

`DelegationTransitionJob` (nightly 02:30 Toronto, job lock `delegation-transition`, actor
`system:delegation-transition`): ends `PARENT_UNDER_14` rows whose patient is 14 today or older (`AGE_14`), `ACTIVE`
rows past `expires_at` (`EXPIRED`), `PENDING` rows whose invite expired (`DECLINED`), all rows of deceased patients
(`DECEASED`); writes `DELEGATION_ENDED` per row and sends the "access ended" notice. The resolver enforces the same
rules at request time, so the job is bookkeeping, not the guard.

**Delegation**: `PENDING ──delegate accepts──▶ ACTIVE ──revoke | renounce | expiry | 14th birthday | death | staff
end | block──▶ ENDED`; `PENDING ──invite expired | patient cancels──▶ ENDED`. `ENDED` is final (a renewal is a new row).

**Privacy request**: `OPEN ──administrator closes with an outcome──▶ CLOSED`. `due_at` is shown in red glyph + word
(« En retard ») after the date; nothing is closed automatically (silence is a refusal in law, art. 34 [V] — the
administrator must see it).

**Note visibility**: `HIDDEN (default) ──clinician releases──▶ VISIBLE ──clinician hides──▶ HIDDEN`.

## 25. Phase 3 — frontend

| Where | Change |
|---|---|
| `portal/sharing` (new, `SELF` + `VERIFIED`) | list of people with access (name, sections in words, « jusqu'au … », « Retirer l'accès » — one tap, then an undo toast is **not** offered: revocation is immediate and stated); form « Donner accès à un proche »: name, courriel or cellulaire, one tick box per section with a plain sentence each, end date (default 90 days); a summary screen before sending |
| `portal/delegation` | token from the fragment; sign in or create an account; « Vous avez maintenant accès au dossier de {prénom} » |
| Portal header | when `profiles.length > 1`: a selector « Dossier de : … »; the chosen profile is in the route (`/portal/p/:pid/...` — the phase-2 routes gain the optional `p/:pid` prefix, default = own patient) |
| `portal/requests` | two buttons « Demander une correction », « Demande officielle d'accès »; a text area; the list of past requests with « Réponse attendue au plus tard le … » |
| `portal/medical` | « Notes de l'équipe » list when `portal_show_notes` is on; otherwise the sentence « Les notes cliniques ne sont pas affichées ici. Vous pouvez en faire la demande officielle. » |
| Patient file (staff) | card « Accès des proches »: list; « Partager avec un proche (à l'accueil) » wizard (delegate, sections, date → code field « Code donné par le patient »); for `PORTAL_MANAGE`: « Inscrire un représentant légal » (basis select, document type and date, review date), « Mettre fin » |
| Notes (staff) | per note for `CLINICAL_WRITE`: toggle « Visible par le patient » with the chip « Partagée avec le patient » |
| Settings (`SETTINGS_MANAGE`) | tab « Demandes » (privacy requests, soonest due first) and the sharing switches |

Own i18n records `portal-sharing.i18n.ts`; staff keys `pf.delegation.*`, `pf.notes.visibility.*` (`patientFile`),
`settings.requests.*`, `settings.sharing.*` (`pages`). Sections are always described in words, never codes.

## 26. Phase 3 — work packages, acceptance criteria, end-to-end script

| Package | Owns | Acceptance (summary) |
|---|---|---|
| **P3-BE-0 contract** (first) | V10; entities and repositories; enum and constraint additions; `AccessPolicy` + `AccessMatrix` + `PortalAccessPolicy` + `PortalMatrix` rows; `ClinicSettings`, `IntegrationTest`, `MigrationTests`; DTO records | migration applies; matrix green except handler coverage |
| **P3-BE-A resolver and patient-granted** | edit `M/Services/portal/PortalAccess.java`; `DelegationService`, `PortalDelegationController`, delegate enrolment endpoints, `PortalMessages` additions, tests | a delegate sees exactly the granted sections and 404 elsewhere; revocation takes effect on the next request; an expired grant gives 404 without the job having run; a delegate never gets `JOURNAL`; every delegate read writes an audit row with `delegate:account:{id}` and the patient's journal shows it by name; minors blocked unless the switch is on |
| **P3-BE-B staff side** | `DelegationStaffController`, `RepresentativeService`, desk-grant flow, `deceased`, `DelegationTransitionJob`, tests | RECEPTION cannot record a representative (403); `PARENT_UNDER_14` refused at 14+; the job ends parental access on the 14th birthday (clock test) and the resolver already refuses that morning; desk grant needs the patient's code; no document content is stored |
| **P3-BE-C requests and notes** | `PrivacyRequestService`, `PrivacyRequestController` (staff + portal), note visibility in `NoteService` / `NoteController` / `CareNoteDTO`, portal notes endpoint, settings endpoints, tests | `due_at` = received + 30 days in the business zone; only ADMIN lists and closes; an unreleased note is absent from the portal and from the export |
| **P3-FE-A portal sharing** | `W/components/portal/sharing/**`, `portal-sharing.i18n.ts`, the profile selector in `PortalShellComponent`, `p/:pid` routing | flows above; a delegate cannot reach the sharing or security pages of the patient; 390 px |
| **P3-FE-B staff and requests** | patient-file delegation card, notes toggle, settings tabs, `W/auth.config.ts` + `auth.config.spec.ts` (the two new entries), `Services/PrivacyRequest.service.ts`, dictionaries | role visibility; the allow-list spec lists exactly 23 entries; `i18n:check` 0 |

End-to-end script, phase 3 (setup: phase-2 state with Marie `VERIFIED`; ADMIN switches `delegation_enabled` on):

| # | Who | Action | Expected |
|---|---|---|---|
| 1 | Marie | Portal → « Partager avec un proche » → name « Zzz-Test Fille », her e-mail, sections Visites + Messages, 90 days | step-up, then « Invitation envoyée »; the row shows « En attente » |
| 2 | Delegate | open the link from the log, create an account with the code | « Vous avez maintenant accès au dossier de Marie »; tiles: Visites, Messages only |
| 3 | Delegate | try `/portal/p/{marie}/medical` and `/journal` | redirected home (404 from the API) |
| 4 | Marie | « Qui a consulté » | « Zzz-Test Fille — a consulté vos rendez-vous » |
| 5 | Marie | « Retirer l'accès » | the delegate's next click shows « Cet accès a pris fin » |
| 6 | RECEPTION | Jean's file → « Partager avec un proche (à l'accueil) », fill, « Envoyer le code au patient »; type the code from the log | grant created; RECEPTION sees no « Inscrire un représentant légal » button |
| 7 | ADMIN | record a `PARENT_UNDER_14` representative on a test child « Zzz-Test Enfant » born 13 years and 364 days ago; advance the clock one day (test) or wait | access works today, ends on the birthday; the list shows « Fin : 14 ans » |
| 8 | Marie | « Demander une correction », text | « Réponse attendue au plus tard le … (30 jours) »; ADMIN sees it under Settings → Demandes |
| 9 | NURSE | release one note of Marie; ADMIN switches `portal_show_notes` on | Marie sees that note only |

---

## 27. Staff workload check

"Before" is the application as it is today (2026-11-26); "after" is this spec. Keystrokes count typed characters;
"scan" is one scanner trigger.

| Staff step | Before | After |
|---|---|---|
| Note that a patient with an appointment has arrived | Not possible in the product (paper or memory) | 3–4 letters + Enter, or scan + Enter (phase 1A) |
| Same, on a return visit with the card on file | — | scan + Enter; nothing else is asked when the row is « Prêt » |
| Find a patient's file from the desk | Patients (1 click) + type the name + « Ouvrir » (1 click) | type in the box + Shift+Enter |
| Create a patient at the desk | 2 clicks to open the drawer, **8 mandatory fields** (first name, last name, e-mail, phone, gender, city, province, postal code), 1 click to save | Enter on « Nouveau patient », **3 fields** (2 when the birth date is read from the card), Enter |
| Put the NAM on the file | Reception cannot. A nurse: open file → Medical → edit (3 clicks) + 12 characters + save | 0 extra: the scan that found the patient stores it (or 12 typed characters once) |
| Card expiry | Not recorded; discovered at the counter | 4 digits + Enter once per card life (4 to 8 years [S]), skippable; 0 when the patient declared it at home (1B) |
| Walk-in for a known patient | Appointments → New (2 clicks), pick the patient in a select of all patients, type, specialty, date and time (must be in the future, so "now" is refused), duration, save: about 6 inputs + 3 clicks | Enter on the search result, 2 pre-filled selects, Enter |
| Check for an existing file before creating | Manual search, nothing warns | Automatic; 1 Enter on « Utiliser ce dossier » |
| Questionnaire missing at arrival | Open the appointment (2 clicks), regenerate or send the link (1–2 clicks) | Expand the row (1 click) + 1 click; from 1B a QR the patient scans |
| Ask "have your contact details changed?" and update | Spoken; on a change: open file, edit drawer, type, save (about 4 clicks + typing) | 0 when the patient confirmed at home; 1 click « Appliquer » when they proposed a change; 1 optional click « Confirmé » otherwise (1B) |
| Record contact consent | Open file → contact preferences → choose → save (about 4 clicks) | 1 click on the row, or 0 when the patient answered at home (1B) |
| Confirm attendance by phone the day before | A call per patient | 0 for patients who tapped « Oui, je serai là »; the chip says so (1B) |
| Undo a wrong arrival | — | Ctrl+Z within 6 s, or 1 click on the row all day |
| Mark a self-arrival as seen | — | 0: self-arrival sets the real timestamp (phase 2, optional) |
| Create a patient account | — | 0 by default (the patient does it from the link); desk invite: 1 click + scan by the patient (phase 2) |
| Confirm identity for the whole file | — | 1 select + 1 click, once per patient, only for patients who asked, at an arrival that is already happening |
| Hold a document from the patient | — | 0 by default; exception: a date and a reason by a clinician |
| Family access for a patient without a smartphone | Paper authorisation | About 30 seconds at the desk, only on request (phase 3) |
| Privacy requests | Paper, 30-day clock tracked by hand | A list with the due date (administrator only) |
| New things reception must watch | — | None: no inbox, no pop-up; states are chips on the row they already look at; the list refreshes itself every 20 s |
| One-time costs | — | Plug in a USB scanner (keyboard mode, Enter suffix); learn one screen with one box; the admin enters settings once |

Steps that this spec **adds** and why they are accepted: the Enter that records an arrival (it replaces paper and is
also the search and the card capture); the optional expiry (once per card); « Appliquer » on a proposed contact change
(replaces a spoken question and a four-click edit); the identity confirmation (once per patient, optional).

## 28. Deliberately not built

| Not built | Why |
|---|---|
| A new `ARRIVED` appointment status | D2 |
| Storing or uploading a card image, camera frame or raw barcode payload; OCR | Hard rule; CAI position [V]; OCR is about 2 MB and its output must be proofread |
| Camera barcode scanning, 2D-code field parser | Symbology and payload unpublished [S]; test real cards of both generations first. Later option: lazy self-hosted `zxing-wasm` (its default wasm location is a public CDN and must be overridden) |
| NAM check-digit rejection, "valid with RAMQ", live eligibility, card sequence number | No public algorithm; no access to the RAMQ service [S]; necessity (art. 13) |
| Deriving sex or gender from the NAM; matching its letters to the current name | Wrong by design (X marker, birth surname) [V] |
| NAM as identifier, login factor or anything on a public page; unique constraint on it | A-29 art. 9.0.0.1; existence oracle; infant on a parent's card |
| Patient merge | Irreversible across audit, documents, messages; needs its own spec. Overrides are audited |
| Card outcome codes, fees, receipts, RAMQ refund forms | Not a billing product; the post-2023 rule is unverified |
| Kiosk, shared tablet, names on a waiting-room display, ticket numbers, geofencing | Hardware, greeter, CSA/ASC B651.2, a [PO] rule for displays; phone-first covers more people |
| Mandatory pre-visit | Top patient complaint; harms exactly the elderly patient |
| Patient self-cancellation, reschedule, waitlist backfill, reply-to-confirm, no-show fee | No slot model (`clinician` is free text); recommended next project |
| Approval inbox for patient changes | It would be an inbox. Proposals appear only on the arrivals row |
| Passwords; Auth0, social or SAG sign-in for patients | Failure point for older patients; tells a third party who is a patient; SAG not known to be open to private vendors |
| Portal accounts under 14; self-enrolment under 18 | Art. 21 [V]; contact ownership for 14–17 undecided |
| Category-wide result delays | Ministry DSQ policy, not clinic law; only individual documented holds |
| Restriction of a named staff member (art. 7) as a toggle | It is a signed written notice with staff follow-up; goes through the privacy request list |
| After-death access | Separate regime (art. 27–31); access simply ends |
| WebSocket / SSE | Polling is enough for a desk and adds no infrastructure |
| Fast user switching at a shared desk PC | Needed for a truthful audit trail, but it is a staff-authentication project of its own (§30) |
| Server-side paging of the patients page and of the appointment form's patient select | Worth doing with the new search endpoint; separate change |

## 29. Open questions and the safe defaults chosen

None of these blocks phase 1A. The default is what the code does until someone decides otherwise.

**Owner**

| # | Question | Default in this spec |
|---|---|---|
| Q1 | May RECEPTION look a patient up by NAM, set a NAM on a file that has none and set the expiry (`HEALTH_CARD_CAPTURE`), without ever seeing, revealing, replacing or clearing it? | Yes. Without it the owner's request (card at check-in) cannot be met |
| Q2 | E-mail, phone, gender and address become optional for every patient | Yes |
| Q3 | A patient's contact change from a link is a proposal that staff apply with one click at the desk (not immediate) | Proposal |
| Q4 | Index key derived from `PHI_ENCRYPTION_KEY` (nothing to provision) or a separate `PHI_INDEX_KEY` | Derived |
| Q5 | Should reception land on Arrivals after login, and should Arrivals get its own top-bar item? | No to both; a pill under Appointments and a dashboard link |
| Q6 | Buy one recommended USB 2D imager per desk and test it with real cards of both generations (Caps Lock, keyboard layout) before printing the setup sheet | Typing works without it |
| Q7 | Accept the QR library (1B) and, in phase 2, one WebAuthn and one PDF library | 1B falls back to copy and send; passkeys and PDF are separate packages |
| Q8 | May RECEPTION invite patients to the portal and confirm identity (`PORTAL_INVITE`)? | Yes, pending the privacy officer |
| Q9 | Self-arrival with a static 4-digit desk code as the only presence check | Feature off |
| Q10 | Patient self-cancellation and waitlist as the next project | Not built |

**Privacy officer**

| # | Question | Default in this spec |
|---|---|---|
| P1 | Recording the NAM for care that is not publicly funded (LRSSS art. 13) | NAM always optional; « Pas de carte au dossier » is information, never a to-do |
| P2 | The masked NAM plus the birth date and sex reconstructs the number: shorten or drop the mask? | No new screen shows the mask; the existing clinical screen is unchanged and flagged |
| P3 | Collection notice (art. 14, six items) and consent wording; notice versioning | Pre-visit off; the notice step is hidden until a text is entered; every text is marked « à valider » |
| P4 | Who receives the visit link for a 14–17 patient; wording for under-14 (« pour votre enfant ») | No change from today |
| P5 | Retention of pre-visit rows, change requests, portal sessions, challenges, invites | Kept; secrets and proposed values are nulled when used |
| P6 | Patient journal: which events, list views shown or collapsed, staff roles shown | Portal off |
| P7 | Everything in §16.3 and §22.2 | Portal and sharing off |
| P8 | Expired-card guidance text (the patient pays and has one year to claim from RAMQ; exceptions [V Protecteur du citoyen]); the clinic's exact billing rule is unverified | No built-in text; the clinic writes its own in settings, marked « à valider avec votre agence de facturation » |
| P9 | Is each customer clinic an LRSSS « cabinet privé de professionnel »? | Assumed |

**Clinician**: questionnaire content stays a placeholder; which documents and notes patients see, and the maximum hold.

## 30. Risks

| Risk | Mitigation |
|---|---|
| A leak of the PHI key reveals both the NAMs and the index | Same exposure as today for the NAMs; the index adds nothing an attacker with the key does not already have. No key id or rotation exists for either (known limitation); rebuild procedure in §3.1.5 |
| The masked NAM is reconstructable with the birth date (existing weakness, verified in code) | D10 for every new DTO; P2 for the existing mask |
| Staff could test guessed NAMs through the lookup | Permission, 120 lookups per hour, one audit row per result, yearly access review (R-22.1 r.2 art. 7 [V]) |
| Wrong file picked for a common name | Birth date on every candidate; name matches never link automatically; `HEALTH_NUMBER_MISMATCH` stops the arrival; undo |
| A scan lands in the wrong field or is mangled by Caps Lock or the keyboard layout | Focus is always in the box; upper-case normalisation and shape validation; typing is an equal path; test before the setup sheet |
| `Patient` gains `@Version` | Every writer of `patients` runs in one transaction on a managed entity (check the seeder and `ContactPreferencesService` for detached saves); the full-replace `PUT` accepts a missing `version` |
| Relaxed `PatientDTO` creates files that cannot be notified | Notifications already skip with `NO_RECIPIENT`; the row shows « Aucun moyen de contact » |
| Longer link life also extends the message thread by a few hours | Bounded by the business day; closed statuses still end it |
| Reads still not audited after 1A: `GET /api/patients` (whole list), timeline, documents list, check-ins, alerts, follow-ups, contacts, care team, preferences, notifications, inbox, link reads | Out of scope here; `AuditService.recordListView` is built so those endpoints can adopt it. The patient journal (phase 2) must say it is not the official register |
| Audit growth from list views | One row per actor, patient and day |
| Birth date as the public check is weak (family knows it) | It opens only masked data, proposals and the patient's own consent; 5 tries; the whole file needs a verified account |
| Shared waiting-room address hits rate limits | Per-IP 120 per minute; identity failures do not charge the failure bucket; trusted proxies must be configured before pre-visit goes live |
| Rate limits are in memory per instance | The identity counter, code attempts and invite failures live in the database and are the real guards |
| Portal is a new attack surface | Separate chain, hashed opaque sessions, uniform responses, 404 for foreign patients, no PHI in URLs (tokens in fragments), step-up, switches default off, EFVP first |
| SMS code interception | Codes never unlock export or sharing without step-up on a session; security notice on the other channel |
| Cookie not sent because the API and the web app are on different sites | Deployment requirement stated in §18.1; `FRONTEND_BASE_URL` remains a known gap |
| A 14–17 patient's care leaks to a parent | No parental access after 14 without a recorded art. 24 decision; minors cannot self-enrol; phase 3 blocked on [PO] |
| Shared front-desk logins make `arrived_by` and the journal wrong | Organisational today; fix (fast user switching, auto-lock) before the journal is shown to patients |
| Placeholders shipped as final | Notice, consent, guidance, reminder wording and questionnaires are marked « à valider » in the settings UI and in this spec |
| Bundle budget (650 kB, 633.58 kB recorded) | Eager additions listed in §7.10; everything else lazy; the build number is part of each package report |
| Local seed changes only show on an empty database | Reset documented; `LocalProfileTests` pins the counts |
| Benefit unknown until used | Measure: seconds from first key to arrival, share of arrivals by card vs name, duplicates avoided, pre-visit completion (expect half to two-thirds at best [vendor figures only]), « Rien n'a changé » share, proposals applied |
