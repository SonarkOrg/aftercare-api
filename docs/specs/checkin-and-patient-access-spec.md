# Arrivals, health-card capture, pre-visit and patient access — implementation spec

Date: 2026-11-26. Revised 2026-11-27 (r2: file ownership per phase, seed link for the pre-visit script, phase-2
package split). Revised 2026-11-27 (r3: resolves the secretary, security-privacy and feasibility critiques; phase 1 is
cut into **1A "arrive by name"**, **1B "card and new patient"** and **1C "pre-visit"**, each its own migration and its
own integration gate; migrations renumbered V7–V11; resolution log in Appendix A, rejected points in Appendix B).
Status: accepted design, nothing implemented yet. Branch for all work: `claude/determined-cray-fucw4d` in
both repos. Subagents never commit or push; the lead verifies live and commits.

This spec merges three designs (front-desk-first, patient-first, risk-first). It is written so that mid-level engineers
can implement the work packages of §9, §11.7, §15, §21 and §26 **in parallel without talking to each other**: the
contract in this file is the only shared interface. If the code and this file disagree on an existing name, the code
wins (check it); if two packages disagree on a new name, this file wins.

Research tiers used below: **[V]** verified from a primary source, **[S]** search-snippet only, **[PO]** decision owed by
the privacy officer, **[CL]** by a clinician, **[OW]** by the owner. Sources: `docs/research/front-desk-pain-points.md`,
`docs/research/health-card-and-patient-access.md` and the fact-checks recorded in the `CLAUDE.md` journal.

Abbreviations for paths: `M/` = `aftercare-api/src/main/java/com/aftercare/aftercareapi/`, `T/` =
`aftercare-api/src/test/java/com/aftercare/aftercareapi/`, `R/` = `aftercare-api/src/main/resources/`, `W/` =
`fe-aftercare-web/src/app/`, `S/` = `fe-aftercare-web/src/styles/`.

**Phase order is strict**: 1A → 1B → 1C → 2 → 3. Each phase starts only after the previous phase's integration gate
passed and was committed; each phase's contract package (`-0`) runs alone first, then its other packages run in
parallel. Migrations: 1A = V7, 1B = V8, 1C = V9, phase 2 = V10, phase 3 = V11 (nothing has been pushed, so the
numbers are free; `MigrationTests` follows each phase).

## Contents

1. Decisions (what was taken from which design, what was rejected)
2. Vocabulary and scope by phase
3. Cross-phase rules (NAM handling, identity levels, audit actors, error body)
4. Phase 1A — arrive by name: data model and migration V7
5. Phase 1A — API
6. Phase 1A — policy, audit, state machines
7. Phase 1A — frontend
8. Phase 1A — seed data
9. Phase 1A — work packages and acceptance criteria
10. Phase 1A — end-to-end test script
11. Phase 1B — card and new patient (V8): model, API, policy, frontend, packages, script
12. Phase 1C — pre-visit: data model (V9) and API
13. Phase 1C — policy, audit, notifications, state machines
14. Phase 1C — frontend
15. Phase 1C — work packages, acceptance criteria, end-to-end script
16. Phase 2 — patient account and portal v1: scope and switches
17. Phase 2 — data model and migration V10
18. Phase 2 — API
19. Phase 2 — policy, audit, notifications, state machines
20. Phase 2 — frontend
21. Phase 2 — work packages, acceptance criteria, end-to-end script
22. Phase 3 — delegation, representatives, correction requests, visibility: scope
23. Phase 3 — data model and migration V11
24. Phase 3 — API, policy, audit, notifications, state machines
25. Phase 3 — frontend
26. Phase 3 — work packages, acceptance criteria, end-to-end script
27. Staff workload check
28. Deliberately not built (and deferred)
29. Open questions and the safe defaults chosen
30. Risks
- Appendix A — how the r3 critiques were resolved
- Appendix B — rejected critique

---

## 1. Decisions

Judging criteria: (1) removes work from the front desk, never adds it; (2) usable by patients including the elderly;
(3) privacy and legal safety in Quebec; (4) fits the existing code with minimal churn; (5) each phase shippable alone.

### 1.1 Taken

| # | Decision | From | Why |
|---|---|---|---|
| D1 | "Check-in" keeps meaning the daily follow-up answer. Reception uses **arrival / « arrivée »** (`arrival`), the patient's advance work is **pre-visit / « Préparer ma visite »** (`previsit`), the account area is **« Mon dossier »** (`portal`). | all three | `/api/check-ins`, `CheckInFeedService`, `FOLLOW_UP_CHECKIN` own the word. |
| D2 | Arrival is a **timestamp** (`appointments.arrived_at` + source + actor), not a new `AppointmentStatus`. | all three | A status would touch about 15 places (CHECK constraint, `OPEN_STATUSES`, metrics, reports, reminder job, `LocalProfileTests`, chips, board groups, `enum-values.ts`, `FIELD_MESSAGE_KEYS`). |
| D3 | **One box, one list**: a dedicated Arrivals screen with today's rows and a single scan-or-type box; Enter marks the highlighted **today** row arrived; a full keyboard map. | front-desk-first | Typing is the product, the scanner is an accelerator; no mode switch. |
| D4 | The Arrivals screen is the route **`/appointments/arrivals`**, a third view beside Day / Week (`?view=day|week`), in its own lazy module. No eighth top-bar item, no change of landing page; the Appointments item opens the view last used in this browser. | risk-first (route), front-desk-first (screen), secretary r3 | Stays under the existing "Appointments" nav item and the existing `/appointments/*` interceptor entry; a separate module gives disjoint file ownership. |
| D5 | **Undo, never confirm** for arrival and walk-in (6-second toast, `Ctrl+Z` / `⌘Z` **only while the box is empty**, otherwise it is ordinary text undo); « Annuler l'arrivée » stays on the row all day. | front-desk-first, r3 | A confirm is one blocking click per patient; a busy secretary is already typing the next name when the toast is up. |
| D6 | **Nothing blocks arrival** except a closed appointment or the wrong day. Card and file problems are chips on the row; every problem banner offers « Noter l'arrivée sans la carte ». | all three, r3 | The bad case is already 3–5 minutes [V thesis]. |
| D7 | Find-by-card uses a **keyed blind index** (`patients.health_number_hash`), not unique. Phase 1B. | all three | See §3.1.5. A child under one may be seen on a parent's card [V]; old duplicates must not break the migration. |
| D8 | All keyed hashes (card index, audit probe, later portal secrets) come from one **`PhiCrypto.keyedHash(label, value)`**, a key derived from the existing PHI key with a fixed label (no new secret to provision). | patient-first, r3 | Phase 1 must not wait on ops. Separate `PHI_INDEX_KEY` stays an owner question (§29 Q4). |
| D9 | One new permission **`HEALTH_CARD_CAPTURE`** (phase 1B) for all four roles: look up by NAM, set a NAM where none is on file (or replace a parent's card on an infant file, §11.3), set the expiry, undo its own attach within 10 minutes. Reveal, other replacements and clearing stay clinical. | patient-first, risk-first, r3 | Without it card capture at the desk is impossible. Explicit policy decision, §29 Q1. |
| D10 | **Reception never receives a NAM, not even masked.** Desk DTOs say `card.onFile`, `card.expiry`, `card.status`. From V8 the **stored** mask keeps only the last two characters (`•••• •••• ••12`). | risk-first, security r3 | The old mask (4 letters + 2 digits) plus the birth date and sex rebuilt the whole NAM, from the screen and from the database. |
| D11 | Quick patient = **first name, last name, date of birth**, with **phone visible and optional** and the consent question beside it. E-mail, gender and address become optional everywhere (`PatientDTO` relaxed too). Phase 1B. | patient-first, risk-first, secretary r3 | Nine mandatory fields are the largest desk cost in the code; the phone is what makes follow-up work. |
| D12 | Match before create (phase 1B): `409 POSSIBLE_DUPLICATE` on a **wider** rule (§11.3) and `409 HEALTH_NUMBER_IN_USE`, each overridable with one audited choice; a known duplicate can be **flagged in one click** (neutral chip, admin list, no merge). | risk-first, front-desk-first, secretary r3 | No silent second file; no hard block; the person who notices a duplicate can tell someone. |
| D13 | Reception cannot replace a different NAM that is on file (`409 HEALTH_NUMBER_MISMATCH`), **except** a parent's card recorded on an infant file (`PARENT_CARD_CHILD_UNDER_1`) by a number consistent with the infant's birth date. | front-desk-first, secretary r3 | A different number most often means the wrong file was picked; the infant case is the one legitimate desk replacement. |
| D14 | List views are audited **per patient, de-duplicated per (actor, patient, business day)**, in one batch insert. Appointment detail reads get `APPOINTMENT_VIEWED`. | front-desk-first | The hard rule says every read of a patient's data is audited; the batch avoids the recorded REQUIRES_NEW-per-row mistake. |
| D15 | `audit_events.actor_role` snapshot from V7 on, written **only** when the row's actor is the authenticated staff member (null for `system:*` and patient actors). | risk-first, feasibility r3 | The patient journal (phase 2) must show the role at the time, and must never show a staff role on a system row. |
| D16 | The appointment link stays usable **for the questionnaire and the pre-visit** until the end of the appointment's business day (was: until the start time). The **message thread** reached through that link keeps the start-time cut-off, and reminders are never sent at or after the start time. | front-desk-first, risk-first, security + feasibility r3 | A late patient and every walk-in need a working questionnaire; a photographed link must not open the thread all day. |
| D17 | Pre-visit **reuses the `APPOINTMENT` access link** and the `/q/{code}` page; no new link kind. New pre-visit API calls carry the code in the header **`X-Access-Code`**, never in the URL path. | all three, security r3 | Avoids changes in `usableLink` and the notification link gate; keeps the code out of access logs. |
| D18 | The NAM is **never typed or shown on a public page**; the public identity check is the date of birth in a POST body. NAM-shaped text is **rejected** in name and clinician fields by the server. | patient-first, risk-first, security r3 | Hard rules; A-29 art. 9.0.0.1; a scan typed into the wrong field must not become a plaintext name. |
| D19 | After the date of birth is accepted the browser holds a **30-minute session token in memory** (`X-Previsit-Session`); the token is hashed at rest and bound to the link id. | patient-first, front-desk-first | A forwarded or regenerated link must check again. |
| D20 | A wrong date of birth answers `422 IDENTITY_MISMATCH` with `attemptsLeft`; five failures lock the **pre-visit steps of that appointment** only. Staff can unlock it (« Débloquer la vérification en ligne », at most twice per appointment, audited). | patient-first, risk-first, r3 | The questionnaire, the messages and the desk path keep working; a locked patient who calls is not stuck. |
| D21 | A link holder can only **propose** an e-mail or phone change. Staff apply it with one action **only while the patient is at the desk today**; the action keeps the consent the patient gave in the same pre-visit, or asks it inline (« Appliquer · accepte les messages : Oui / Non »). Never two clicks, never a silent stop of messages. | risk-first, secretary + security + feasibility r3 | Link + birth date must not redirect future links and the thread; the old code path silently reset consent. |
| D22 | Attendance step: "Oui, je serai là" stamps `confirmed_at`; "Je ne peux pas venir" records **`cancel_requested_at`** (no status change) and the row shows « Annulation demandée » with one-click « Annuler le rendez-vous ». | patient-first, secretary r3 | Removes the call the old text caused; self-cancellation itself stays unbuilt (§28). |
| D23 | Helper mode ("Vous aidez un proche ?") is declared, stored (`completed_by_helper`), not verified; no chip for patients under 14 (a parent is the normal case). | patient-first, secretary r3 | The 75-year-old with a basic phone whose daughter helps. |
| D24 | Return visits collapse to one "Rien n'a changé" screen when contact details were confirmed in the last 12 months and the notice version is unchanged. | patient-first, front-desk-first | About 7 patients in 100 need a change. |
| D25 | "Prepared" = **an intake exists**. No new reminder; the second nudge (`PREVISIT_NUDGE`) is deferred (§28). | secretary + feasibility r3 | Patients who did the questionnaire must not get « il reste des étapes » messages. |
| D26 | Accounts are a **separate security world**: `/api/portal/**`, its own filter chain, opaque session, own policy table; staff tokens never work there and portal sessions never work on staff routes. | all three | `StaffContextFilter` treats every JWT as a staff candidate. |
| D27 | **Two assurance levels**: `BASIC` (self-created from the visit link + a code sent to the contact on file) and `VERIFIED` (after an in-person identity confirmation **bound to the account by a code the patient shows from Mon dossier**). | patient-first, security r3 | Staff must verify the person who controls the account, not whichever account is attached to the file. |
| D28 | **Step-up**: download, contact change and sign-in-method changes need a passkey assertion or a fresh code (under 10 minutes). | risk-first | SMS codes can be intercepted. |
| D29 | Sign-in is **one-time code first-class, passkey optional**; no passwords; no automatic lock from failed codes (only per-challenge attempts and send back-off). | all three, security r3 | A basic phone can receive a code; anyone who knows an e-mail must not be able to lock a patient out. |
| D30 | Clinical sections of the portal are behind **per-section switches** that default to off; clinician notes are not shown in v1. | risk-first, front-desk-first | Art. 17 holds and art. 20 masking need [CL]/[PO] rules. |
| D31 | Individual, documented, time-limited **document hold** with automatic release; no category-wide delay. | patient-first | Art. 17 al. 2 [V]; the 7-day rule is ministry DSQ policy, not clinic law. |
| D32 | Every portal read goes through one resolver (`PortalAccess.resolve(account, patientId, scope)`) and an account is a **person**, not a patient (`portal_accounts.patient_id` nullable). | risk-first | Phase 3 delegation adds rows, not rewrites. |
| D33 | Two delegation types, never merged: patient-granted « personne de confiance » and staff-recorded « représentant légal ». Desk-assisted grant only for a patient who is at the desk today. | all three, security r3 | Law differs for each; a desk grant must not be phishable by phone. |
| D34 | An optional `details` object on the error body carries `candidates`, `attemptsLeft`, `retryAfterSeconds` and `reason`. | this spec | The existing `ApiError` record has no room for them. |
| D35 | **Focus never leaves the box on its own.** Every other input of the desk screens runs the scan guard: a scanner burst never submits a form, the field gets its old value back and the number goes to the card line. | secretary + security r3 | At 8:00 the next card is already in the scanner. |
| D36 | A walk-in is created **without a questionnaire** when none is active for the chosen type and specialty (no link, no « Questionnaire manquant »). | secretary r3 | No dead end with the patient at the counter. |

### 1.2 Rejected

| Rejected | From | Why |
|---|---|---|
| "Arrive on scan" without Enter | front-desk-first | The Enter is the human check that the person matches the name and birth date shown. |
| Card outcome codes at arrival (`NOT_PRESENTED`, `EXCEPTION`, `NOT_REQUIRED`, keys 1–4) | front-desk-first | Extra keystrokes with no consumer. Replaced by one optional marker on arrived rows that need it (§11.3 card note). |
| NAM-derived candidates across all patients by surname letters | front-desk-first | The letters come from the birth surname [V]; candidates are limited to files without a NAM whose date of birth equals the date in the NAM. |
| Masked NAM on desk rows | front-desk-first, patient-first | D10. |
| Merge of duplicate files | risk-first | Irreversible across audit, documents and messages; a flag (D12) is built instead. |
| Staff lookup rate limit as a hard wall | risk-first (kept, softened) | 120 NAM lookups and 300 name searches per staff member per hour with a message that says how long to wait; name search keeps working when the card limit is hit. |
| Immediate contact write from a link | patient-first, front-desk-first | D21. |
| Uniform 404 for a wrong birth date | front-desk-first | D20. |
| Poster QR with a presence secret in the URL fragment | risk-first | A second page, localStorage and a rotation procedure. Self-arrival (phase 2, optional, off) uses a desk code that rotates daily. |
| Self-arrival in phase 1 | all three had it in their phase 2 | Not in the owner's phase-1 list; presence proof is an owner decision. |
| Patient self-cancellation, reschedule, waitlist | patient-first | No slot model; cut-off policy undecided. A cancel **request** is built (D22). |
| Category-wide result delays, notes in portal v1, accounts under 14, delegation by 14–17 | — | Law and [PO]/[CL] decisions, §28–29. |
| Kiosk, shared tablet, waiting-room display, OCR, card images, 2D-barcode parser, check-digit validation, RAMQ eligibility, Auth0 or SAG for patients | — | §28. |

---

## 2. Vocabulary and scope by phase

| Concept | Code name | API | Web route | French UI | English UI |
|---|---|---|---|---|---|
| Reception arrival | `arrival` | `/api/appointments/{id}/arrival` | `/appointments/arrivals` | Arrivées · « Marquer l'arrivée » · chip « Sur place » | Arrivals · "Mark arrived" · chip "Here" |
| Walk-in | `walkIn` | `/api/appointments/walk-in` | same screen | Sans rendez-vous | Walk-in |
| Health card | `healthCard` / `card` | `/api/patients/{id}/health-card` | — | Carte d'assurance maladie · numéro d'assurance maladie (NAM) | Health insurance card · health insurance number |
| Pre-check-in | `previsit` | `/api/public/previsit/**` (code in `X-Access-Code`) | `/q/{code}` (same page) | Préparer ma visite | Prepare my visit |
| Patient account area | `portal` | `/api/portal/**` | `/portal/**` | Mon dossier | My file |
| Patient-granted delegate | `delegation` (`PATIENT_GRANTED`) | `/api/portal/patients/{pid}/delegations` | `/portal/sharing` | Personne de confiance · Gestion des accès | Trusted person · Access management |
| Legal representative | `delegation` (`LEGAL_REPRESENTATIVE`) | `/api/patients/{id}/representatives` | patient file | Représentant légal | Legal representative |

French avoids gendered past participles on chips (« Sur place », not « Arrivé(e) »). « courriel », never "email".

| Phase | Ships | Migration | Patient-facing change | Go-live preconditions in production ([PO] = privacy officer decides, [OW] = owner) |
|---|---|---|---|---|
| **1A Arrive by name** | Arrivals screen with today's rows and a local name/date filter, arrival and undo, day-board and detail buttons, consent recorded in one click (row and appointment form), audit of appointment reads and list views, `actor_role`, link lifetime for the questionnaire | V7 | Only: the questionnaire link works until the end of the appointment day | [PO] « Décision du responsable : EFVP (LRSSS art. 106) ou exemption documentée » for the new list-view audit and the desk consent capture; [PO] verbal consent recorded by staff (P10); [OW] idle lock of the staff app (default 10 min, §30) |
| **1B Card and new patient** | Card capture by scanner or typing, NAM lookup, find-or-create, phone search, wider duplicate guard and flag, walk-in, family arrivals, card note, relaxed patient form, shortened stored mask | V8 | None | [PO] EFVP or documented exemption for the new NAM processing (blind index, reception lookup); [PO] P1; [OW] Q1; reception list access decided (§30 "stolen reception session") |
| **1C Pre-visit** | Identity step, attendance and cancel request, contact confirmation or proposal, card expiry, notice and consent, questionnaire, desk chips and one-click fixes, settings | V9 | New steps on `/q/{code}` **when the clinic switches `previsit_enabled` on** (default off) | [PO] EFVP including the SMS and e-mail providers (possibly outside Quebec) before `previsit_enabled`; notice and consent wording (the step is hidden until a text and version exist); P4 (14–17); `RATE_LIMIT_TRUSTED_PROXIES` configured |
| **2 Account + portal v1** | Portal security chain, code sign-in, passkeys, self-enrolment (basic), desk invite, bound identity confirmation (verified), access reset, read-only file, messages, access journal, download (PDF + FHIR), document holds; optional self-arrival | V10 | `/portal/**` when `portal_enabled` is on (default off) | **Everything** in §16.3, including individual staff accounts at the desk |
| **3 Sharing** | Patient-granted delegation, desk-assisted grant, legal representatives, transition job, correction and access requests, visibility settings (notes) | V11 | Sharing pages when `delegation_enabled` is on (default off) | **Everything**: §22.2 |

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
   (an infant may be on a parent's card [V]) — except as the safety condition of the infant replacement (D13).
4. **Encryption**: unchanged. `PhiCrypto.encrypt(normalized, patientId)` (AES-256-GCM, AAD `patient:{id}`) into
   `health_number_enc`; `HealthNumbers.mask` into `health_number_masked`. The row must exist before encryption: save,
   then encrypt, in one transaction. **From V8** `mask` returns `"•••• •••• ••" + last two characters` (14 characters,
   fits `VARCHAR(20)`); V8 rewrites the stored masks in SQL.
5. **Lookup column (justification)**. `health_number_enc` uses a random IV, so equal numbers give different
   ciphertexts and "find the file for this card" would mean decrypting every row on every scan. A bare SHA-256 is not
   acceptable either: the NAM space is small (letters from a name, a birth date, two digits), so a stolen table could
   be reversed by enumeration. The column is therefore a **keyed** hash:
   `PhiCrypto.keyedHash(label, value) = lowercase hex( HMAC-SHA-256( K(label), value ) )`, 64 characters, with
   `K(label) = HMAC-SHA-256( PHI key bytes, label )` computed once per label and cached in the `PhiCrypto` instance.
   `blindIndex(n) = keyedHash("aftercare/health-number-index/v1", n)`. Indexed, **not unique**. Written in the same
   transaction as `health_number_enc`, cleared with it. Never returned by any endpoint, never logged. It leaks only
   equality (two rows with the same NAM), which is the feature. With the shortened mask (point 4) a database-only
   reader can no longer rebuild a NAM from mask + birth date. Rebuild: `UPDATE patients SET health_number_hash =
   NULL` and restart (the backfill runner refills it).
6. **Masking**: the masked value is returned only where it is today (`PatientMedicalDTO`, clinical roles) and by the
   audited reveal. **No new DTO carries `healthNumberMasked`** (D10). Phase 2 shows the patient their own masked NAM
   at `VERIFIED` level only.
7. **Never logged, never in a URL**: every request record that carries a NAM overrides `toString` (pattern of
   `HealthNumberRequest`); log lines carry the patient id only; NAM lookups are `POST` with the value in the body;
   `Cache-Control: no-store` on responses of search, quick create and health-card.
8. **Web**: the NAM lives in a component field only; never in the URL, `localStorage`, `sessionStorage`, the page
   title or the console. The box is cleared as soon as the value is recognised; a NAM kept for a pending action is
   dropped after 2 minutes or on navigation. The patients page never writes a NAM-shaped term to `?q=`. In 1A (no
   card lookup yet) a NAM-shaped value in the box is cleared on Enter with the hint `fd.box.cardLater`.
9. **Optional and purpose-bound**: the NAM is never a key, a login factor or a public identity check. A clinic may
   only *require* the card for publicly funded services (A-29 art. 9.0.0.1 [V]) and may not keep it (art. 9.1 [V]);
   recording it for other care is a necessity question (LRSSS art. 13) for the privacy officer.
10. **Nothing else from the card is stored**: no image, no camera frame, no raw barcode payload, no sequence number.
    Expiry is stored as year and month. The UI says « format correct » and « expire MM-AAAA », never « valide »
    (no access to the RAMQ eligibility service [S]).
11. **Scan**: a scan is assumed to yield the NAM only. If a scanner sends a longer payload, the client takes the first
    substring matching `[A-Z]{4}\d{8}` that passes `isValidRamq` and discards the rest in memory. No field parser.
12. **NAM-shaped text in other fields** (from 1B): `HealthNumbers.looksLikeHealthNumber(s)` = `s` contains a match of
    `(?i)[A-Z]{4}\s?\d{4}\s?\d{4}`. The server answers `400 VALIDATION_FAILED`, message `looks like a health number`,
    for `firstName` and `lastName` (quick create, register, update) and `clinician` (appointment create, update,
    walk-in). The web scan guard (D35) is the first line; the server rule is the backstop.

### 3.2 Identity levels

| Level | Obtained by | Opens |
|---|---|---|
| L0 link | Possession of `/q/{code}` (today) | One questionnaire, appointment time and place, the message thread (until the start time), attendance confirmation, cancel request. Never names, contact values, NAM. |
| L1 link + birth date | L0 + date of birth in a POST body, 5 tries per appointment | Masked contact values; propose contact changes; own consent, language, channel; card expiry. For a patient aged 14–17 on the appointment date: card expiry only (contact and consent hidden until P4). |
| BASIC account | L1 + a code sent to a contact on file unchanged for 7 days (adults), or a desk invite | Visits, pre-visit, own answers, messages, own details. |
| VERIFIED account | BASIC + staff identity confirmation in person, bound to the account by a code shown in Mon dossier | Medical summary, documents, access journal, download, sharing (phase 3). |
| Step-up | Passkey assertion or a fresh code (< 10 min) on a VERIFIED or BASIC session | Download, contact change, sign-in methods, creating a delegation. |
| Staff | Existing JWT + `staff_members` | Unchanged, plus `HEALTH_CARD_CAPTURE` from 1B. |

### 3.3 Audit actor conventions

| Actor | `actor_sub` | `actor_name` | `actor_role` (new in V7) |
|---|---|---|---|
| Staff | JWT subject | staff display name | `ADMIN` / `PHYSICIAN` / `NURSE` / `RECEPTION` |
| Patient via link | `patient:link:{linkId}` | `Patient` | null |
| Patient via account | `patient:account:{accountId}` | `Patient` | null |
| Delegate via account | `delegate:account:{accountId}` | account display name | null |
| System | `system:contact-change`, `system:seed`, `system:hn-backfill`, `system:previsit-cleanup`, `system:delegation-transition` | null | null |

`actor_role` is written only when `actor.sub()` equals the subject of the current authentication **and** that
authentication has exactly one `ROLE_*` authority (prefix removed: `ROLE_RECEPTION` → `RECEPTION`); otherwise null. So
a `system:contact-change` row written inside a reception request has a null role. Check the authority prefix in
`StaffContextFilter` before writing this.

`detail` never carries a PHI value: field names, counts, modes, reasons from a closed list only.

### 3.4 Error body

Existing shape `{status, error, message, fieldErrors}`. New optional member **`details`** (object), serialised only when
present (`@JsonInclude(NON_NULL)` on the new record component), so every existing body is byte-for-byte unchanged.
Introduced in **1B** (1A needs no new error code).

New stable codes: `POSSIBLE_DUPLICATE` (409), `HEALTH_NUMBER_IN_USE` (409), `HEALTH_NUMBER_MISMATCH` (409),
`RATE_LIMITED` (429, existing code, new messages) in 1B; `IDENTITY_MISMATCH` (422), `PREVISIT_LOCKED` (423),
`IDENTITY_REQUIRED` (403), `PREVISIT_DISABLED` (409), `IDENTITY_UNAVAILABLE` (409), `NOT_AT_DESK` (409) in 1C;
`CODE_INVALID` (422), `NOT_VERIFIED` (403), `STEP_UP_REQUIRED` (403), `SEE_RECEPTION` (409, with `details.reason`),
`PORTAL_DISABLED` (404) in phase 2; `SCOPE_DENIED` is **not** used (a missing scope answers 404).

Two mechanisms, each for one purpose:
- **Guards that fire before any write** (duplicate 409s, mismatch, in-use, not-at-desk): throw `ApiException` with
  `details` (`ApiException.conflict(String error, String message, Map<String, Object> details)`).
- **Counters that must survive a failure** (identity tries, code tries, invite failures): the service **returns a
  result object and never throws** for the failure; the controller builds the error response. A thrown
  `ApiException` would roll the counter back.
- A response that needs a header (`429` with `Retry-After`) is built by the controller as a `ResponseEntity<ApiError>`
  from a result object; `ApiException` and `GlobalExceptionHandler` carry no headers.

---
# PHASE 1A — Arrive by name

The smallest useful desk: today's appointments in one list, one box that filters them by name or birth date, Enter
records the arrival, Ctrl+Z undoes it, and the two most common blockers (no consent, no questionnaire) are fixed from
the row in one click. No card, no patient creation, no new permission, no relaxed patient form, no new public
surface, no new clinic setting. Everything card-related is phase 1B (§11).

## 4. Phase 1A — data model and migration V7

File: `R/db/migration/common/V7__arrivals.sql` (portable subset: runs on PostgreSQL and on H2 in PostgreSQL mode).
Exact contents:

```sql
-- appointments: arrival is a timestamp, not a status
ALTER TABLE appointments ADD COLUMN arrived_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE appointments ADD COLUMN arrival_source VARCHAR(8);
ALTER TABLE appointments ADD CONSTRAINT appointments_arrival_source_check
    CHECK (arrival_source IN ('DESK', 'LINK', 'PORTAL'));
ALTER TABLE appointments ADD COLUMN arrived_by_sub VARCHAR(255);
ALTER TABLE appointments ADD COLUMN arrived_by_name VARCHAR(255);
ALTER TABLE appointments ADD COLUMN walk_in BOOLEAN DEFAULT FALSE NOT NULL;   -- stays false until 1B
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
    'APPOINTMENT_VIEWED','APPOINTMENT_LIST_VIEWED','APPOINTMENT_ARRIVED','APPOINTMENT_ARRIVAL_UNDONE',
    'ACCESS_LINK_ISSUED'));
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

Before writing the file, re-read the three existing CHECK lists in the baseline and V2–V6 and keep every existing value
(the lists above were copied from `AuditAction`, `AuditResource` and `ActivityKind` on 2026-11-26). `walk_in` is added
now so that `AppointmentDTO` and `AppointmentDetailDTO` change only once.

Entity changes (`ddl-auto=validate`, so names and lengths must match):

| Entity | New fields |
|---|---|
| `Appointment` | `Instant arrivedAt`; `@Enumerated(STRING) @Column(length = 8) ArrivalSource arrivalSource`; `@Column(length = 255) String arrivedBySub`; `@Column(length = 255) String arrivedByName`; `@Column(nullable = false) boolean walkIn` (`@Builder.Default = false`) |
| `AuditEvent` | `@Column(length = 20) String actorRole`; keep the existing 8-argument constructor and add a 9-argument one |

New enum `Enums/ArrivalSource { DESK, LINK, PORTAL }`. Extended enums: `AuditAction` += `APPOINTMENT_VIEWED`,
`APPOINTMENT_LIST_VIEWED`, `APPOINTMENT_ARRIVED`, `APPOINTMENT_ARRIVAL_UNDONE`, `ACCESS_LINK_ISSUED`; `AuditResource` +=
`APPOINTMENT`; `ActivityKind` += `APPOINTMENT_ARRIVED(TimelineCategory.APPOINTMENT)`,
`APPOINTMENT_ARRIVAL_UNDONE(TimelineCategory.APPOINTMENT)`. **No new `Permission` in 1A** (`MeControllerTests` is
untouched).

Shared pure helper (static, no Spring, no logging): `Services/DeskPatients.toDto(Patient p, LocalDate today)` builds the
`DeskPatientDTO` of §5.1 without decrypting anything; `ageYears` = full years at `today` (null without a birth date);
`contactMissing = blank(email) && blank(phone)`. It is the **only** place that constructs `DeskPatientDTO`, so a later
phase that appends a component edits this one method.

`AuditService` additions (same file, same conventions):

- every `append` also stores `actor_role` by the rule of §3.3.
- `@Transactional(propagation = REQUIRES_NEW) void recordListView(Actor actor, Collection<Long> patientIds, String detail)`:
  writes one `APPOINTMENT_LIST_VIEWED` / `APPOINTMENT` row per patient id **that this actor has not been logged for today**
  (business day of the injected clock), all in this one transaction with `saveAll`. "Already logged" is answered by an
  in-memory LRU set (max 20 000 keys of `sub|patientId|date`, plain `LinkedHashMap` with access order, synchronised)
  and, on a miss, by one query: `select e.patientId from AuditEvent e where e.actorSub = :sub and e.action =
  APPOINTMENT_LIST_VIEWED and e.occurredAt >= :startOfDay and e.patientId in :ids`. Empty `patientIds` → no row.
  `resource_id` is null. Never call it once per row. It is called from controllers **after** the read returned, never
  inside the read transaction.

## 5. Phase 1A — API

All bodies are JSON. Dates are `YYYY-MM-DD`; local date-times are `yyyy-MM-dd'T'HH:mm:ss` in America/Toronto (same as
`AppointmentDTO.scheduledAt`); instants are ISO-8601 with `Z`. Every response of §5.2–5.5 is sent with
`Cache-Control: no-store`. Staff paths are under `/api/patients…` and `/api/appointments…`, so the web allow-list
(`auth.config.ts`, 21 entries) and its spec **do not change**.

### 5.1 Shared shapes

```jsonc
// DeskPatientDTO — the only patient shape on desk endpoints. Never a NAM, never the mask (D10).
// 1B appends "card" and "possibleDuplicate" (§11.2); clients must accept members they do not know.
{ "id": 12, "firstName": "Marie", "lastName": "Tremblay", "dateOfBirth": "1968-04-12", "ageYears": 58,
  "contactMissing": false, "contactConsent": "GRANTED",            // UNKNOWN | GRANTED | WITHDRAWN (existing enum)
  "preferredChannel": "SMS", "language": "FR" }                     // existing enums; language may be null

// ArrivalRowDTO (Java record; 1B appends "cardNote" and "relatedAppointmentIds" at the end)
{ "appointmentId": 77, "scheduledAt": "2026-11-26T10:00:00", "durationMinutes": 30,
  "type": "PRE_OP_CONSULT", "clinician": "Dr Bouchard", "location": "Salle 2",
  "status": "READY", "walkIn": false,
  "patient": { /* DeskPatientDTO */ },
  "questionnaire": "RECEIVED",            // RECEIVED | MISSING (SCHEDULED with no intake); 1B adds NONE
  "linkUsable": true,                     // AppointmentService.linkUsable (§5.6)
  "arrival": { "arrivedAt": "2026-11-26T14:52:03Z", "source": "DESK", "byName": "Marc Pelletier" },   // or null
  "desk": { "state": "CHECK", "reasons": ["QUESTIONNAIRE_MISSING"], "notices": ["CONSENT_UNKNOWN"] },
  "previsit": null,                       // component typed Object in 1A, PrevisitRowDTO from 1C (null-compatible)
  "portal": null }                        // component typed Object in 1A, filled from phase 2
```

`specialty`, intake answers, flag texts and `flagCount` are **never** in `ArrivalRowDTO`, for any role: it is a
reception view. `status` is the existing appointment status (reception already receives it today).

`desk` is computed by `Services/DeskStateCalculator` (a pure class) so every screen agrees:

| `state` | When |
|---|---|
| `CLOSED` | status `CANCELLED`, `COMPLETED` or `NO_SHOW` |
| `ARRIVED` | open status and `arrived_at` set |
| `CHECK` | open status, not arrived, at least one **reason** |
| `GO` | open status, not arrived, no reason |

| Reason (flips to `CHECK`) | Condition (1A) |
|---|---|
| `QUESTIONNAIRE_MISSING` | status `SCHEDULED`, no intake, not `walkIn` |
| `CONTACT_MISSING` | no e-mail and no phone |
| `DOB_MISSING` | `date_of_birth` is null |

| Notice (information, never flips the state) | Condition (1A) |
|---|---|
| `CONSENT_UNKNOWN` | `contact_consent == UNKNOWN` and not `contactMissing` |

Reasons and notices are computed for `ARRIVED` rows too (the chips stay visible); they are empty for `CLOSED`.
Clients must ignore codes they do not know (later phases add some).

### 5.2 `GET /api/appointments/arrivals?date=YYYY-MM-DD` — `APPOINTMENT_READ`

`date` defaults to the current business day; exactly one day. Response `200`:

```jsonc
{ "date": "2026-11-26", "today": true, "serverTime": "2026-11-26T09:41:07",
  "counts": { "expected": 5, "toCheck": 2, "arrived": 3, "walkIns": 0, "closed": 2 },
  "rows": [ /* ArrivalRowDTO, by scheduledAt then appointmentId */ ] }
```

`expected` = `GO` + `CHECK`; `toCheck` = `CHECK`; `walkIns` = rows with `walkIn` (any state; 0 until 1B). One query
for the day's appointments (existing `findByScheduledAtGreaterThanEqualAndScheduledAtLessThan` with an
`@EntityGraph` on `patient` so the list does not issue one query per row), one for intakes (`findByAppointmentIdIn`).
Audit after the read: `audit.recordListView(actor, patient ids, "list=arrivals")`. Bad `date` → `400` (existing
type-mismatch handler).

### 5.3 `POST /api/appointments/{id}/arrival` — `APPOINTMENT_WRITE`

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

### 5.4 `DELETE /api/appointments/{id}/arrival` — `APPOINTMENT_WRITE`

`200` with the `ArrivalRowDTO`. Not arrived → `200` unchanged. `404` as above. `409 INVALID_STATE` when the status is
not open or the appointment is not today. Clears the four arrival columns. `recordChange`
`APPOINTMENT_ARRIVAL_UNDONE`; timeline `APPOINTMENT_ARRIVAL_UNDONE`, `Arrival undone` / `Arrivée annulée`.
(From 1B: `409 INVALID_STATE` `Walk-in arrival cannot be undone; undo the walk-in` on a walk-in, §11.3.)

### 5.5 `PUT /api/patients/{id}/contact-consent` — `PATIENT_WRITE`

Records the answer to « Accepte-t-il les messages de la clinique ? » in one click, without touching the channel or the
language (the existing `PUT …/contact-preferences` requires both, which a desk row does not have).

```jsonc
// request                                  // 200
{ "contactConsent": "GRANTED" }             { "contactConsent": "GRANTED" }
```

Order: body (`400 VALIDATION_FAILED`, field `contactConsent`, message `must be GRANTED or WITHDRAWN` for a missing,
`UNKNOWN` or unknown value — so `{}` answers 400 before the patient lookup) → patient (`404`). Written through a new
`ContactPreferencesService.setConsent(Long patientId, ContactConsent consent, Actor actor)` that sets the consent and
its `updated_at` / `updated_by_*` exactly as `update` does, and writes the existing `CONTACT_PREFERENCES_UPDATED` /
`PATIENT`, detail `contactConsent; via=desk`. Same value as stored → `200`, no write, no audit row.

The question text shown to staff is a placeholder until the privacy officer decides how verbal consent recorded by
staff is worded and documented (§29 P10).

### 5.6 Changes to existing endpoints

| Endpoint | Change |
|---|---|
| `GET /api/patients`, `GET /api/patients/{id}` | `PatientDTO` gains the **output-only** `contactConsent` (`PatientMapper.patientDTOToEntity` ignores it; `PUT` never changes it). Used by the appointment form (§7.9). |
| `GET /api/appointments`, `GET /api/patients/{id}/appointments` | `AppointmentDTO` gains, **appended at the end of the record**: `Instant arrivedAt`, `ArrivalSource arrivalSource`, `boolean walkIn`. After the read: `audit.recordListView(actor, patient ids, "list=schedule")`. |
| `GET /api/appointments/{id}` | `AppointmentDetailDTO` (a separate record that copies `AppointmentDTO` field by field in `AppointmentDetailDTO.from`) gains the same three fields; after the read `audit.recordAccess(actor, APPOINTMENT_VIEWED, patientId, APPOINTMENT, id, redacted ? "intake=redacted" : "intake")`. A 404 writes nothing. |
| `GET /api/appointments/metrics` | `AppointmentMetricsDTO` gains, appended: `int arrived` (open or completed appointments with `arrived_at`), `int walkIns`. Existing counters and `completionRate` keep their meaning. No audit (aggregate). |
| `POST /api/appointments/{id}/access-code` | allowed while the status is `SCHEDULED` **and `linkUsable`** (was "before `scheduledAt`"). Now audited: `recordChange` `ACCESS_LINK_ISSUED` / `APPOINTMENT`, resource id = appointment id, detail `source=regenerate`. |
| Link lifetime | `AppointmentService.linkUsable(Appointment a, Instant now, ZoneId zone)` replaces the two-argument method: open status **and** `now` is before the start of the day after the business date of `scheduled_at`. Callers pass `clock.getZone()`: `AccessLinkService` (line ~129), `NotificationDispatcher` (~268), `NotificationService` (~110). |
| Message thread through a link | `MessageService.openState` (~176) stops calling `linkUsable` and calls the new `AppointmentService.threadOpenViaLink(Appointment a, Instant now)` = open status **and** `now < scheduled_at` (exactly the old rule). The thread therefore closes at the start time as today, while the questionnaire stays usable (D16). The old two-argument `linkUsable` is removed so the compiler finds every caller. |
| Reminder after the start | `NotificationDispatcher.notApplicable`: an `APPOINTMENT_REMINDER` row is `NOT_APPLICABLE` when `now >= scheduled_at` (a retried or delayed reminder never arrives after the visit started). Manual sends (`send-link`) are not affected. |

Intake submission keeps its own rule (only from `SCHEDULED`, once).

## 6. Phase 1A — policy, audit, state machines

### 6.1 `AccessPolicy` rows

Rows, same row at the same index in `AccessPolicy.RULES` and `T/security/AccessMatrix.ROWS` (`ALL` for every row):

| # | Method | Pattern | Permission | Insert directly after |
|---|---|---|---|---|
| 1 | PUT | `/api/patients/*/contact-consent` | `PATIENT_WRITE` | `PUT /api/patients/*/contact-preferences` |
| 2 | GET | `/api/appointments/arrivals` | `APPOINTMENT_READ` | `GET /api/appointments/metrics` (so it is **before** `GET /api/appointments/*`) |
| 3 | POST | `/api/appointments/*/arrival` | `APPOINTMENT_WRITE` | `POST /api/appointments/*/send-link` |
| 4 | DELETE | `/api/appointments/*/arrival` | `APPOINTMENT_WRITE` | row 3 |

`AccessMatrixTests` sends `{}` to each path with `*` → `999999`; the handlers must answer, for an allowed role:
row 1 → 400; row 2 → 200; rows 3, 4 → 404. `AccessPolicyCoverageTests` fails until every row has a handler: it is the
phase gate, expected red between the contract package and the last handler package.

Explicit policy decision (hard rule "contact details or roles"): recording consent is allowed to every role that may
already edit contact preferences (`PATIENT_WRITE`, all four roles); it does not change where messages go.

### 6.2 Audit events

| Event | Resource | Written | Detail |
|---|---|---|---|
| `APPOINTMENT_LIST_VIEWED` | `APPOINTMENT` | arrivals list, schedule list, patient's appointment list; per patient, once per actor per business day | `list=arrivals` / `list=schedule` |
| `APPOINTMENT_VIEWED` | `APPOINTMENT` | appointment detail | `intake` / `intake=redacted` |
| `APPOINTMENT_ARRIVED`, `APPOINTMENT_ARRIVAL_UNDONE` | `APPOINTMENT` | in the write transaction | `source=DESK` |
| `ACCESS_LINK_ISSUED` | `APPOINTMENT` | « Nouveau lien » (access-code regeneration) | `source=regenerate` |
| `CONTACT_PREFERENCES_UPDATED` (existing) | `PATIENT` | desk consent | `contactConsent; via=desk` |

`recordChange` for writes (same transaction), `recordAccess*` from the controller after the read returned.
`T/controller/ConnectionPoolTests` gets a case proving the list audit works with a pool of one.

### 6.3 State machines

**Arrival** (per appointment, independent of `status`):

```
not arrived ──POST arrival (open status, today)──▶ arrived(DESK)
arrived ──DELETE arrival (open status, today)──▶ not arrived
any ──status → CANCELLED | COMPLETED | NO_SHOW──▶ closed (arrival columns are kept as history)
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
- **One view switch on both pages**: the `.pill-group` becomes three `<a class="pill-group__item">` links —
  `#view-day` (`routerLink="/appointments" [queryParams]="{view:'day'}"`), `#view-week` (`view:'week'`),
  `#view-arrivals` (`routerLink="/appointments/arrivals"`, shown with `*appCan="'APPOINTMENT_READ'"`) — with
  `aria-current="page"` on the current one. No `<button aria-pressed>` remains. `AppointmentsComponent` reads and
  writes `?view=day|week` (default `day`) instead of keeping the view only in component state.
- **Last view remembered** (per browser, not PHI): every view change writes `localStorage['aftercare.appts.view']` =
  `day | week | arrivals` (try/catch around every access). `/appointments` **without** `view` reads it: `arrivals` →
  `router.navigate(['/appointments/arrivals'], { replaceUrl: true })`; `week` → week view; anything else → day. So the
  top-bar « Rendez-vous » item opens Arrivals for a secretary who used it last. The landing page after sign-in does
  not change (§29 Q5).
- A `.card__link` « Arrivées du jour » on the dashboard appointments card (`#apptCard`).

### 7.2 Layout (v2, unchanged vocabulary)

`.page` → `.hero` (title « Arrivées », sub-line with the date and « mis à jour à 9 h 42 ») → `.kpis` (three `.kpi`
in 1A: Attendus · À vérifier · Sur place; 1B adds Sans rendez-vous) → `.toolbar` (the box `.search-pill.fd-box`, the
view links, `.toolbar__spacer`, button « Raccourcis ») → one `.card.card--list` with three groups: **Attendus** (`GO`
and `CHECK`, by time), **Sur place** (`ARRIVED`, latest arrival first), **Terminés** (`CLOSED`, collapsed `<details>`
like the day board). Rows reuse `article.row.row--expand.arow`. New classes are prefixed `.fd-` and live in the new
file `S/front-desk.css` (with their glass rule **and** the `@supports not (backdrop-filter)` fallback in the same
file). No coloured left border; chips through `shared/status.ts` (glyph + word); `var(--accent-grad)` for the primary
button; no hard-coded brand hex.

Row content: time (`tzDate`), `app-avatar`, name (link to the patient file), **age** (« 58 ans »; the full birth date
is shown only on the highlighted row and in the expanded panel, against shoulder-surfing at the counter), appointment
type (`enumLabel`), clinician; chips: desk chip (`deskChip`), then reasons (`reasonChip`), then at most two notices and
a `.count-pill` "+n"; right side: primary button « Marquer l'arrivée » (`.btn.btn--primary`,
`*appCan="'APPOINTMENT_WRITE'"`) or, when arrived, « Sur place depuis 9 h 21 » and a `.btn.btn--ghost` « Annuler
l'arrivée ». Expanding a row (`row--expand`) shows the fix panel (§7.5).

### 7.3 The box and the keyboard

One input `#arrival-box`: `type="text"`, `autocomplete="off"`, `autocapitalize="characters"`, `spellcheck="false"`,
`inputmode="text"`, never bound to the URL, never stored.

**Focus rule (D35)**: focus is in the box on load, after every action of the page, after a panel or popover closes,
and when a key is pressed while focus is on `body`. Code **never** moves focus from the box to another field; focus
leaves the box only when the user clicks or tabs into another control (a fix-panel button, a link), and returns to
the box when that control's action completes or its panel closes. Rows are never focus stops for the keyboard flow;
the highlighted row has class `is-active` and `aria-current="true"`, and a `p.sr-only[aria-live=polite]` line
announces the highlight (« Sélection : Marie Tremblay, 10 h, prêt »).

**Local filter** (`desk-search.ts`, pure, with spec), no request:
- Name: the text is split into tokens on whitespace, comma, hyphen and apostrophe; each token is normalised
  (`normalizeText` from `W/components/patients/patients.component.ts`, imported without moving it; upper-case) and the
  whole tokens `ST` and `STE` become `SAINT` and `SAINTE`. Each name on the row is split and normalised the same way
  into parts (« Gagnon-Tremblay » → `GAGNON`, `TREMBLAY`; « de la Tour » → `DE`, `LA`, `TOUR`; « Saint-Pierre » →
  `SAINT`, `PIERRE`), plus the joined form without separators (`GAGNONTREMBLAY`, `JEANFRANCOIS`). A row matches when
  **every** token is a prefix of at least one part or joined form of the first or last name. So `tremblay`,
  `st-pierre`, `jean fr` and `jeanfr` all find their row.
- Birth date: `AAAA-MM-JJ`, `JJ/MM/AAAA`, `JJ-MM-AAAA`, or `JJMMAAAA` (8 digits forming a real date not after today)
  → the row matches when the date of birth is equal. Two-digit years are not accepted (ambiguous).
- The first matching row in display order is highlighted.

| Key | Action |
|---|---|
| typing | filters today's rows (above) |
| `↑` `↓` | move the highlight across visible rows |
| `Enter` | highlighted **expected** row: arrive (§7.4). Highlighted arrived row: nothing; announces « Déjà sur place ». No highlighted row: nothing; the empty-filter state shows the link « Chercher dans tous les dossiers » (opens `/patients?q=<text>`, never for a NAM-shaped text). A NAM-shaped value (`extractNam` finds one): the box is cleared at once and the hint `fd.box.cardLater` « La lecture de carte arrive à la prochaine étape. Tapez le nom. » is shown; no request. |
| `Shift+Enter` | open the highlighted patient's file |
| `Esc` | close the open panel; otherwise clear the box |
| `Ctrl+Z` / `⌘Z` | **only when the box is empty and the undo toast is visible**: undo the arrival of the toast. Otherwise the browser's ordinary text undo (the handler does not `preventDefault`). |

There are **no single-letter shortcuts**: a name can start with any letter. The « Raccourcis » button opens a small
popover (`.menu-pop`) listing the table above.

### 7.4 Flows (what the client calls)

| Situation | Calls, in order | Result on screen |
|---|---|---|
| Name typed, row highlighted, Enter | `POST /appointments/{id}/arrival` | row moves to « Sur place »; toast « Arrivée de Marie T. notée · Annuler (Ctrl+Z) » for 6 s; box cleared and focused |
| Undo from the toast or the row | `DELETE /appointments/{id}/arrival` | row returns to « Attendus »; toast « Arrivée annulée » |
| Consent answered in the fix panel | `PUT /patients/{id}/contact-consent` | chip `CONSENT_UNKNOWN` disappears; the « Envoyer le lien » button becomes active (Oui) |
| « Envoyer le lien » | existing `app-send-link kind="appointment"` | existing behaviour |
| « Nouveau lien » | existing `POST /appointments/{id}/access-code` + `app-access-link` | copy field with the link |

Polling: `ArrivalService.list()` every 20 s while `document.visibilityState === 'visible'` and the page is not idle
(§7.6), paused while a request of the page is in flight or a panel is open, and once after each action. The highlight
follows the appointment id, so a row that moves groups never changes what Enter will do. A failed poll keeps the last
list and shows « Liste non actualisée depuis 9 h 42 » (`.banner.banner--warning`), never an empty list.

### 7.5 Fix panel of a row (expanded)

| Chip | Panel content | Uses |
|---|---|---|
| `QUESTIONNAIRE_MISSING` | When the patient's `contactConsent` is `UNKNOWN` and contact is not missing: first the line « Accepte les messages de la clinique ? » with « Oui » / « Non » **above** « Envoyer le lien » (which stays disabled until « Oui »; after « Non » the line reads « Messages refusés : utilisez « Nouveau lien » et donnez le lien au patient »). Then « Envoyer le lien » and, when `linkUsable` and status `SCHEDULED`, « Nouveau lien » that shows the copy field | `PUT …/contact-consent`; existing `app-send-link kind="appointment"`; existing `POST /appointments/{id}/access-code` + `app-access-link` |
| `CONSENT_UNKNOWN` | « Accepte-t-il les messages de la clinique ? » Oui / Non | `PUT …/contact-consent` |
| `CONTACT_MISSING`, `DOB_MISSING` | link « Ouvrir le dossier » to `/patients/{id}` (1B makes it open the edit drawer directly) | — |

Reception never keys questionnaire answers and still cannot see them.

### 7.6 Idle masking

After 5 minutes without `keydown`, `pointerdown` or `wheel` on the page, the Arrivals page adds `.fd-locked` to its
root: the rows and the KPIs are blurred (`filter: blur(8px)`, `aria-hidden="true"`), a centred line « Écran masqué —
appuyez sur une touche pour continuer » is shown, and polling stops. The first key or pointer event removes the class
and runs one poll. Polling never asks the auth service for a new token by itself (it only goes through the normal
interceptor); with no poll running, an idle desk produces no traffic. The 5 minutes are a constant in
`front-desk/fd-idle.ts`. This masks the list only; an idle lock of the whole staff app is a go-live precondition
(§2, §30), not part of 1A.

### 7.7 States

| State | Display |
|---|---|
| Loading | three `.skeleton--kpi`, five `.skeleton--row` |
| No appointment today | `.card.empty`: « Aucun rendez-vous aujourd'hui » |
| Filter with no local row | « Aucun rendez-vous aujourd'hui pour « trem ». » + link « Chercher dans tous les dossiers » |
| List error (first load) | `.banner.banner--error` + « Réessayer » |
| Action error | `.banner.banner--error[role=alert]` with `ApiErrorsService.text(err, 'appts.error.arrive')`; the list reloads on 409 |
| Date other than today (`?date=`) | read-only list, no arrive buttons, banner « Les arrivées se notent le jour même. » |
| Offline / request failed | the box keeps its text; Enter retries (arrival is idempotent) |
| Idle | §7.6 |

### 7.8 390 px

KPIs wrap; the box is full width and sticks under the top bar; the view links scroll horizontally inside the toolbar;
each row becomes two lines (time + name; chips) with the primary button full width below (44 px high); the keyboard
popover button is hidden (`.hide-sm`); the toast is full width above the bottom safe area. Nothing overflows
horizontally.

### 7.9 Other existing screens (small, additive)

| Screen | Change |
|---|---|
| Day board `appointments.component.html` `#card` | for rows of **today** with an open status: « Marquer l'arrivée » (`.btn.btn--secondary.btn--sm`, id pattern `arrive-{id}`) in the `review`, `ready` and default branches, wrapped in `*appCan="'APPOINTMENT_WRITE'"`; when `arrivedAt` is set the row shows the chip « Sur place » and the row menu offers « Annuler l'arrivée ». No `window.confirm`. View links of §7.1. |
| `appointment-board.ts` | within each open group, arrived rows sort first; no new group. |
| `app-appointment-badge` | appends `arrivalChip(a)` when `arrivedAt` is set (a second small chip; `appointmentChip()` is untouched). |
| Appointment detail | `#arrive-appt` / `#undo-arrival` in `.btn-row.actions` (today, open status); arrival facts in the `dl.kv` (« Sur place depuis », « Noté par », source via `enum.arrivalSource.*`). |
| Dashboard `#apptCard` | arrived chip on rows; `.card__link` to `/appointments/arrivals`. |
| Appointment form (`W/components/appointment-form`, create mode only) | when the selected patient's `contactConsent` is `UNKNOWN`: a fieldset « Messages de la clinique » with three radios « Oui » / « Non » / « Pas encore demandé » (default). On save with « Oui » or « Non »: `PUT /patients/{id}/contact-consent` **first**, then `POST /appointments` (so the link message is not skipped for missing consent); if the consent call fails, nothing is created and the error is shown. With « Pas encore demandé » the form behaves as today. |

### 7.10 Shared web contract (owned by package P1A-FE-0; other packages code against these signatures)

`W/models/arrival.model.ts`:

```ts
export type DeskState = 'GO' | 'CHECK' | 'ARRIVED' | 'CLOSED';
export type ArrivalSource = 'DESK' | 'LINK' | 'PORTAL';
export interface DeskPatient { id: number; firstName: string; lastName: string; dateOfBirth: string | null;
  ageYears: number | null; contactMissing: boolean; contactConsent: ContactConsent;
  preferredChannel: NotificationChannel; language: Language | null }        // existing web types; reuse, do not redeclare
export interface ArrivalInfo { arrivedAt: string; source: ArrivalSource; byName: string | null }
export type PrevisitSummary = unknown;      // replaced in 1C
export type PortalSummary = unknown;        // replaced in phase 2
export interface ArrivalRow { appointmentId: number; scheduledAt: string; durationMinutes: number; type: AppointmentType;
  clinician: string | null; location: string | null; status: AppointmentStatus; walkIn: boolean; patient: DeskPatient;
  questionnaire: 'RECEIVED' | 'MISSING' | 'NONE'; linkUsable: boolean; arrival: ArrivalInfo | null;
  desk: { state: DeskState; reasons: string[]; notices: string[] };
  previsit: PrevisitSummary | null; portal: PortalSummary | null }
export interface Arrivals { date: string; today: boolean; serverTime: string;
  counts: { expected: number; toCheck: number; arrived: number; walkIns: number; closed: number }; rows: ArrivalRow[] }
```

`W/models/appointment.model.ts`: `Appointment` (and the detail type, if separate) gains `arrivedAt: string | null;
arrivalSource: ArrivalSource | null; walkIn: boolean`. `W/models/patient.model.ts`: `Patient` gains the read-only
`contactConsent?: ContactConsent` (optional so existing fixtures compile). `W/models/audit.model.ts`: the
`AuditAction` union **and** its value list gain the five 1A actions, `AuditResource` gains `APPOINTMENT`.
`W/models/timeline.model.ts`: the kind union gains `APPOINTMENT_ARRIVED`, `APPOINTMENT_ARRIVAL_UNDONE`.

Services (`providedIn: 'root'`, base `environment.apiUrl`, each with a spec using `expectOne`, method, body, `http.verify()`):

| File | Methods |
|---|---|
| `W/Services/Arrival.service.ts` (`ArrivalService`) | `list(date?: string): Observable<Arrivals>` (GET `/appointments/arrivals`), `arrive(id): Observable<ArrivalRow>` (POST `/appointments/{id}/arrival`, body `{}`), `undo(id): Observable<ArrivalRow>` (DELETE) |
| `W/Services/PatientDesk.service.ts` (`PatientDeskService`) | `setConsent(patientId: number, contactConsent: 'GRANTED' \| 'WITHDRAWN'): Observable<{ contactConsent: ContactConsent }>` (PUT `/patients/{id}/contact-consent`) |

`W/shared/status.ts` new builders (all return `ChipSpec`, keys in core):

| Builder | Mapping |
|---|---|
| `deskChip(state: DeskState)` | `GO` → good `chip.desk.GO`; `CHECK` → warning `chip.desk.CHECK`; `ARRIVED` → good `chip.desk.ARRIVED`; `CLOSED` → neutral `chip.desk.CLOSED` |
| `reasonChip(code: string): ChipSpec \| null` | `QUESTIONNAIRE_MISSING`, `CONTACT_MISSING`, `DOB_MISSING` warning; `CONSENT_UNKNOWN` info; unknown code → `null` (not rendered). Keys `chip.reason.<CODE>`. Later phases add codes to this one function. |
| `arrivalChip(a: { arrivedAt: string \| null })` | good `chip.desk.ARRIVED`, or `null` |

`W/shared/ramq.util.ts` addition: `extractNam(raw: string): string | null` (§3.1.11), with spec cases.
`W/shared/icon/icon.component.ts`: add `'undo'` to `IconName` and its inline SVG case (24 × 24, stroke style of the
existing set).

Core dictionary keys (`W/i18n/dict/core.en.ts` / `core.fr.ts`; French uses U+00A0 before `:`):

| Key | en-CA | fr-CA |
|---|---|---|
| `page.arrivals` | Arrivals | Arrivées |
| `appts.view.day` / `appts.view.week` | existing keys, reused | |
| `appts.view.arrivals` | Arrivals | Arrivées |
| `appts.arrive` | Mark arrived | Marquer l'arrivée |
| `appts.undoArrival` | Undo arrival | Annuler l'arrivée |
| `appts.arrivedSince` | Here since {time} | Sur place depuis {time} |
| `appts.arrivedBy` | Recorded by | Noté par |
| `appts.live.arrived` | Arrival of {name} recorded | Arrivée de {name} notée |
| `appts.live.arrivalUndone` | Arrival of {name} undone | Arrivée de {name} annulée |
| `appts.error.arrive` | The arrival could not be saved. | L'arrivée n'a pas pu être enregistrée. |
| `appts.form.consent.legend` | Clinic messages | Messages de la clinique |
| `appts.form.consent.yes` / `.no` / `.notAsked` | Accepts / Refuses / Not asked yet | Oui / Non / Pas encore demandé |
| `dashboard.appts.arrivalsLink` | Today's arrivals | Arrivées du jour |
| `chip.desk.GO` | Ready | Prêt |
| `chip.desk.CHECK` | To check | À vérifier |
| `chip.desk.ARRIVED` | Here | Sur place |
| `chip.desk.CLOSED` | Closed | Terminé |
| `chip.reason.QUESTIONNAIRE_MISSING` | Questionnaire missing | Questionnaire manquant |
| `chip.reason.CONTACT_MISSING` | No contact details | Aucun moyen de contact |
| `chip.reason.DOB_MISSING` | Date of birth missing | Date de naissance manquante |
| `chip.reason.CONSENT_UNKNOWN` | Consent not answered | Consentement sans réponse |
| `enum.arrivalSource.DESK` | At the desk | À l'accueil |
| `enum.arrivalSource.LINK` | By the patient (link) | Par le patient (lien) |
| `enum.arrivalSource.PORTAL` | By the patient (My file) | Par le patient (Mon dossier) |
| `enum.auditAction.APPOINTMENT_VIEWED` | Appointment viewed | Rendez-vous consulté |
| `enum.auditAction.APPOINTMENT_LIST_VIEWED` | Appointment list viewed | Liste des rendez-vous consultée |
| `enum.auditAction.APPOINTMENT_ARRIVED` | Arrival recorded | Arrivée notée |
| `enum.auditAction.APPOINTMENT_ARRIVAL_UNDONE` | Arrival undone | Arrivée annulée |
| `enum.auditAction.ACCESS_LINK_ISSUED` | New link issued | Nouveau lien créé |
| `enum.auditResource.APPOINTMENT` | Appointment | Rendez-vous |
| timeline kind keys for `APPOINTMENT_ARRIVED` / `APPOINTMENT_ARRIVAL_UNDONE` (use the existing key group of `timeline.model.ts` / `enum-values.ts`) | Arrived at reception / Arrival undone | Arrivée à l'accueil / Arrivée annulée |

Also: `EnumGroup` / `ENUM_VALUES` get `arrivalSource`, and the `auditAction`, `auditResource` and timeline-kind groups get
the new values. If a French and an English value end up identical, change the wording rather than adding to
`SAME_IN_BOTH`.

New lazy i18n scope **`frontDesk`** (files `W/i18n/dict/front-desk.en.ts`, `front-desk.fr.ts`, constants
`FRONT_DESK_EN` / `FRONT_DESK_FR`, type `FrontDeskKey`), wired in the six places: `i18n.types.ts` (`TKey`, `Scope`),
`i18n.service.ts` (`preload` signature and loop, the pseudo loop in `setScope`), `testing/i18n-testing.module.ts`,
`i18n/dictionaries.spec.ts` (`PAIRS` and the name condition), `scripts/i18n-check.mjs` (`scopeOf`, and `fileScope`
for `components/front-desk/`). Key namespaces inside the scope: `fd.hero.*`, `fd.kpi.*`, `fd.box.*`, `fd.group.*`,
`fd.row.*`, `fd.fix.*`, `fd.toast.*`, `fd.keys.*`, `fd.empty.*`, `fd.idle.*`, `fd.error.*`; 1B adds `fd.card.*`,
`fd.quick.*`, `fd.duplicate.*`, `fd.walkIn.*`, `fd.result.*`, `fd.family.*`; 1C adds `fd.previsit.*`, `fd.change.*`;
phase 2 adds `fd.portal.*`.

Specs every new page must join: `i18n/i18n.pseudo.spec.ts`, `i18n/fr-ui.spec.ts`, `testing/page-harness.ts`
`respond()` for `GET /appointments/arrivals`, `testing/fixtures.ts` (`arrivalRow(over)`, `arrivals(over)`,
`deskPatient(over)`, `appointment()` with the three new fields). `auth.config.spec.ts` and the role-matrix grid are
unchanged in 1A (no new permission).

Budget: the build log must show **no budget warning** and an initial total of **650 kB or less**; report the number
(633.58 kB recorded). `angular.json` has `maximumWarning: 650kb` and `maximumError: 1mb`, so a green exit code alone
proves nothing: read the warning text. Initial (eager) additions in 1A: about forty core strings, three chip builders,
one icon, `front-desk.css` (it is part of the global stylesheet), and the dashboard change (`DashboardComponent` is
eager in `app-routing.module.ts`). The Arrivals module and the appointments pages are lazy.

## 8. Phase 1A — seed data (`LocalDataSeeder`, only on an empty database)

Add to `seedPatients()` three **open appointments today** (the three existing ones today are all closed):

| Patient | Type / specialty | Time today | Final status | Intake | Purpose |
|---|---|---|---|---|---|
| Marie Tremblay | `PRE_OP_CONSULT` / `VISCERAL_SURGERY` | 10:00 | `READY` | `benignConsult("Consultation de contrôle", false)` | `GO` row |
| Jean Gagnon | `GENERAL_CONSULT` / `ORTHOPEDIC_SURGERY` | 14:30 | `SCHEDULED` | none | `CHECK` (questionnaire missing); link issued with the fixed code `JEAN_TODAY_CODE = "dev-jean-today-code-00000000000000000000000"` (43 characters, through the existing `appt(…, code)` / `links.issueWithCode`) so the 1A and 1C scripts can open it |
| Sophie Roy | `PRE_OP_CONSULT` / `ORTHOPEDIC_SURGERY` | 16:00 | `SCHEDULED` | none | `CHECK` (questionnaire missing) with the notice « Consentement sans réponse » (her seeded consent is already `UNKNOWN`) |

`LocalProfileTests`: appointments 7 → 10. A local database needs a reset to show the new rows (documented reset: drop
and recreate `aftercare`). Add the Jean-today link to the README list of seed links (« Local development »).

Obviously-named test patient for scripts that create one: « Zzz-Test Arrivee », born 1990-01-15.

## 9. Phase 1A — work packages

The contract packages go first, alone (BE-0, FE-0, in parallel with each other); then the other packages of the phase
run **at the same time**. A package edits only the files it owns. "Create" = new file. The contract package of a
phase may make **mechanical** edits to construction sites of a record it changes (passing `null` or an empty list for
an appended component) in files owned by later packages of the same phase, because it runs before them; it lists
those files in its report.

**Shared files — one owner per phase** (every other package that needs something in them gets it from the owner, as
listed; a package never edits a file it does not own, it reports the need to the lead instead):

| Shared file | 1A | 1B | 1C | Phase 2 | Phase 3 | What the owner adds for the others |
|---|---|---|---|---|---|---|
| `M/config/security/AccessPolicy.java` + `T/security/AccessMatrix.java` | P1A-BE-0 | P1B-BE-0 | P1C-BE-0 | P2-BE-0 | P3-BE-0 | the rows of §6.1 / §11.4 / §13.1 / §19.1 / §24.2, same index in both files |
| `M/config/security/PortalAccessPolicy.java` + `T/security/PortalMatrix.java` | — | — | — | P2-BE-0 | P3-BE-0 | one row per portal endpoint |
| Flyway `V7`…`V11`, `MigrationTests`, `T/support/IntegrationTest.java` (helpers and `resetNotificationSettings`) | P1A-BE-0 | P1B-BE-0 | P1C-BE-0 | P2-BE-0 | P3-BE-0 | full migration; shared test helpers (`newTodayAppointment`, `newPatientMinimal`, `uniqueNam()`); reset list of new `clinic_settings` columns |
| Enums `Permission`, `AuditAction`, `AuditResource`, `ActivityKind`, `NotificationTemplate`; `RolePermissions`; `MeControllerTests` | P1A-BE-0 | P1B-BE-0 | P1C-BE-0 | P2-BE-0 | P3-BE-0 | every value the phase uses |
| `M/Services/AuditService.java` | P1A-BE-0 | P1B-BE-0 | — | — | — | `recordListView`; `recordAccessBatch` + probe hash |
| `M/Services/DeskPatients.java`, `M/Models/Dto/DeskPatientDTO.java`, `ArrivalRowDTO.java`, `ArrivalsDTO.java` | P1A-BE-0 | P1B-BE-0 | P1C-BE-0 | P2-BE-0 | — | appended components |
| `M/Services/DeskStateCalculator.java`, `M/Services/ArrivalService.java` | P1A-BE-B | P1B-BE-B | P1C-BE-B | P2-BE-E | — | reasons and notices of the phase |
| `M/Services/AppointmentService.java`, `M/controller/AppointmentController.java`, appointment DTO records | P1A-BE-B | P1B-BE-B | P1C-BE-B | — | — | |
| `M/Services/PatientService.java`, `M/Models/PatientDTO.java`, `M/Mappers/PatientMapper.java` | P1A-BE-A | P1B-BE-A | P1C-BE-B (`applyContactChange`) | P2-BE-A (old-value notice) | — | |
| `M/config/SecurityConfig.java` | — | — | P1C-BE-A (CORS headers, `Referrer-Policy`) | P2-BE-0 (portal chain, CORS) | — | |
| `M/config/security/PublicRateLimitFilter.java` | — | — | P1C-BE-A (`X-Access-Code`) | P2-BE-A (portal prefixes) | — | |
| `M/Services/notifications/NotificationTemplates.java`, `NotificationRenderer.java` | — | — | P1C-BE-C | — | — | |
| `M/Services/portal/PortalMessages.java`, `PortalMessenger.java` | — | — | — | P2-BE-A | P3-BE-0 | phase-3 texts of §24.3 |
| `R/application.yml` | — | P1B-BE-A (`aftercare.desk.*`) | P1C-BE-A (per-IP 120) | — | — | |
| `M/config/LocalDataSeeder.java` + `T/config/LocalProfileTests.java` + README seed links | P1A-BE-C | P1B-BE-D | — | — | — | §8 rows, `JEAN_TODAY_CODE`; §11.6 card rows |
| `W/app-routing.module.ts` | — | — | — | P2-FE-0 (`portal` route before the shell) | — | |
| `W/auth.config.ts` + `auth.config.spec.ts` | — | — | — | — | P3-FE-B (21 → 23) | |
| i18n root: `i18n.types.ts`, `i18n.service.ts`, `testing/i18n-testing.module.ts`, `scripts/i18n-check.mjs` | P1A-FE-0 (scope `frontDesk`) | — | — | P2-FE-0 (boot skip `/portal`) | — | |
| `W/i18n/dictionaries.spec.ts` | P1A-FE-0 | — | P1C-FE-A (`PREVISIT_TEXT`) | P2-FE-0 | P3-FE-A | `PAIRS` entries |
| `W/i18n/dict/core.*.ts`, `W/shared/status.ts`, `W/i18n/api-errors.ts`, `W/i18n/enum-values.ts`, `W/i18n/enum-key.ts` | P1A-FE-0 | P1B-FE-0 | P1C-FE-0 | P2-FE-C | P3-FE-B | the key tables; chip builders; enum groups |
| `W/models/*.model.ts` touched by the phase, `W/testing/fixtures.ts`, `W/testing/role-matrix.spec.ts`, `W/testing/page-harness.ts` | P1A-FE-0 | P1B-FE-0 | P1C-FE-0 | P2-FE-0 (portal model) / P2-FE-C (others) | P3-FE-B | models with their fixtures (so no fixture breaks in another package) |
| `W/Services/Arrival.service.ts`, `W/Services/PatientDesk.service.ts` (+ specs) | P1A-FE-0 | P1B-FE-0 | P1C-FE-0 | P2-FE-C | — | one method per endpoint of the phase |
| `fe-aftercare-web/src/styles.css` | P1A-FE-0 (`front-desk.css` import) | — | — | P2-FE-0 (`portal.css` import) | — | |
| `fe-aftercare-web/src/index.html` | — | — | P1C-FE-A (`<meta name="referrer" content="no-referrer">`) | — | — | |
| `W/components/front-desk/**`, `W/i18n/dict/front-desk.*.ts`, `S/front-desk.css` | P1A-FE-A | P1B-FE-A | P1C-FE-B | P2-FE-C | — | |
| `W/components/appointments/**`, `W/components/appointment-detail/**`, `W/components/appointment-form/**`, `W/components/dashboard/**`, `W/shared/appointment-badge/**` | P1A-FE-B | P1B-FE-B | P1C-FE-B | — | — | |
| `W/components/patients/**`, `W/components/patient-file/**` (module and tabs), `W/components/patient-detail/**`, `W/i18n/dict/patient-file.*.ts` | — | P1B-FE-C | P1C-FE-B (header chip) | P2-FE-C | P3-FE-B | declarations and placement of new cards |

### P1A-BE-0 — backend contract (first)

Owns:
- create `R/db/migration/common/V7__arrivals.sql`
- create `M/Enums/ArrivalSource.java`; edit `M/Enums/AuditAction.java`, `AuditResource.java`, `ActivityKind.java`
- edit `M/config/security/AccessPolicy.java` (the four rows of §6.1)
- edit `M/Models/Appointment.java`, `M/Models/AuditEvent.java`, `M/Services/AuditService.java`
- create `M/Services/DeskPatients.java`; create `M/Models/Dto/DeskPatientDTO.java`, `ArrivalInfoDTO.java`,
  `DeskStateDTO.java`, `ArrivalRowDTO.java`, `ArrivalsDTO.java` (the shapes of §5.1–5.2, as records)
- edit `T/security/AccessMatrix.java`, `T/migration/MigrationTests.java` (rename the test to
  `v1ToV7AreAppliedSuccessfully`, list to `"7"`, add the new values to the constraint loop),
  `T/support/IntegrationTest.java` (helpers `newTodayAppointment(Patient, LocalTime, AppointmentStatus)` and
  `uniqueSuffix()` for test names), `T/controller/ConnectionPoolTests.java` (list-audit case)
- create `T/controller/AuditBatchTests.java`, `T/Services/DeskPatientsTests.java`

Acceptance:
- `mvn test` green except `AccessPolicyCoverageTests` (rows without handlers — expected until BE-A and BE-B land).
- V7 applies on H2 (tests) and on the local PostgreSQL (`mvn spring-boot:run` on a reset database starts).
- `recordListView` called twice for the same actor, patients and day writes the rows once; with a pool of one it does
  not deadlock; `actor_role` is `RECEPTION` for a reception call, null for a `patient:link:*` actor, and null for a
  `system:contact-change` row written inside a reception request (§3.3).
- `DeskPatients.toDto` never reads `health_number_*`; `ageYears` is right on the day before and on a birthday.

### P1A-BE-A — consent at the desk (after BE-0; parallel with BE-B, BE-C)

Owns: create `M/controller/DeskConsentController.java` (§5.5), `M/Models/Dto/ContactConsentRequest.java`,
`ContactConsentResponse.java`; edit `M/Services/notifications/ContactPreferencesService.java` (`setConsent`),
`M/Models/PatientDTO.java` (output-only `contactConsent`), `M/Mappers/PatientMapper.java` (map it out, ignore it in);
create `T/controller/DeskConsentTests.java`; edit `T/PatientControllerTests.java`.

Acceptance: `GRANTED` sets the consent and writes one `CONTACT_PREFERENCES_UPDATED` with detail
`contactConsent; via=desk`, channel and language unchanged; the same value again writes nothing; `UNKNOWN` and `{}` →
400; unknown patient → 404; after `GRANTED`, `POST /api/appointments/{id}/send-link` no longer answers `NO_CONSENT`;
`GET /api/patients/{id}` JSON has `contactConsent`; a `PUT /api/patients/{id}` that carries another `contactConsent`
does not change it.

### P1A-BE-B — arrivals (after BE-0; parallel with BE-A, BE-C)

Owns:
- create `M/controller/ArrivalController.java` (§5.2–5.4), `M/Services/ArrivalService.java`,
  `M/Services/DeskStateCalculator.java`
- edit `M/Services/AppointmentService.java` (`linkUsable`, `threadOpenViaLink`, `toDto`, `metrics`, `regenerateCode`
  window and audit), `M/controller/AppointmentController.java` (audit calls), `M/Models/Dto/AppointmentDTO.java`,
  `M/Models/Dto/AppointmentDetailDTO.java`, `M/Models/Dto/AppointmentMetricsDTO.java`,
  `M/Repositories/AppointmentRepository.java` (`@EntityGraph`), `M/Services/ActivityTexts.java`,
  `M/Services/AccessLinkService.java`, `M/Services/MessageService.java`,
  `M/Services/notifications/NotificationDispatcher.java` (lifetime + reminder guard),
  `M/Services/notifications/NotificationService.java`
- create `T/controller/ArrivalTests.java`, `ArrivalRedactionTests.java`, `AppointmentAuditTests.java`,
  `T/Services/LinkLifetimeTests.java`
- edit `T/controller/AppointmentControllerTests.java`, `T/Services/AccessLinkServiceTests.java`,
  `T/Services/ActivityTextsTests.java`, `T/controller/ActivityFrenchTextsTests.java`,
  `T/Services/notifications/NotificationDispatcherTests.java`, and any test that pins "link dies at the start time"

Depends on: BE-0 (entities, `DeskPatients`, `AuditService.recordListView`).

Acceptance:
- Arrive: 200, `arrived_at` set, status unchanged, one audit row, one timeline row; second call 200 with no new rows;
  closed status 409; an appointment tomorrow 409; unknown id 404. Undo: clears the columns; a second undo is 200
  with no new rows.
- `GET arrivals`: rows ordered by time; `counts` add up; the JSON contains no `specialty`, `flagCount`, `intake`,
  `healthNumber` or mask for any role (`ArrivalRedactionTests`); desk state and reasons follow §5.1 for: ready → `GO`;
  scheduled without intake → `CHECK [QUESTIONNAIRE_MISSING]`; no e-mail and no phone → `CONTACT_MISSING`; consent
  unknown → notice `CONSENT_UNKNOWN`; cancelled → `CLOSED`.
- The arrivals list for 20 appointments runs a bounded number of SQL statements (no N+1; assert with Hibernate
  statistics or a statement counter).
- Audit: the first `GET arrivals` of an actor writes one `APPOINTMENT_LIST_VIEWED` per patient; the next ten polls
  write none; `GET /api/appointments/{id}` writes `APPOINTMENT_VIEWED`; a 404 writes nothing; regenerating a link
  writes `ACCESS_LINK_ISSUED`.
- Link lifetime (clock tests): the questionnaire link is usable at `scheduledAt + 1 h` on the same business day and
  unusable at 00:00 the next day; a cancelled appointment's link is unusable at once; the **thread** opened through
  that link is closed from `scheduledAt` on; an `APPOINTMENT_REMINDER` row claimed at `scheduledAt` or later ends
  `NOT_APPLICABLE`; access-code regeneration after the start time on the same day is 200.
- `AppointmentDTO` and `AppointmentDetailDTO` JSON have `arrivedAt`, `arrivalSource`, `walkIn`; metrics has
  `arrived`, `walkIns`; existing metrics assertions unchanged.
- **Test isolation**: the H2 database is shared and never truncated, and `MutableClock` freezes one business day, so
  every new test asserts only on the ids it created (filter `rows` by its own appointment ids; never assert a total
  count of "today").

### P1A-BE-C — seed and docs (after BE-0; parallel)

Owns: edit `M/config/LocalDataSeeder.java`, `T/config/LocalProfileTests.java`, `aftercare-api/README.md` (migration
list up to V7, the new endpoints, the Jean-today seed link).

Acceptance: §8; re-running the seeder is still a no-op; `LocalProfileTests` green; all `AppointmentStatus` values
still seeded.

### P1A-FE-0 — web contract (first)

Owns:
- create `W/models/arrival.model.ts`; edit `W/models/appointment.model.ts`, `W/models/patient.model.ts`
  (`contactConsent?`), `W/models/audit.model.ts`, `W/models/timeline.model.ts`
- create `W/Services/Arrival.service.ts` (+ spec), `W/Services/PatientDesk.service.ts` (+ spec)
- edit `W/shared/status.ts`, `W/shared/ramq.util.ts` (+ spec), `W/shared/icon/icon.component.ts`
- edit `W/i18n/dict/core.en.ts`, `core.fr.ts`, `W/i18n/api-errors.ts`, `W/i18n/enum-key.ts`, `W/i18n/enum-values.ts`,
  `W/i18n/i18n.types.ts`, `W/i18n/i18n.service.ts`, `W/i18n/dictionaries.spec.ts`,
  `W/testing/i18n-testing.module.ts`, `fe-aftercare-web/scripts/i18n-check.mjs`
- create `W/i18n/dict/front-desk.en.ts`, `front-desk.fr.ts` with the single key `fd.hero.title`
  (« Arrivals » / « Arrivées du jour »); **from then on these two files belong to P1A-FE-A**
- edit `W/testing/fixtures.ts`, `W/testing/page-harness.ts`
- create `S/front-desk.css` (empty, with the header comment) and add `@import './styles/front-desk.css';` as the last
  line of `fe-aftercare-web/src/styles.css`; **the CSS file then belongs to P1A-FE-A**

Acceptance: `npm run build` with no budget warning (number reported); `npm run i18n:check` 0 findings; unit tests
green; every key of the §7.10 table exists in both languages; `reasonChip('SOMETHING_NEW')` returns null; the audit
page of a patient file renders the five new actions with labels, not raw codes.

### P1A-FE-A — Arrivals module (parallel)

Owns:
- everything under `W/components/front-desk/` (create): `front-desk.module.ts`, `arrivals/arrivals.component.{ts,html,spec.ts}`,
  `arrival-box/arrival-box.component.{ts,html,spec.ts}`, `arrival-row/arrival-row.component.{ts,html,spec.ts}`,
  `fix-panel/fix-panel.component.{ts,html,spec.ts}`, `undo-toast/undo-toast.component.{ts,html,spec.ts}`,
  `desk-search.ts` (+ spec: name tokens and parts, `ST`/`STE`, date forms, NAM detection), `fd-idle.ts` (+ spec)
- `W/i18n/dict/front-desk.en.ts`, `front-desk.fr.ts` (after FE-0), `S/front-desk.css` (after FE-0)
- its entries in `W/i18n/i18n.pseudo.spec.ts` and `W/i18n/fr-ui.spec.ts` (**append one `describe` block each; no
  other package edits these two files in 1A**)

Depends on: §7.10 signatures only. Until P1A-FE-B adds the route, test the page through its spec; do not edit the
routing file.

Acceptance:
- Typing three letters filters rows without a request; `desk-search` spec cases: « Gagnon-Tremblay » found by
  `tremblay`, « de la Tour » by `de la tour` and `tour`, « Jean-François » by `jean fr`, `jean-fr` and `jeanfr`,
  « Saint-Pierre » by `st-pierre`, Marie by `12/04/1968`, `12041968` and `1968-04-12`.
- Enter arrives the highlighted row with one `POST`; the toast shows for 6 s; `Ctrl+Z` with an empty box calls
  `DELETE`; `Ctrl+Z` with text in the box sends nothing and leaves the arrival; focus is back in the box after each
  action; no code path calls `.focus()` on any element other than the box.
- A NAM-shaped value + Enter: the box is emptied, no request is sent, and the NAM never appears in `location`,
  `localStorage`, `sessionStorage`, `document.title` or `console` (spec with spies).
- Fix panel: with consent `UNKNOWN`, « Envoyer le lien » is disabled until « Oui »; « Oui » sends one `PUT
  …/contact-consent`; the chip disappears without a full reload.
- Idle: after 5 minutes (fake timers) `.fd-locked` is set and no poll request is made; a keydown removes it and
  triggers exactly one poll. Polling stops when the tab is hidden and when the component is destroyed; a poll that
  changes a row's group keeps the highlight on the same appointment id.
- Every string comes from the dictionaries (pseudo-locale spec passes); French rendering spec passes; status is
  glyph + word; no coloured left border; all targets ≥ 44 px; screenshots at 1440 × 900 and 390 × 844 in both
  languages show no horizontal scroll.
- For RECEPTION, NURSE, PHYSICIAN and ADMIN the arrive button and the box are visible.

### P1A-FE-B — existing appointment screens (parallel)

Owns: `W/components/appointments/appointments-pages.module.ts` (the `arrivals` route), `appointments.component.{ts,html,spec.ts}`
(view links, `?view=`, remembered view), `appointment-board.ts` (+ spec), `W/components/appointment-detail/**`,
`W/components/appointment-form/**` (consent fieldset), `W/components/dashboard/dashboard.component.{ts,html,spec.ts}`,
`W/shared/appointment-badge/**`. Button visibility per role is tested in this package's own component specs with
`providePermissions(role)`. Uses `ArrivalService` and `PatientDeskService` from FE-0.

Acceptance: §7.9; the `arrivals` route is declared before `:id` (a spec navigates to `/appointments/arrivals` and does
not load the detail module); `?view=week` survives a reload; `/appointments` with `localStorage` = `arrivals` lands on
`/appointments/arrivals` (and with a throwing `localStorage` lands on the day view); arrive from the day board updates
the row without a full reload; no `window.confirm` is added; the button is hidden without `APPOINTMENT_WRITE`;
`appointmentChip()` is unchanged; the appointment form calls `PUT …/contact-consent` before `POST /appointments` when
« Oui » is chosen and creates nothing when the consent call fails.

### Integration gate for 1A (lead)

`mvn test` fully green including `AccessPolicyCoverageTests`; `npm run build` (no budget warning, number reported),
`npm run i18n:check` (0 findings), unit tests; database reset; the script of §10 as RECEPTION in French and in English
at 1440 × 900 and 390 × 844; check that the API log of the whole script contains no NAM
(`grep -E '[A-Z]{4}[0-9]{8}'` on the log) and no access code (`grep dev-jean-today` on the log returns only the
seeder line, if any).

## 10. Phase 1A — end-to-end test script

Setup: reset the local database, start the API (`local` profile) and the web app; dev identity
`{role:'RECEPTION'}`; clear `localStorage`. Seeded today: Marie 10:00 (`GO`), Jean 14:30 (`CHECK`), Sophie 16:00
(`CHECK`, consent unknown). Keep the browser network panel open.

| # | As RECEPTION | Expected |
|---|---|---|
| 1 | Open Appointments, click « Arrivées » | URL `/appointments/arrivals`; focus in the box; KPIs Attendus 3 · À vérifier 2 · Sur place 0; three rows under « Attendus » (ages, not birth dates, except on the highlighted row); three closed rows collapsed |
| 2 | Type `trem` | only Marie's row is visible and highlighted, with her birth date; no network request |
| 3 | Press Enter | row moves to « Sur place » with the time; toast with « Annuler »; box empty and focused; KPI Sur place 1 |
| 4 | Within 6 s press Ctrl+Z (box empty) | row back under « Attendus »; then repeat steps 2–3 |
| 5 | Within 6 s of step 4's repeat, type `ga` and press Ctrl+Z | only the text `ga` is undone; Marie stays « Sur place »; no `DELETE` request |
| 6 | Type `12/04/1968` | Marie's row highlighted; Enter announces « Déjà sur place »; no request |
| 7 | Type `gagn`, Enter | Jean on place; his chip « Questionnaire manquant » still shows; nothing blocked the arrival |
| 8 | Expand Sophie's row | chips « Questionnaire manquant » and « Consentement sans réponse »; the panel shows « Accepte les messages de la clinique ? » above a disabled « Envoyer le lien » |
| 9 | Click « Oui », then « Envoyer le lien » | the consent chip disappears; « Envoyer le lien » succeeds; the API log shows the logging sender line with a masked recipient |
| 10 | Expand Jean's row, click « Nouveau lien » | the copy field with the link appears; opening it in a private window shows the questionnaire (repeat after 14:30 local time: the questionnaire still opens; the message thread through this link is closed from 14:30, §5.6) |
| 11 | Type `ROYS85522712`, Enter | the box empties at once and shows « La lecture de carte arrive à la prochaine étape. Tapez le nom. »; no request; the URL and the page title contain no number |
| 12 | Type `zzzq` | « Aucun rendez-vous aujourd'hui pour « zzzq ». » with « Chercher dans tous les dossiers » |
| 13 | Leave the page untouched for 5 minutes | rows and KPIs blurred with « Écran masqué… »; no poll request in the network panel; press a key → unblurred, one poll |
| 14 | Open the day board (view link « Jour ») | Marie and Jean show « Sur place »; Sophie has « Marquer l'arrivée »; click it → chip « Sur place »; rows of tomorrow have no arrive button |
| 15 | Click « Semaine », reload; then click « Arrivées », then the top-bar « Rendez-vous » | after the reload still the week view (`?view=week`); the top-bar item lands on Arrivals |
| 16 | Patients → create « Zzz-Test Arrivee » (born 1990-01-15) with the existing form; then Appointments → new appointment for her tomorrow 10:00 | the form shows « Messages de la clinique » with « Pas encore demandé » selected; choose « Oui », save; the API log shows an `APPOINTMENT_LINK` notification for her, not `NO_CONSENT` |
| 17 | Open Jean's appointment detail | « Sur place depuis … », « Noté par Dev Reception »; button « Annuler l'arrivée » |
| 18 | Switch dev identity to ADMIN, open Marie's file → access log | entries: appointment list viewed (once, despite the polls), arrival recorded, arrival undone, arrival recorded, each by « Dev Reception »; Jean's log shows « Nouveau lien créé » and « Rendez-vous consulté » |
| 19 | `psql`: `select action, actor_role from audit_events where action in ('APPOINTMENT_ARRIVED','CONTACT_PREFERENCES_UPDATED') order by id desc limit 5` | `RECEPTION` on staff rows |
| 20 | Repeat steps 1–3 at 390 × 844, then in English | no horizontal scroll; the button is full width; every text translated |

What the patient sees in 1A: nothing new, except that the questionnaire link of step 10 still works after the
appointment time until midnight. The test patient « Zzz-Test Arrivee » and her appointment stay in the local
database; say so in the report.

---
# PHASE 1B — Card and new patient

Starts after the 1A gate. Adds the health card (scan or type), the search over all files (name, birth date, phone
digits, card), find-or-create with a wider duplicate guard and a one-click duplicate flag, walk-ins (with or without a
questionnaire), family arrivals, the optional card note for whoever bills, the relaxed patient form and the shortened
stored mask. Typing works with no hardware; a USB 2D imager in keyboard mode with an Enter suffix types into the same
box. No new public surface, no new clinic setting.

## 11. Phase 1B — model, API, policy, frontend, packages, script

### 11.1 Data model and migration V8

File: `R/db/migration/common/V8__health_card_and_desk.sql` (portable subset). Exact contents, plus the three CHECK
lists re-created with **all** V7 values and the additions listed after the block:

```sql
-- patients: card lookup and expiry
ALTER TABLE patients ADD COLUMN health_number_hash VARCHAR(64);
CREATE INDEX idx_patients_health_number_hash ON patients (health_number_hash);
ALTER TABLE patients ADD COLUMN health_number_shared_reason VARCHAR(32);
ALTER TABLE patients ADD CONSTRAINT patients_hn_shared_reason_check
    CHECK (health_number_shared_reason IN ('PARENT_CARD_CHILD_UNDER_1', 'OTHER'));
ALTER TABLE patients ADD COLUMN health_number_set_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE patients ADD COLUMN health_number_set_by_sub VARCHAR(255);
ALTER TABLE patients ADD COLUMN health_number_set_source VARCHAR(8);
ALTER TABLE patients ADD CONSTRAINT patients_hn_set_source_check
    CHECK (health_number_set_source IN ('DESK', 'CLINICAL'));
ALTER TABLE patients ADD COLUMN health_card_expiry_year INTEGER;
ALTER TABLE patients ADD COLUMN health_card_expiry_month INTEGER;
ALTER TABLE patients ADD CONSTRAINT patients_health_card_expiry_check CHECK (
    (health_card_expiry_year IS NULL AND health_card_expiry_month IS NULL)
 OR (health_card_expiry_year BETWEEN 2000 AND 2100 AND health_card_expiry_month BETWEEN 1 AND 12));
ALTER TABLE patients ADD COLUMN health_card_expiry_source VARCHAR(8);
ALTER TABLE patients ADD CONSTRAINT patients_health_card_expiry_source_check
    CHECK (health_card_expiry_source IN ('STAFF', 'PATIENT'));
ALTER TABLE patients ADD COLUMN health_card_expiry_set_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE patients ADD COLUMN health_card_seen_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE patients ADD COLUMN health_card_seen_by_sub VARCHAR(255);

-- patients: search keys and change stamps
ALTER TABLE patients ADD COLUMN first_name_key VARCHAR(255);
ALTER TABLE patients ADD COLUMN last_name_key VARCHAR(255);
ALTER TABLE patients ADD COLUMN name_tokens VARCHAR(512);
CREATE INDEX idx_patients_name_key ON patients (last_name_key, first_name_key);
CREATE INDEX idx_patients_first_name_key ON patients (first_name_key);
CREATE INDEX idx_patients_dob ON patients (date_of_birth);
ALTER TABLE patients ADD COLUMN phone_rev VARCHAR(20);
CREATE INDEX idx_patients_phone_rev ON patients (phone_rev);
ALTER TABLE patients ADD COLUMN email_changed_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE patients ADD COLUMN phone_changed_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE patients ADD COLUMN dob_changed_at TIMESTAMP(6) WITH TIME ZONE;

-- shortened stored mask (D10): keep the last two characters only
UPDATE patients SET health_number_masked = '•••• •••• ••' || RIGHT(health_number_masked, 2)
 WHERE health_number_masked IS NOT NULL;

-- appointments: walk-ins without a questionnaire, card note
ALTER TABLE appointments ALTER COLUMN questionnaire_id DROP NOT NULL;
ALTER TABLE appointments ADD COLUMN card_note VARCHAR(16);
ALTER TABLE appointments ADD CONSTRAINT appointments_card_note_check
    CHECK (card_note IN ('NOT_VALID_TODAY', 'NO_CARD'));
ALTER TABLE appointments ADD COLUMN card_note_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE appointments ADD COLUMN card_note_by_name VARCHAR(255);

-- known duplicates (flag only, never a merge)
CREATE TABLE patient_duplicate_flags (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    patient_id BIGINT NOT NULL,                 -- always the smaller id of the pair; no FK (deleted with the patient by the service)
    other_patient_id BIGINT NOT NULL,
    status VARCHAR(8) NOT NULL,
    flagged_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    flagged_by_sub VARCHAR(255) NOT NULL,
    flagged_by_name VARCHAR(255),
    cleared_at TIMESTAMP(6) WITH TIME ZONE,
    cleared_by_sub VARCHAR(255),
    cleared_by_name VARCHAR(255),
    CONSTRAINT patient_duplicate_flags_order_check CHECK (patient_id < other_patient_id),
    CONSTRAINT patient_duplicate_flags_status_check CHECK (status IN ('OPEN', 'CLEARED'))
);
CREATE INDEX idx_dup_flags_patient ON patient_duplicate_flags (patient_id, status);
CREATE INDEX idx_dup_flags_other ON patient_duplicate_flags (other_patient_id, status);

-- audit: probe hash for zero-result card lookups
ALTER TABLE audit_events ADD COLUMN probe_hash VARCHAR(64);
```

CHECK additions: `audit_events_action_check` += `PATIENT_CREATED`, `PATIENT_SEARCHED`, `HEALTH_CARD_UPDATED`,
`DUPLICATE_OVERRIDDEN`, `DUPLICATE_FLAGGED`, `DUPLICATE_FLAG_CLEARED`, `SEARCH_LIMIT_REACHED`,
`APPOINTMENT_CARD_NOTED`; `audit_events_resource_type_check`: unchanged values (re-create only if the action
constraint re-creation requires it); `patient_activity_kind_check`: unchanged. `MigrationTests`: list to `"8"`, plus a
case that a V7 row with mask `TREM •••• ••12` reads `•••• •••• ••12` after V8.

Entity changes:

| Entity | New fields |
|---|---|
| `Patient` | `@Column(length = 64) String healthNumberHash`; `@Enumerated(STRING) @Column(length = 32) SharedCardReason healthNumberSharedReason`; `Instant healthNumberSetAt`; `@Column(length = 255) String healthNumberSetBySub`; `@Column(length = 8) String healthNumberSetSource`; `Integer healthCardExpiryYear`; `Integer healthCardExpiryMonth`; `@Column(length = 8) String healthCardExpirySource`; `Instant healthCardExpirySetAt`; `Instant healthCardSeenAt`; `@Column(length = 255) String healthCardSeenBySub`; `@Column(length = 255) String firstNameKey`; `@Column(length = 255) String lastNameKey`; `@Column(length = 512) String nameTokens`; `@Column(length = 20) String phoneRev`; `Instant emailChangedAt`, `phoneChangedAt`, `dobChangedAt`. **No `@Version`** (deferred, §28). `PatientMapper.patientDTOToEntity` ignores every new field. |
| `Appointment` | `questionnaire` becomes `@JoinColumn(name = "questionnaire_id", nullable = true)`; `@Enumerated(STRING) @Column(length = 16) CardNote cardNote`; `Instant cardNoteAt`; `@Column(length = 255) String cardNoteByName` |
| `AuditEvent` | `@Column(length = 64) String probeHash` (10-argument constructor added; older ones kept) |
| `PatientDuplicateFlag` (new) | the table above; repository `PatientDuplicateFlagRepository` with `findOpenPair(a, b)`, `List<Long> findPatientIdsWithOpenFlag(Collection<Long> ids)` (either column), `findByStatusOrderByFlaggedAtDesc(status, Pageable)`, `deleteByPatient(Long id)` (either column) |

New enums: `CardStatus { NONE, UNKNOWN, OK, EXPIRING, EXPIRED }`, `SharedCardReason { PARENT_CARD_CHILD_UNDER_1, OTHER }`,
`CardNote { NOT_VALID_TODAY, NO_CARD }`. `Permission` gets `HEALTH_CARD_CAPTURE` **directly after
`HEALTH_NUMBER_REVEAL`** (declaration order is the `/api/me` order) → ADMIN (automatic), PHYSICIAN, NURSE,
**RECEPTION** in `RolePermissions`; update the three lists in `T/security/MeControllerTests` (`ALL` and `CLINICAL`:
after `HEALTH_NUMBER_REVEAL`; `RECEPTION`: after `PATIENT_WRITE` — check the test's order before editing).
`AuditAction` gets the values above.

Shared pure helpers (exact behaviour, all static unless noted, no Spring, no logging):

| Class | Member | Behaviour |
|---|---|---|
| `Services/PhiCrypto` (instance) | `String keyedHash(String label, String value)`, `String blindIndex(String normalized)` | §3.1.5. Per-label derived keys cached in a `ConcurrentHashMap`. Throws `IllegalStateException("Index failed")` on any error, never the input. |
| `Services/HealthNumbers` | `List<LocalDate> birthDates(String normalized, LocalDate today)` | `YY`, `MM % 50`, `DD` from the digits; candidates `1900+YY` and `2000+YY`; keep those that are real dates and not after `today`; newest first. Empty list for an invalid number or an impossible date. |
| | `boolean consistentWithBirthDate(String normalized, LocalDate dob)` | §3.1.3; false when `dob` is null. |
| | `String mask(String normalized)` | **changed**: `"•••• •••• ••" + last two characters`. |
| | `boolean looksLikeHealthNumber(String s)` | §3.1.12; false for null. |
| `Services/NameKeys` | `List<String> parts(String raw)` | null or blank → empty. Replace `Œ/œ` → `OE`, `Æ/æ` → `AE`; `Normalizer.normalize(NFD)`; drop `\p{M}`; upper-case (`Locale.ROOT`); split on whitespace, hyphen and apostrophe; in each part drop every character outside `[A-Z0-9]`; a part equal to `ST` becomes `SAINT`, `STE` becomes `SAINTE`; drop empty parts. `"Gagnon-Tremblay"` → `[GAGNON, TREMBLAY]`; `"de la Tour"` → `[DE, LA, TOUR]`; `"St-Pierre"` → `[SAINT, PIERRE]`; `"O'Brien"` → `[O, BRIEN]`. |
| | `String of(String raw)` | the parts joined without separator; empty → null. `"Jean-François"` → `JEANFRANCOIS`, `"O'Brien"` → `OBRIEN`, `"St-Pierre"` → `SAINTPIERRE`. |
| | `String tokensColumn(String first, String last)` | `" " + join(" ", parts(last) + parts(first)) + " "`; both empty → null. `(Marie, Gagnon-Tremblay)` → `" GAGNON TREMBLAY MARIE "`. |
| | `List<String> queryTokens(String query)` | split on whitespace, comma, hyphen, apostrophe; each through the part rule; drop empty. |
| | `boolean matches(String token, String firstKey, String lastKey, String tokensColumn)` | true when `token` is a prefix of `firstKey`, of `lastKey`, or of any part in `tokensColumn`. |
| `Services/PhoneKeys` | `String rev(String phone)` | digits only; fewer than 7 digits → null; keep the last 10 digits; reversed. `"514-555-0199"` → `"9910555415"`. |
| `Services/HealthCards` | `CardStatus status(boolean numberOnFile, Integer year, Integer month, LocalDate today)` | no expiry: `numberOnFile ? UNKNOWN : NONE`. `last = YearMonth.of(year, month).atEndOfMonth()`; `last < today` → `EXPIRED`; `last <= today + 60 days` → `EXPIRING`; else `OK`. (Valid through month end is [S]; a card in its last month is `EXPIRING`, never `EXPIRED`.) |
| | `YearMonth parseExpiry(String s)` | accepts exactly `YYYY-MM`, year 2000–2100; otherwise `ApiException.validation("cardExpiry", "must be YYYY-MM")`. |
| | `String formatExpiry(Integer year, Integer month)` | `"2027-03"` or null. |
| `Services/DeskPatients` | `toDto(Patient p, LocalDate today, boolean possibleDuplicate)` (the 2-argument form passes false) | appends `card` and `possibleDuplicate` (§11.2). |

`AuditService` additions: `@Transactional(propagation = REQUIRES_NEW) void recordAccessBatch(Actor actor, AuditAction
action, AuditResource resource, Collection<Long> patientIds, String detail, String probeHash)`: one row per patient id
(or one row with a null patient and the given `probeHash` when the collection is empty), one transaction, `saveAll`.

Backfill: `Services/jobs/HealthNumberIndexBackfill` — `ApplicationRunner`, **all profiles** (so it also runs at every
test-context start; that is intended and an empty database is a no-op), `@Order(3)` (after `LocalDataSeeder`,
`@Order(2)`), guarded by `JobLockService.tryAcquire("health-number-index", Duration.ofMinutes(10))` (which ignores
`aftercare.jobs.enabled` — intended), idempotent, pages of 200:

1. rows with `name_tokens IS NULL` and a non-blank name → set `first_name_key`, `last_name_key`, `name_tokens`;
2. rows with `phone_rev IS NULL` and a phone → set `phone_rev`;
3. rows with `health_number_enc IS NOT NULL AND health_number_hash IS NULL` → `decrypt`, `blindIndex`, save;
4. log **counts only** (`keys={}`, `phones={}`, `indexed={}`, `sharedIndexGroups={}` = number of hash values held by
   more than one patient, `undecryptable={}`). Never a NAM, a name or an id list.

It must not run inside the request path and must not fail startup: a row that cannot be decrypted is counted and
skipped. Tests construct it and call `run(null)` directly; `LocalProfileTests` asserts its effect after the seeder.

Every writer of `patients` keeps the keys current: `PatientService.register/update`, quick create, and the seeder
through the backfill. `PatientService.update` also stamps `email_changed_at`, `phone_changed_at`, `dob_changed_at`
when the value changes (phase 2 relies on them for the 7-day cooling period).

### 11.2 Shapes (additions to §5.1)

```jsonc
// CardDTO
{ "onFile": true, "expiry": "2027-03", "status": "OK", "seenAt": "2026-11-26T14:02:11Z", "expirySource": "STAFF" }
//   expiry/seenAt/expirySource may be null. status: NONE | UNKNOWN | OK | EXPIRING | EXPIRED

// DeskPatientDTO, appended (built only in DeskPatients.toDto)
{ …, "card": { /* CardDTO */ }, "possibleDuplicate": false }

// ArrivalRowDTO, appended at the end
{ …, "cardNote": { "note": "NO_CARD", "at": "2026-11-26T14:55:00Z", "byName": "Marc Pelletier" },   // or null
     "relatedAppointmentIds": [ 81, 82 ] }
//   "questionnaire" may now be "NONE" (a walk-in created without a questionnaire)

// ArrivalsDTO, appended
{ …, "walkInOptions": [ { "type": "GENERAL_CONSULT", "specialty": "ORTHOPEDIC_SURGERY" } ] }  // combos with an active questionnaire

// PatientMatchDTO
{ "patient": { /* DeskPatientDTO */ }, "matchedBy": "HEALTH_NUMBER",   // HEALTH_NUMBER | NAME | DOB | PHONE | CARD_BIRTH_DATE
  "todayAppointments": [ { "appointmentId": 77, "scheduledAt": "2026-11-26T10:00:00",
                           "type": "PRE_OP_CONSULT", "status": "READY", "arrived": false } ] }
```

Desk state additions (`DeskStateCalculator`):

| Code | Kind | Condition |
|---|---|---|
| `CARD_EXPIRED` | reason | `card.status == EXPIRED` and no `cardNote` on this appointment |
| `CARD_NOT_ON_FILE` | notice | `card.status == NONE` (the NAM is optional, §3.1.9: never a reason) |
| `CARD_EXPIRY_UNKNOWN` | notice | `card.status == UNKNOWN` |
| `CARD_EXPIRING` | notice | `card.status == EXPIRING` |
| `POSSIBLE_DUPLICATE` | notice | `patient.possibleDuplicate` |

`relatedAppointmentIds` (family arrivals): for an open row, the other **open, not arrived** rows of the same day whose
patient has the same `phone_rev` (non-null), or the same lower-cased e-mail (non-blank), or the same `last_name_key`
with a start time within 60 minutes; at most 4, by time. Computed in `ArrivalService` from the rows already loaded (no
contact value leaves the server).

### 11.3 API

#### `POST /api/patients/search` — `PATIENT_READ`

Request, exactly one of the three forms:

```jsonc
{ "healthNumber": "TREM 6854 1212" }                       // needs HEALTH_CARD_CAPTURE, else 403 FORBIDDEN
{ "query": "trem mar", "dateOfBirth": "1968-04-12" }       // query and/or dateOfBirth
{ "phoneDigits": "0199" }                                  // 4 to 10 digits
```

Response `200`:

```jsonc
{ "mode": "HEALTH_NUMBER",                 // HEALTH_NUMBER | NAME | PHONE
  "matches":    [ /* PatientMatchDTO */ ],
  "candidates": [ /* PatientMatchDTO, matchedBy = "CARD_BIRTH_DATE" */ ],
  "warnings":   [ "CARD_BIRTH_DATE_MISMATCH" ] }   // also "SHARED_CARD" when 2+ files hold the number
```

Rules:

- `healthNumber`: normalise, validate (`400 VALIDATION_FAILED`, field `healthNumber`, message
  `must be a valid RAMQ number (4 letters, 8 digits)`), `findByHealthNumberHash` (max 8, by id). `matchedBy =
  HEALTH_NUMBER`. If there is **no** match: `candidates` = patients with `health_number_enc IS NULL` whose
  `date_of_birth` is in `HealthNumbers.birthDates(…)`, max 5, those with an open appointment today first, then by id.
  `warnings`: `CARD_BIRTH_DATE_MISMATCH` when exactly one match exists and `consistentWithBirthDate` is false for it;
  `SHARED_CARD` when two or more matches exist.
- `query`: `NameKeys.queryTokens`; fewer than 2 characters in total → `400`, field `query`, message
  `must be at least 2 characters`. A patient matches when **every** token `matches` (§11.1). Fetch with the
  **longest** token `t`: `name_tokens like '% ' || :t || '%' or last_name_key like :t || '%' or first_name_key like
  :t || '%'` (page of 200), filter the other tokens in memory. With `dateOfBirth` the date must be equal too.
  `dateOfBirth` alone → `findByDateOfBirth`. `matchedBy` = `NAME` or `DOB`.
- `phoneDigits`: 4–10 digits, else `400` field `phoneDigits`, message `must be 4 to 10 digits`. `phone_rev like
  :reversed || '%'` (page of 50). `matchedBy = PHONE`.
- Max 8 matches; order: open appointment today first, then `last_name_key`, `first_name_key`, id.
- None of the forms, or more than one → `400`, field `query`, message
  `query, dateOfBirth, phoneDigits or healthNumber is required`. (`{}` must answer 400: `AccessMatrixTests` sends it.)
- `todayAppointments`: one call to the repository finder added by P1B-BE-0,
  `findByPatientIdInAndScheduledAtGreaterThanEqualAndScheduledAtLessThan(ids, startOfDay, startOfNextDay)`, open
  statuses only, by time.
- **Limits** (in memory per API instance with `BucketMap`/`TokenBucket`; the effective limit is the value × the number
  of instances, stated in the README): card lookups `aftercare.desk.card-lookups-per-hour` (default 120, refill 2 per
  minute, 0 disables); other searches `aftercare.desk.searches-per-hour` (default 300, refill 5 per minute, 0
  disables), per staff subject. Over a limit the **controller** returns `ResponseEntity<ApiError>` `429
  RATE_LIMITED` with header `Retry-After` and `details.retryAfterSeconds`, message `Too many card lookups; search by
  name` or `Too many searches; try again later` (the existing `ApiException.rateLimited()` message is for messages and
  is not reused). The first refusal of a subject in a clock hour writes `SEARCH_LIMIT_REACHED` / `PATIENT` (null
  patient), detail `kind=card` or `kind=name`.
- Audit: after the read, `recordAccessBatch(actor, PATIENT_SEARCHED, PATIENT, ids of matches and candidates,
  "by=HEALTH_NUMBER; results=2", null)` (`by=NAME`, `by=DOB`, `by=PHONE` otherwise). A card lookup with zero matches and
  zero candidates writes one row with a null patient and `probeHash = keyedHash("aftercare/audit-probe/v1",
  normalized)`, so repeated probing of one number is findable without storing it. The query text is never stored.
- The request record overrides `toString` (`"PatientSearchRequest[***]"`).

#### `POST /api/patients/quick` — `PATIENT_WRITE` (+ `HEALTH_CARD_CAPTURE` when `healthNumber` is present, else 403)

```jsonc
// request
{ "firstName": "Zzz-Test", "lastName": "Arrivee", "dateOfBirth": "1990-01-15",         // all three required
  "phone": null, "email": null, "preferredLanguage": null,                              // optional
  "contactConsent": null,              // GRANTED | WITHDRAWN | null (not asked)
  "copyContactFrom": null,             // patient id: copy phone, e-mail, language and consent from that file (« Autre enfant du même parent »)
  "healthNumber": "ARRZ90011599", "cardExpiry": "2027-03",                              // optional
  "sharedCardReason": null,            // PARENT_CARD_CHILD_UNDER_1 | OTHER — only to override HEALTH_NUMBER_IN_USE
  "confirmNew": false }                // true to override POSSIBLE_DUPLICATE
// 201
{ "patient": { /* DeskPatientDTO */ }, "warnings": [ "CARD_BIRTH_DATE_MISMATCH" ] }
```

- Validation (`400 VALIDATION_FAILED`, all field errors at once): `firstName`, `lastName` non-blank, max 255, not
  NAM-shaped (§3.1.12); `dateOfBirth` required, in the past, not before 1900-01-01 (same messages as
  `PatientService.validateDateOfBirth`, plus `is required`); `phone` when present matches `Fields.PHONE`; `email` when
  present is an e-mail, max 255; `healthNumber` as in search; `cardExpiry` via `HealthCards.parseExpiry`;
  `copyContactFrom` an existing patient (field message `not found`).
- `sharedCardReason` rules: a caller **without** `CLINICAL_WRITE` may send only `PARENT_CARD_CHILD_UNDER_1`, and only
  when `dateOfBirth` is less than one year before today (else `400`, field `sharedCardReason`, message
  `allowed only for a child under one year`); `OTHER` without `CLINICAL_WRITE` → `403 FORBIDDEN`.
- Duplicate guard, before any write (thrown `ApiException` with `details`, §3.4):
  1. unless `confirmNew` is true, `409 POSSIBLE_DUPLICATE` when any existing patient has
     (a) the same `date_of_birth` **and** the same `last_name_key` **or** the same `first_name_key`; or
     (b) day and month swapped (only when both are ≤ 12 and differ) **and** the same last and first name keys; or
     (c) the same `phone_rev` **and** (the same `first_name_key` or the same `date_of_birth`) — a sibling sharing the
     parent's phone has neither, so « Autre enfant du même parent » does not trip it;
     `details.candidates` = up to 5 `PatientMatchDTO` (`matchedBy` `NAME`, `DOB` or `PHONE`).
  2. `healthNumber` present, its index is on an existing patient and `sharedCardReason` is null →
     `409 HEALTH_NUMBER_IN_USE`, `details.candidates` likewise (`matchedBy = "HEALTH_NUMBER"`).
- Write, one transaction: copy from `copyContactFrom` first (explicit request values win); save the patient
  (`contact_consent` = request value, else the copied value, else `UNKNOWN`; `preferred_channel = SMS` when there is a
  phone and no e-mail, else `EMAIL`; name keys, tokens, `phone_rev`) → then, if a NAM was sent, encrypt with the new
  id, mask, index, `health_number_set_at/by_sub`, `set_source = DESK`, `health_number_shared_reason`,
  `health_card_seen_at = now`, `health_card_seen_by_sub`; expiry with source `STAFF` and `expiry_set_at`.
- Audit (`recordChange`): `PATIENT_CREATED` / `PATIENT`, detail `source=desk` (+ `; copiedContact`); with a NAM
  `HEALTH_NUMBER_SET` / `HEALTH_NUMBER`, detail `source=desk`; with an expiry `HEALTH_CARD_UPDATED`, detail `expiry`;
  with a consent `CONTACT_PREFERENCES_UPDATED`, detail `contactConsent; via=desk`; an override writes
  `DUPLICATE_OVERRIDDEN` / `PATIENT`, detail `kind=NAME_DOB` or `kind=HEALTH_NUMBER; reason=PARENT_CARD_CHILD_UNDER_1`.
- `warnings`: `CARD_BIRTH_DATE_MISMATCH` when the NAM date does not fit the date of birth. Never a rejection.
- Copying the consent of another file is a [PO] question (P11); default: copied, audited.
- The request record overrides `toString`.

#### `PUT /api/patients/{id}/health-card` — `HEALTH_CARD_CAPTURE`

```jsonc
// request — at least one of healthNumber, cardExpiry, seen
{ "healthNumber": "ROYS85522712", "cardExpiry": "2027-03", "seen": true, "sharedCardReason": null }
// 200
{ "card": { /* CardDTO */ }, "warnings": [] }
```

Order of checks: body shape (`400`, field `healthNumber`, message `healthNumber, cardExpiry or seen is required` — so
`{}` answers 400 before the patient lookup) → field formats and the `sharedCardReason` rules of quick create (using the
file's date of birth) → patient (`404 NOT_FOUND`, `Patient not found`) → rules:

| Situation | Result |
|---|---|
| No NAM on file, `healthNumber` valid, index not on another file | set (enc, mask, index, `set_at/by/source=DESK`); `HEALTH_NUMBER_SET`, detail `source=desk` |
| Same number as on file (by index; when `health_number_hash` is null but `health_number_enc` is not, decrypt, compare and write the hash) | no change to the number |
| A different number is on file, the file's `health_number_shared_reason = PARENT_CARD_CHILD_UNDER_1`, the new number is `consistentWithBirthDate` with the file and its index is on no other file | **replace** (enc, mask, index, set fields; `shared_reason` cleared); `HEALTH_NUMBER_SET`, detail `source=desk; replaced=parent-card` |
| A different number is on file (any other case) | `409 HEALTH_NUMBER_MISMATCH`, message `A different health number is on file`; **nothing** is changed (not the expiry either) |
| Index is on another patient, `sharedCardReason` null | `409 HEALTH_NUMBER_IN_USE` with `details.candidates`; nothing changed |
| Index is on another patient, `sharedCardReason` given and allowed | set, `shared_reason` stored; also `DUPLICATE_OVERRIDDEN`, detail `kind=HEALTH_NUMBER; reason=…` |
| `cardExpiry` present | set year, month, source `STAFF`, `expiry_set_at`; `HEALTH_CARD_UPDATED`, detail `expiry` (only when it changed) |
| `seen` true, or `healthNumber` present and accepted | `health_card_seen_at = now`, `health_card_seen_by_sub = actor` (no audit row of its own) |

An expiry in the past is accepted (it is a fact; the status becomes `EXPIRED`). Reception can never clear a number or
replace one except by the infant rule; that stays `PUT` / `DELETE /api/patients/{id}/health-number`
(`CLINICAL_WRITE`), which from now on also maintain the index and the set fields (`set_source = CLINICAL`); the clinical
`PUT` answers `409 HEALTH_NUMBER_IN_USE` with candidates when the index is on another file, unless its request (the
existing `HealthNumberRequest`, which gains an optional `sharedCardReason`) carries one; `DELETE` additionally clears
expiry, source, seen and shared-reason fields. `warnings` as in quick create.

#### `DELETE /api/patients/{id}/health-card` — `HEALTH_CARD_CAPTURE` (desk undo)

Removes a card the caller attached by mistake. Allowed only when `health_number_set_source = DESK`,
`health_number_set_by_sub` = the caller and `health_number_set_at` is less than 10 minutes ago; otherwise `409
INVALID_STATE`, message `Only a card you attached in the last 10 minutes can be removed`. Clears enc, mask, index,
set fields, shared reason and seen fields (the expiry is kept). `200 { card, warnings: [] }`. Audit
`HEALTH_NUMBER_CLEARED` / `HEALTH_NUMBER`, detail `source=desk-undo`. `404` unknown patient.

#### `POST /api/appointments/walk-in` — `APPOINTMENT_WRITE`

```jsonc
// request
{ "patientId": 12, "type": "GENERAL_CONSULT", "specialty": "ORTHOPEDIC_SURGERY", "clinician": null, "durationMinutes": 30 }
// 201 → ArrivalRowDTO
```

`patientId`, `type`, `specialty` required (`400 VALIDATION_FAILED`); `durationMinutes` optional, 5–480, default 30;
`clinician` max 255, not NAM-shaped. `404 NOT_FOUND` for an unknown patient. The questionnaire is
`registry.forAppointment(type, specialty)`; **when none is active the walk-in is created without one** (`questionnaire
= null`, no access link, row `questionnaire: "NONE"`). Creates the appointment with `scheduled_at = now` truncated to
the minute, status `SCHEDULED`, `walk_in = true`, `arrived_at = now`, `arrival_source = DESK`; with a questionnaire it
issues the access link (`accessLinkService.issueForAppointment`, audited `ACCESS_LINK_ISSUED`, detail `source=walk-in`).
It does **not** call `triggers.appointmentCreated` (the patient is standing there). It is a separate service method;
`AppointmentService.create` keeps its "must be in the future" rule and its `409 NO_ACTIVE_QUESTIONNAIRE`. Timeline:
`APPOINTMENT_CREATED` with `Walk-in · <type>` / `Sans rendez-vous · <type>`, then `APPOINTMENT_ARRIVED`. Audit:
`APPOINTMENT_ARRIVED`, detail `source=DESK; walk-in`.

Appointments without a questionnaire (walk-ins only): `AppointmentService.toDto` returns null
`questionnaireDefinitionId`, `questionnaireUrl`, `questionnaireVersion` and `questionnaireMissing = false`;
`POST …/access-code` and `POST …/send-link` answer `409 INVALID_STATE`, message `No questionnaire for this
appointment`; intake endpoints are unreachable (no link). A walk-in never gets the `QUESTIONNAIRE_MISSING` reason (1A
rule), with or without a questionnaire.

#### `POST /api/appointments/{id}/walk-in/undo` — `APPOINTMENT_WRITE`

Undo of a mistaken walk-in, also after the patient filled the questionnaire. Only for `walk_in = true`, open status,
today; otherwise `409 INVALID_STATE`, message `Not a walk-in of today`. No intake → the appointment is deleted through
the existing delete path (link removed, `APPOINTMENT_DELETED` timeline row); intake present → status `CANCELLED`
through the existing status path. `200 { "result": "REMOVED" | "CANCELLED" }`. Audit `APPOINTMENT_ARRIVAL_UNDONE` /
`APPOINTMENT`, detail `walk-in; removed` or `walk-in; cancelled`. `404` unknown id. `DELETE …/arrival` on a walk-in
answers `409 INVALID_STATE`, message `Walk-in arrival cannot be undone; undo the walk-in`.

#### `PUT /api/appointments/{id}/card-note` — `APPOINTMENT_WRITE`

One optional marker for whoever bills, on an arrived row: `{ "note": "NOT_VALID_TODAY" | "NO_CARD" | null }` (null
clears). Allowed when the appointment is open, today and arrived; otherwise `409 INVALID_STATE`. `200` with the
`ArrivalRowDTO`. Audit `APPOINTMENT_CARD_NOTED` / `APPOINTMENT`, detail `note=NO_CARD` or `note=cleared`. It is not
billing, blocks nothing, and is shown on the day board and the appointment detail. A row with a note no longer carries
the `CARD_EXPIRED` reason (the desk has dealt with it); once a new expiry is entered the reason is recomputed from it.
Fee wording stays with the clinic (1C settings guidance text, [PO] P8).

#### Duplicate flags

| Endpoint | Permission | Request → response |
|---|---|---|
| `POST /api/patients/{id}/duplicate-flags` | `PATIENT_WRITE` | `{ "otherPatientId": 15 }` → `201 { id, patientId, otherPatientId, flaggedAt }`; an existing `OPEN` flag of the pair → `200` with it. `400` (missing, same id), `404` either patient. Stored with the smaller id first. Audit `DUPLICATE_FLAGGED` / `PATIENT` on **both** patients (two rows, one transaction), detail `other=flagged` (never the other id in free text) |
| `GET /api/patients/duplicate-flags?status=OPEN` | `PATIENT_READ` | `[ { id, a: DeskPatientDTO, b: DeskPatientDTO, flaggedAt, flaggedByName } ]`, newest first, max 200. Audit `recordAccessBatch(actor, PATIENT_SEARCHED, PATIENT, ids, "list=duplicates", null)` |
| `POST /api/patients/{id}/duplicate-flags/{flagId}/clear` | `PATIENT_WRITE` | → `200`; `CLEARED`, `cleared_*`; audit `DUPLICATE_FLAG_CLEARED` on both. `404` when the flag is not of this patient; `409 INVALID_STATE` when already cleared |

`DeskPatientDTO.possibleDuplicate` is true while an `OPEN` flag names the patient. `DELETE /api/patients/{id}` also
deletes that patient's flags. No merge (§28).

#### Changes to existing endpoints

| Endpoint | Change |
|---|---|
| `POST /api/patients/register` | `PatientDTO`: only `firstName` and `lastName` stay `@NotBlank` (and not NAM-shaped); `email` keeps `@Email @Size(max = 255)`; `phone`, `gender` keep `@Size`; `address` is optional and `Address.city/state/zip` lose `@NotBlank` (keep or add `@Size(max = 255)`). Blank strings are stored as null. New optional query parameter `confirmNew=true`. Same `409 POSSIBLE_DUPLICATE` rule as quick create (it only fires on the facts that were sent). Sets keys, tokens, `phone_rev`. Writes `PATIENT_CREATED`, detail `source=form` (creation is unaudited today). |
| `PUT /api/patients/{id}` | Same relaxed validation; maintains keys, tokens, `phone_rev` and the `*_changed_at` stamps. Consent-reset and `cancelPending` logic unchanged (1C changes only the apply of a proposal). |
| `PUT`, `DELETE /api/patients/{id}/health-number` | maintain / clear the index and set fields; clinical `409 HEALTH_NUMBER_IN_USE` (above). |
| `DELETE /api/patients/{id}` | also deletes the patient's duplicate flags. |
| `GET /api/patients/{id}/medical` | `PatientMedicalDTO.healthNumberMasked` has the new format; the record gains, appended, `cardExpiry` (`"YYYY-MM"`), `cardStatus`, `cardSeenAt`. |
| `GET /api/appointments…` (list, detail) | `AppointmentDTO` and `AppointmentDetailDTO`: questionnaire members nullable (walk-ins); appended `CardNote cardNote`. |
| `POST`, `PUT /api/appointments…` | `clinician` NAM-shaped → `400`. |

### 11.4 Policy, audit, state machines

Rows, same index in `AccessPolicy.RULES` and `AccessMatrix.ROWS` (`ALL` for every row):

| # | Method | Pattern | Permission | Insert | `{}` on `999999` answers |
|---|---|---|---|---|---|
| 1 | POST | `/api/patients/search` | `PATIENT_READ` | directly after `POST /api/patients/register` | 400 |
| 2 | POST | `/api/patients/quick` | `PATIENT_WRITE` | after row 1 | 400 |
| 3 | GET | `/api/patients/duplicate-flags` | `PATIENT_READ` | directly **before** `GET /api/patients/*` | 200 |
| 4 | POST | `/api/patients/*/duplicate-flags` | `PATIENT_WRITE` | after `PUT /api/patients/*/contact-consent` | 400 |
| 5 | POST | `/api/patients/*/duplicate-flags/*/clear` | `PATIENT_WRITE` | after row 4 | 404 |
| 6 | PUT | `/api/patients/*/health-card` | `HEALTH_CARD_CAPTURE` | after `POST /api/patients/*/health-number/reveal` | 400 |
| 7 | DELETE | `/api/patients/*/health-card` | `HEALTH_CARD_CAPTURE` | after row 6 | 404 |
| 8 | POST | `/api/appointments/walk-in` | `APPOINTMENT_WRITE` | after `POST /api/appointments` | 400 |
| 9 | POST | `/api/appointments/*/walk-in/undo` | `APPOINTMENT_WRITE` | after `DELETE /api/appointments/*/arrival` | 404 |
| 10 | PUT | `/api/appointments/*/card-note` | `APPOINTMENT_WRITE` | after row 9 | 404 |

Unchanged on purpose: `PUT`/`DELETE …/health-number` (`CLINICAL_WRITE`), `…/reveal` (`HEALTH_NUMBER_REVEAL`). Check
that the existing matcher is first-match before placing row 3; if it is most-specific-match, place it after row 2.

| Event | Resource | Written | Detail |
|---|---|---|---|
| `PATIENT_SEARCHED` | `PATIENT` | after each search, one row per returned patient, one batch; one row with `probe_hash` for a fruitless card lookup | `by=HEALTH_NUMBER; results=2` / `list=duplicates` |
| `SEARCH_LIMIT_REACHED` | `PATIENT` | first refusal per subject per clock hour | `kind=card` / `kind=name` |
| `PATIENT_CREATED` | `PATIENT` | quick create, register | `source=desk` / `source=form` |
| `HEALTH_NUMBER_SET` (existing) | `HEALTH_NUMBER` | card attached or infant card replaced | `source=desk` / `source=desk; replaced=parent-card` (clinical path: detail stays null) |
| `HEALTH_NUMBER_CLEARED` (existing) | `HEALTH_NUMBER` | desk undo | `source=desk-undo` |
| `HEALTH_CARD_UPDATED` | `HEALTH_NUMBER` | expiry changed | `expiry` |
| `DUPLICATE_OVERRIDDEN` | `PATIENT` | override of either 409 | `kind=…; reason=…` |
| `DUPLICATE_FLAGGED`, `DUPLICATE_FLAG_CLEARED` | `PATIENT` | both patients | `other=flagged` / `other=cleared` |
| `APPOINTMENT_CARD_NOTED` | `APPOINTMENT` | card note set or cleared | `note=…` |
| `ACCESS_LINK_ISSUED` | `APPOINTMENT` | walk-in link | `source=walk-in` |
| `APPOINTMENT_ARRIVED`, `APPOINTMENT_ARRIVAL_UNDONE` | `APPOINTMENT` | walk-in, walk-in undo | `source=DESK; walk-in` / `walk-in; removed` |

**Card on a patient file**:

```
NONE ──desk: PUT health-card {healthNumber}──▶ UNKNOWN ──{cardExpiry}──▶ OK | EXPIRING | EXPIRED (by date)
NONE ──{cardExpiry} only──▶ OK | EXPIRING | EXPIRED with onFile=false
on file ──same number scanned──▶ unchanged, seen_at refreshed (also when the patient is already arrived)
on file (set by me, at the desk, < 10 min) ──DELETE health-card──▶ NONE (expiry kept)
on file with PARENT_CARD_CHILD_UNDER_1 ──desk: own card consistent with the infant's birth date──▶ replaced
on file ──any other different number at the desk──▶ 409 HEALTH_NUMBER_MISMATCH (clinician: PUT health-number replaces)
on file ──clinician: DELETE health-number──▶ NONE (expiry, source, seen, reason cleared)
```

**Walk-in**: `created (arrived, SCHEDULED) ──walk-in/undo, no intake──▶ deleted` · `──walk-in/undo, intake──▶
CANCELLED` · then the normal status machine.

**Duplicate flag**: `OPEN ──clear──▶ CLEARED` (final; a new flag of the pair is a new row).

### 11.5 Frontend

#### The box in 1B (replaces the 1A rules of §7.3 where they differ)

The local filter of §7.3 stays. Additionally:

| Box text (Enter) | Behaviour |
|---|---|
| NAM-shaped (`extractNam`) | (1) copy to the in-memory `pendingCard = { nam, at }`, (2) clear the box at once and show « Carte lue ✓ » in its place, (3) `POST /patients/search {healthNumber}`. Users without `HEALTH_CARD_CAPTURE` get « Recherche par carte non permise pour votre rôle » and no request. |
| Name or date with no local row | `POST /patients/search {query}` / `{dateOfBirth}`; results under « Autres dossiers » above the « Nouveau patient » item |
| 4–10 digits that are not a date (§7.3) and not an expiry answer (below) | `POST /patients/search {phoneDigits}` |

| Highlighted item | Enter does |
|---|---|
| Expected row (today) | arrive |
| Row already on place | nothing; announces « Déjà sur place » (after a card scan, also `PUT …/health-card {seen:true}`) |
| Search result with an appointment today | moves the highlight to that row (a second Enter arrives) |
| Search result without an appointment today | opens the **result panel** under it: name, birth date, « Ouvrir le dossier » (`Shift+Enter`) and the button « Sans rendez-vous ». Enter never opens the walk-in form directly (a phone caller looked up in the box is never turned into a visit) |
| « Nouveau patient » (always the last result; the only one when nothing matched) | opens the quick-patient drawer |

Card results:

| Search result | Display and keys |
|---|---|
| One match with an open appointment today | highlight that row with « Carte reconnue »; Enter → `POST …/arrival`, then without blocking `PUT …/health-card {seen:true}` (the number matched, so it is not sent again) |
| Two or more matches | **nothing is highlighted**; banner « Même carte sur n dossiers — vérifiez la date de naissance » with « Signaler comme doublons »; the user types letters of the last name until one match remains (below) |
| No match, candidates | « Carte inconnue. Est-ce l'un de ces dossiers ? » with the candidates (name, birth date, today's appointment); **nothing is highlighted**: Enter on a candidate needs at least 2 typed letters in the box that are a prefix of exactly one candidate's last-name parts; then Enter → `PUT …/health-card {healthNumber}` → if it has an appointment today `POST …/arrival`, else the result panel |
| No match, no candidate | « Aucun dossier avec cette carte. Tapez le nom, ou créez le dossier. »; typing a name filters; Enter on a row whose `card.onFile` is false → `PUT …/health-card` then arrival |
| `409 HEALTH_NUMBER_MISMATCH` on attach | **no arrival call**; banner « Ce dossier contient déjà un autre numéro. Vérifiez le patient ou demandez au personnel clinique. » with « Noter l'arrivée sans la carte (Entrée) »: Enter arrives the row without touching the card |
| `409 HEALTH_NUMBER_IN_USE` on attach | the other file(s) shown with « Utiliser ce dossier »; « Enfant de moins d'un an sur la carte d'un parent » only when the target is under one year; « Autre raison » only for `CLINICAL_WRITE` |

**Undo after a card action**: the toast of an arrival that also attached a card reads « Arrivée de Sophie R. notée ·
carte ajoutée · Annuler (Ctrl+Z) »; undo sends `DELETE …/arrival` **and** `DELETE …/health-card`.

**Expiry answer in the box (no focus move, D35)**: after an arrival made with a card whose status is then `UNKNOWN` or
`EXPIRED`, the toast adds « Expiration ? Tapez-la puis Entrée » and stays 10 s. While it is visible, a box text that
`parseCardExpiry` accepts is echoed in the toast (« → expire mars 2027, Sophie R. ») and Enter sends `PUT
…/health-card {cardExpiry}` for **that** patient; anything else is handled as usual. `parseCardExpiry(text)` (in
`shared/ramq.util.ts`) accepts `MMAA`, `MM AA`, `MM-AA`, `MM/AA`, `MM-AAAA`, `MM/AAAA`, `AAAA-MM`, returns
`"YYYY-MM"` (two-digit years are 20YY) and returns null outside [today − 24 months, today + 10 years] (so « 1103 » is
refused with « vérifiez l'année »). The order printed on real cards of both generations is checked with the scanner
test (§29 Q6) before release; if it differs, only this function changes. A 4-digit text that is not an accepted
expiry is a phone search.

**Family arrivals**: after an arrival whose row has `relatedAppointmentIds` still expected, the toast adds « Aussi :
Léa (10 h 15), Noah (10 h 15) — Entrée pour noter leur arrivée »; with the box empty, Enter arrives them (one `POST`
each) and Ctrl+Z undoes the whole action. Precedence when several things wait for an empty-box Enter: an open panel,
then the expiry answer, then family arrivals.

**Scan guard (D35)**: directive `[fdScanGuard]` (`front-desk/scan-guard.directive.ts`) on every `input` and `select`
of the module except the box. It records keystroke times; when `isBurst` (average gap under 35 ms over at least 12
characters) and `extractNam` finds a number, it cancels the Enter (no form submit; Enter is also ignored for 100 ms
after any burst), puts the field's previous value back, and hands the number to the box flow (`pendingCard`; if the
quick-patient drawer is open its card line shows « Carte lue ✓ »). `scan-input.ts` (pure, with spec) exposes
`isBurst(timestamps: number[]): boolean`.

**Walk-in panel**: opened by « Sans rendez-vous » on a result panel or after a quick create. Two selects pre-filled
from `localStorage['aftercare.fd.walkIn']` (`{type, specialty}`, not PHI; try/catch); when the pair is not in
`walkInOptions`, the line « Pas de questionnaire pour ce choix — la visite sera notée sans questionnaire ». Focus
returns to the box, whose placeholder becomes « Entrée : créer la visite sans rendez-vous · Tab : changer le type »;
Enter with an empty box → `POST /appointments/walk-in`; the row appears in « Sur place » with the tag « Sans
rendez-vous »; toast with undo (`POST …/walk-in/undo`; the toast says « Visite retirée » or « Visite annulée »).

**Quick-patient drawer** (`app-quick-patient`; Escape, Tab trap and focus return from a new `FdDrawerDirective`;
opening the drawer by Enter moves focus to its first field, closing it returns focus to the box). Fields: Prénom*,
a « ⇄ » button (swaps Prénom and Nom), Nom* (pre-filled from the box text: last token → `lastName` when two tokens
were typed), Date de naissance* (one text input, placeholder `AAAA-MM-JJ`, also accepts `JJ/MM/AAAA` and
`JJMMAAAA`; pre-filled from `pendingCard` **only when `birthDatesFromRamq` gives exactly one date**, with « Date lue sur
la carte — vérifiez »), **Téléphone** (visible, optional), and — once a phone or an e-mail is entered — « Accepte les
messages de la clinique : Oui / Non » (nothing selected by default). Under « Plus » (collapsed): Courriel, Langue,
Expiration de la carte. Card line: with a `pendingCard`, « Carte lue ✓ » and a « Retirer » link (the number itself is
not displayed); without one, an optional `.mono` field « Numéro d'assurance maladie » (`maxlength=14`,
`autocomplete="off"`) for holders of `HEALTH_CARD_CAPTURE`. When the previous quick create on this page was less than
10 minutes ago, a button « Autre enfant du même parent » at the top sets `copyContactFrom` to that patient, pre-fills
Nom and shows « Coordonnées copiées de Léa Tremblay ». Sex or gender is never derived from the NAM and not asked here.
Enter submits (except right after a burst). `409 POSSIBLE_DUPLICATE` / `HEALTH_NUMBER_IN_USE`: the candidates appear
at the top of the drawer; the focused primary button is « Utiliser ce dossier » (closes the drawer and highlights that
patient or opens its result panel); the secondary button « Créer quand même » re-sends with `confirmNew: true`, or for
`HEALTH_NUMBER_IN_USE` after the allowed `sharedCardReason` choice. After a create, the result panel of the new patient
opens (« Sans rendez-vous » one click away).

**Duplicate flag**: when a search returns two or more results, each result's menu (`app-row-menu`) lists « Doublon de :
<name, birth date> » for the others (one click → `POST …/duplicate-flags`); rows and results with
`possibleDuplicate` show the neutral chip « Doublon possible signalé ».

**Fix panel additions**: `CARD_EXPIRED`, `CARD_EXPIRING`, `CARD_EXPIRY_UNKNOWN`, `CARD_NOT_ON_FILE`: « expire
MM-AAAA » (or « aucune date ») and an inline field « Expiration (MM-AAAA) » for holders of `HEALTH_CARD_CAPTURE`
(guarded); for `CARD_NOT_ON_FILE` the hint « Lisez ou tapez la carte dans la zone de recherche, puis choisissez ce
dossier ». On an arrived row with `CARD_EXPIRED` or `CARD_NOT_ON_FILE`: two buttons « Carte non valide aujourd'hui » /
« Pas de carte » (`PUT …/card-note`), shown as a neutral chip afterwards with « Retirer ». `CONTACT_MISSING` and
`DOB_MISSING`: « Compléter le dossier » → `/patients/{id}?edit=1`.

KPI row gains « Sans rendez-vous ». States gain: `429` → inline under the box « Trop de recherches par carte.
Continuez avec le nom. » / « Trop de recherches. Réessayez dans {n} min. » (from `details.retryAfterSeconds`).

#### Other screens in 1B

| Screen | Change |
|---|---|
| Day board, appointment detail, badge | a `null` questionnaire shows « Sans questionnaire » (no « Questionnaire manquant », no send-link button); `cardNote` shows a neutral chip (« Carte non valide aujourd'hui » / « Pas de carte ») on the day board row and in the detail `dl.kv`; walk-ins show the tag « Sans rendez-vous » |
| Patients page create drawer | `isFormValid()` requires first and last name only; phone visible; consent radios as in the quick drawer (sent with `PUT …/contact-consent` after the create); on `409 POSSIBLE_DUPLICATE` shows the candidates with « Utiliser ce dossier » (navigates to the file) and « Créer quand même » (`?confirmNew=true`); gender select gains an empty option |
| Patients page search | a term that passes `isValidRamq` is not written to `?q=` and shows the hint `patients.search.cardHint`; a filter chip « Doublons signalés » lists `GET /patients/duplicate-flags` pairs with « Ouvrir » on each file |
| Patient edit drawer | same relaxed validation |
| Patient file (`patient-detail`) | `?edit=1` opens the edit drawer on load, then the parameter is removed with `replaceUrl`; **null-safe** hero line and `dl.kv` (email, phone, gender, `address.city/state/zip` may be null: show « — »); header chip « Doublon possible signalé » with « Retirer le signalement » for `PATIENT_WRITE` |
| Patients list | null-safe `email`, `phone`, city |
| Medical tab | the new mask as returned; « expire MM-AAAA » with `cardChip`, and « Carte vue le … »; clinicians may edit the expiry (same `PUT …/health-card`) |

#### Shared web contract additions (P1B-FE-0)

- `W/models/arrival.model.ts`: `CardStatus`, `Card { onFile; expiry: string | null; status: CardStatus; seenAt:
  string | null; expirySource: 'STAFF' | 'PATIENT' | null }`; `DeskPatient` gains `card?: Card; possibleDuplicate?:
  boolean` (optional so 1A fixtures compile); `ArrivalRow` gains `cardNote?: { note: CardNote; at: string; byName:
  string | null } | null; relatedAppointmentIds?: number[]`; `Arrivals` gains `walkInOptions?: { type; specialty }[]`;
  `PatientMatch`, `PatientSearchResult` (`mode: 'HEALTH_NUMBER' | 'NAME' | 'PHONE'`), `QuickPatientRequest`,
  `HealthCardRequest`, `WalkInRequest`, `DuplicateFlag`, `TodayAppointment`.
- `W/models/patient.model.ts`: `email`, `phone`, `gender` become `string | null`, `address` becomes `Address | null`
  and `Address.city/state/zip` `string | null` (with the fixtures). `W/models/medical.model.ts`: optional
  `cardExpiry?`, `cardStatus?`, `cardSeenAt?`. `W/models/appointment.model.ts`: questionnaire members nullable,
  `cardNote?: CardNote | null`. `W/models/api-error.model.ts`: `details?: { candidates?: PatientMatch[];
  attemptsLeft?: number; retryAfterSeconds?: number; reason?: string }`. `W/models/me.model.ts`: `Permission` gains
  `'HEALTH_CARD_CAPTURE'`. `W/models/audit.model.ts`: the 1B actions.
- `ArrivalService` gains `walkIn(body)`, `undoWalkIn(id)`, `setCardNote(id, note)`; `PatientDeskService` gains
  `search(body)`, `quickCreate(body)`, `setHealthCard(patientId, body)`, `removeHealthCard(patientId)`,
  `flagDuplicate(patientId, otherPatientId)`, `duplicateFlags()`, `clearDuplicateFlag(patientId, flagId)`.
- `status.ts`: `cardChip(card)` (`OK` good, `EXPIRING` warning, `EXPIRED` critical, `UNKNOWN` info, `NONE` neutral,
  keys `chip.card.<STATUS>`), `cardNoteChip(note)` (neutral), `reasonChip` gains `CARD_EXPIRED` critical,
  `CARD_EXPIRING` warning, `CARD_NOT_ON_FILE` neutral, `CARD_EXPIRY_UNKNOWN` info, `POSSIBLE_DUPLICATE` neutral.
- `ramq.util.ts`: `birthDatesFromRamq(nam, todayIso)`, `parseCardExpiry(text, todayIso)`, `formatCardExpiry("2027-03")
  → "03-2027"`, `cardExpiryLabel("2027-03", lang)` → « mars 2027 » / "March 2027", `looksLikeNam(text)`.
- Icons `'id-card' | 'user-plus'`. Core keys: `chip.card.*`, `chip.reason.CARD_*`, `chip.reason.POSSIBLE_DUPLICATE`,
  `chip.cardNote.*`, `appts.noQuestionnaire`, `error.code.POSSIBLE_DUPLICATE`, `error.code.HEALTH_NUMBER_IN_USE`,
  `error.code.HEALTH_NUMBER_MISMATCH`, `error.field.cardExpiry`, `error.field.looksLikeHealthNumber` (« Ce champ
  ressemble à un numéro d'assurance maladie. » / "This looks like a health insurance number."),
  `patients.duplicate.*`, `patients.search.cardHint`, `patients.duplicates.filter`, enum groups `cardNote`,
  `sharedCardReason`, the 1B audit actions. `FIELD_MESSAGE_KEYS` gets `'cardExpiry|must be YYYY-MM'` and
  `'*|looks like a health number'`. Role-matrix grid: `HEALTH_CARD_CAPTURE` for all four roles.

Budget as in §7.10. 1B eager additions: the patients page (`PatientsComponent` is eager) and the extra core strings and
chip builders; everything else is in lazy chunks.

### 11.6 Seed data (`LocalDataSeeder`, only on an empty database)

Add to `seedFileData()`: Marie's card expiry = the month 24 months after today (source `STAFF`); Jean's = the month
before today (expired). Sophie keeps no NAM and no expiry. The seeder sets no hash and no keys: the backfill runner
fills them at the same startup. `LocalProfileTests`: after the backfill both seeded NAMs have a hash, every patient
has name keys and tokens, the seeded masks have the new format.

Test cards for the scripts: Sophie Roy, born 1985-02-27 → a NAM of the right shape is `ROYS85522712` (month 52 =
February + 50). Test patient for creation: « Zzz-Test Arrivee », born 1990-01-15, NAM `ARRZ90011599`; sibling « Zzz-Test
Cadet », born 2019-06-03.

### 11.7 Work packages

Contract packages first (BE-0 and FE-0, in parallel with each other), then the others in parallel.

**P1B-BE-0 — backend contract (first)**. Owns: create `V8__health_card_and_desk.sql`; create `M/Enums/CardStatus.java`,
`SharedCardReason.java`, `CardNote.java`; edit `Permission`, `AuditAction`, `RolePermissions`, `AccessPolicy` (ten
rows); edit `M/Models/Patient.java`, `Appointment.java`, `AuditEvent.java`, `M/Mappers/PatientMapper.java` (ignores);
create `M/Models/PatientDuplicateFlag.java`, `M/Repositories/PatientDuplicateFlagRepository.java`; edit
`M/Repositories/AppointmentRepository.java` (the patient-ids-and-day finder; **BE-B owns the file afterwards**); edit
`M/Services/PhiCrypto.java`, `HealthNumbers.java`, `AuditService.java` (`recordAccessBatch`), `DeskPatients.java`;
create `NameKeys.java`, `PhoneKeys.java`, `HealthCards.java`; create DTO records `CardDTO`, `PatientMatchDTO`,
`TodayAppointmentDTO`, `CardNoteDTO`, `WalkInOptionDTO`; append to `DeskPatientDTO`, `ArrivalRowDTO`, `ArrivalsDTO`
(mechanical call-site edits in `ArrivalService`); edit `M/Exceptions/ApiError.java`, `ApiException.java`,
`GlobalExceptionHandler.java` (`details`; keep the four-argument `ApiError` constructor); tests: edit
`AccessMatrix`, `MeControllerTests`, `MigrationTests`, `IntegrationTest` (`newPatientMinimal`, `uniqueNam()` — a
well-formed NAM unique per call, never `TREM68541212`), `PhiCryptoTests`, `HealthNumbersTests`, and the mechanical mask
expectation in `PatientFileControllerTests`; create `NameKeysTests` (« Gagnon-Tremblay », « de la Tour »,
« Jean-François », « St-Pierre » = « Saint-Pierre »), `PhoneKeysTests`, `HealthCardsTests`, `ApiErrorDetailsTests`.
Acceptance: `mvn test` green except `AccessPolicyCoverageTests`; `keyedHash` is deterministic, 64 lowercase hex
characters, differs between labels, from `SHA-256(value)` and between two PHI keys, and its input never appears in an
exception message; `birthDates("TREM68541212", 2026-11-26)` = `[1968-04-12]`; a `YY` of `20` gives two dates, newest
first; `HealthCards.status`: last day of the expiry month is `EXPIRING`, the day after is `EXPIRED`; existing error
bodies are unchanged (no `details` member when null); V8 on H2 rewrites a V7 mask.

**P1B-BE-A — patients and card** (after BE-0). Owns: create `M/controller/PatientDeskController.java` (search, quick,
health-card PUT and DELETE), `M/Services/PatientSearchService.java`, `PatientDeskService.java`,
`HealthCardService.java`, `M/Services/jobs/HealthNumberIndexBackfill.java`, `M/config/DeskProperties.java`, request
and response records (`PatientSearchRequest`, `PatientSearchResponse`, `QuickPatientRequest`, `QuickPatientResponse`,
`HealthCardRequest`, `HealthCardResponse`); edit `M/Services/PatientService.java` (relaxed DTO, keys, stamps,
NAM-shaped names, duplicate guard on register, clinical index and `IN_USE`, flags deleted with the patient),
`PatientFileService.java`, `M/Models/PatientDTO.java`, `M/Models/Address.java`, `M/Models/Dto/PatientMedicalDTO.java`,
`M/Models/Dto/HealthNumberRequest.java` (`sharedCardReason`), `M/controller/UserController.java`,
`M/Repositories/PatientRepository.java`, `M/config/PropertiesConfig.java`, `R/application.yml`
(`aftercare.desk.card-lookups-per-hour: 120`, `aftercare.desk.searches-per-hour: 300`); create
`T/controller/PatientSearchTests.java`, `QuickPatientTests.java`, `HealthCardTests.java`, `DeskRedactionTests.java`,
`T/Services/HealthNumberIndexBackfillTests.java`; edit `T/PatientControllerTests.java`,
`T/controller/PatientFileControllerTests.java`, `T/Services/notifications/RecipientsTests.java`.
Acceptance:
- Search by a NAM from `uniqueNam()` returns that patient with `matchedBy = HEALTH_NUMBER`; an unknown, well-formed NAM
  returns `matches: []` with the same response shape and writes one audit row with a `probe_hash` and no patient;
  candidates are only files **without** a NAM whose date of birth is the card's date; at most 8 and 5; two files with
  one NAM → `SHARED_CARD`.
- Name search finds « Gagnon-Tremblay » by `tremblay`, « de la Tour » by `de la tour`, « Jean-François » by `jean fr`
  and `jeanfr`, « Saint-Pierre » by `st pierre`; phone search finds a patient by the last 4 digits.
- No response of these endpoints contains the strings `healthNumber`, `healthNumberMasked`, the NAM or its mask
  (assert on the raw JSON), for every role (`DeskRedactionTests`).
- RECEPTION: search by NAM 200; `PUT health-card` on an empty file 200; on a file with another number 409 and the
  stored ciphertext is unchanged; infant rule: a file with `PARENT_CARD_CHILD_UNDER_1` accepts a consistent number
  and refuses an inconsistent one (409); `sharedCardReason: OTHER` → 403, `PARENT_CARD_CHILD_UNDER_1` on a 3-year-old
  → 400; `DELETE health-card` by the same subject within 10 minutes 200, by another subject or after 10 minutes 409;
  `POST …/reveal` still 403; `PUT …/health-number` still 403.
- The 403 branch for a role without `HEALTH_CARD_CAPTURE` is unit-tested on the service with a mocked security context
  (no such role exists today).
- `quick`: three fields create a patient; with a NAM the row has `health_number_enc` decryptable with AAD
  `patient:{newId}`, a hash equal to `blindIndex`, `health_card_seen_at` and `set_source = DESK`; a failure after the
  insert rolls the patient back; the duplicate rules (a), (b) and (c) each give 409 with candidates, a sibling with the
  same phone and another first name and birth date gives 201, `confirmNew` → 201 and one `DUPLICATE_OVERRIDDEN`;
  `copyContactFrom` copies phone, e-mail, language and consent; a NAM-shaped first name → 400.
- Audit: one `PATIENT_SEARCHED` row per result; the detail never contains the query; the 301st name search in an hour
  → 429 with `Retry-After` and one `SEARCH_LIMIT_REACHED`; the 121st NAM lookup → 429; a name search still works then.
- `PUT …/health-number` (clinical) updates the hash, answers 409 `HEALTH_NUMBER_IN_USE` for a number on another file;
  `DELETE` nulls hash, expiry, source, seen and reason.
- `register` accepts a body with only first and last name; `invalidEmailReturnsBadRequest` still passes;
  `missingAddressReturnsBadRequest` becomes `missingAddressIsAccepted`; a patient with no e-mail yields `NO_RECIPIENT`
  for the e-mail channel; `PUT /api/patients/{id}` that changes the phone stamps `phone_changed_at`.
- Backfill: idempotent (second run changes nothing), fills keys, tokens, phones and hashes, logs counts only (capture
  the log and assert it contains no seeded NAM and no patient name).
- Test data uses `uniqueNam()` and « Zzz-Test … » names; assertions are scoped to the ids the test created.

**P1B-BE-B — appointments at the desk** (after BE-0). Owns: edit `M/controller/ArrivalController.java` (walk-in, walk-in
undo, card note), `M/Services/ArrivalService.java` (card reasons input, family ids, `walkInOptions`, card note, flag
lookup through `PatientDuplicateFlagRepository.findPatientIdsWithOpenFlag`), `M/Services/DeskStateCalculator.java`,
`M/Services/AppointmentService.java` (walk-in, undo, nullable questionnaire, clinician check, card note),
`M/controller/AppointmentController.java`, `M/Models/Dto/AppointmentDTO.java`, `AppointmentDetailDTO.java`,
`M/Repositories/AppointmentRepository.java` (after BE-0); create `M/Models/Dto/WalkInRequest.java`,
`CardNoteRequest.java`, `WalkInUndoResponse.java`; create `T/controller/WalkInTests.java`, `CardNoteTests.java`,
`FamilyRowsTests.java`; edit `T/controller/ArrivalTests.java`, `T/controller/AppointmentControllerTests.java`.
Acceptance: walk-in with a mapped type/specialty: 201, `walk_in = true`, arrived, an access link exists and is usable,
**no** outbox row was created; walk-in with an unmapped pair: 201, `questionnaire: "NONE"`, no link, no
`QUESTIONNAIRE_MISSING`, `send-link` → 409; `create` still rejects a past `scheduledAt` and an unmapped pair;
walk-in undo removes a walk-in without intake and cancels one with an intake; `DELETE …/arrival` on a walk-in → 409;
card note only on an arrived row of today, removes `CARD_EXPIRED` from that row, shows in `AppointmentDTO`; family:
two children with the parent's phone at 10:15 list each other, a stranger with the same last name at 13:00 does not;
`walkInOptions` lists exactly the active pairs; desk reasons `CARD_EXPIRED` and the card notices follow §11.2.

**P1B-BE-C — duplicate flags** (after BE-0). Owns: create `M/controller/DuplicateFlagController.java`,
`M/Services/DuplicateFlagService.java`, `M/Models/Dto/DuplicateFlagDTO.java`, `DuplicateFlagRequest.java`; create
`T/controller/DuplicateFlagTests.java`. Acceptance: flag, idempotent re-flag, clear, 404 on a foreign flag, two audit
rows per change, the list returns names and birth dates only (no contact values), `possibleDuplicate` true on both
patients in `GET arrivals` and in search results while open.

**P1B-BE-D — seed and docs** (after BE-A's backfill exists). Owns: edit `M/config/LocalDataSeeder.java`,
`T/config/LocalProfileTests.java`, `aftercare-api/README.md` (migration list up to V8, the new endpoints, the scanner
setup note: keyboard mode, Enter suffix, test with Caps Lock on; "limits are per instance"; "drop request paths under
`/api/public/q/` from access logs" for later phases). Acceptance: §11.6; re-running the seeder is a no-op.

**P1B-FE-0 — web contract (first)**. Owns the additions listed under "Shared web contract additions" (models with their
fixtures, the two services and specs, `status.ts`, `ramq.util.ts` + spec, icons, core dictionaries, `api-errors.ts`,
`enum-values.ts`, `enum-key.ts`, `role-matrix.spec.ts` grid, `fixtures.ts`, `page-harness.ts`). Acceptance: build with
no budget warning (number reported); `i18n:check` 0; unit tests green; `parseCardExpiry` spec cases (`0327`, `03/27`,
`2027-03`, `1103` → null, `03-2099` → null).

**P1B-FE-A — Arrivals module** (parallel). Owns `W/components/front-desk/**` (new: `quick-patient/**`, `walk-in/**`,
`result-panel/**`, `card-banner/**`, `scan-guard.directive.ts` + spec, `scan-input.ts` + spec, `fd-drawer.directive.ts`
+ spec; edits of the 1A components), `front-desk.*.ts` dictionaries, `S/front-desk.css`, its `describe` blocks in
`i18n.pseudo.spec.ts` and `fr-ui.spec.ts`. Acceptance:
- A NAM-shaped value: the box is emptied before the request leaves; the NAM never appears in `location`,
  `localStorage`, `sessionStorage`, `document.title` or `console` (spies); `pendingCard` is null after 2 minutes
  (fake timers).
- Candidates are never pre-highlighted; Enter with fewer than 2 letters or letters matching two candidates sends
  nothing; two matches show the banner and highlight nothing.
- `409 HEALTH_NUMBER_MISMATCH` on attach → no arrival request; Enter on the banner then sends exactly one arrival.
- A burst typed into « Prénom » of the open drawer does not submit, restores the field, and shows « Carte lue ✓ »; a
  burst into the expiry field of a fix panel likewise; `.focus()` is never called on anything but the box, the
  drawer's first field on open, and the box on close.
- Expiry answer: `0327` + Enter while the toast is visible sends `PUT …/health-card {cardExpiry:"2027-03"}` for the
  toast's patient; after the toast is gone `0327` is a phone search.
- Enter on a result without an appointment today opens the result panel, never `POST /appointments/walk-in`.
- Quick patient: three fields + Enter sends the body; « ⇄ » swaps; `409` shows candidates with « Utiliser ce dossier »
  focused; « Créer quand même » re-sends with `confirmNew: true`; « Autre enfant du même parent » sends
  `copyContactFrom`.
- Family toast: Enter with an empty box arrives the related rows; Ctrl+Z undoes all of them.
- Walk-in: the « sans questionnaire » line for an unmapped pair; undo calls `walk-in/undo`.
- Strings, glyph + word, ≥ 44 px, 390 px and 1440 px screenshots in both languages.

**P1B-FE-B — appointment screens** (parallel). Owns the appointment files of the §9 table. Acceptance: null questionnaire
shown as « Sans questionnaire » with no send-link button; card-note chip on the day board and in the detail; walk-in
tag; existing specs green.

**P1B-FE-C — patient screens** (parallel). Owns `W/components/patients/**`, `W/components/patient-file/patient-edit/**`,
`patient-medical/**`, `W/components/patient-detail/**`, `W/Services/Patient.service.ts` (+ spec; `addPatient(p,
confirmNew?)`), `W/Services/PatientFile.service.ts` (+ spec), `W/i18n/dict/patient-file.*.ts`. Acceptance: the
patient file renders a patient with only first and last name (no `address`, `email`, `phone`, `gender`) without an
error; `/patients/{id}?edit=1` opens the drawer once; a patient can be created with first and last name only; a
NAM-shaped search term is not written to `?q=`; the duplicate filter lists pairs; the Medical tab shows « expire
03-2027 » with the right chip and the new mask.

**Integration gate for 1B (lead)**: as for 1A, plus the API log of the whole script contains no NAM, and `psql` shows
no `health_number_masked` value with four letters.

### 11.8 End-to-end test script, phase 1B

Setup: reset the local database, start the API and the web app; dev identity `{role:'RECEPTION'}`. Seeded today:
Marie 10:00 (`GO`, card on file, expires in 24 months), Jean 14:30 (`CHECK`: questionnaire missing, card expired),
Sophie 16:00 (`CHECK`, no card).

| # | As RECEPTION | Expected |
|---|---|---|
| 1 | Open Arrivals | four KPIs; Jean shows « Carte expirée » and « Questionnaire manquant »; Sophie « Pas de carte au dossier » (neutral) |
| 2 | Type `TREM68541212`, Enter (or scan a test barcode of that value) | the box empties at once and shows « Carte lue ✓ »; Marie's row highlighted with « Carte reconnue »; Enter → arrived; toast |
| 3 | Type `ROYS85522712`, Enter | « Carte inconnue. Est-ce l'un de ces dossiers ? » lists Sophie Roy (born 1985-02-27); nothing highlighted; Enter does nothing |
| 4 | Type `ro`, Enter | card attached, Sophie on place; toast « … carte ajoutée · Expiration ? »; focus still in the box |
| 5 | Type `0327` | the toast echoes « → expire mars 2027, Sophie R. »; Enter → chip « Carte au dossier » |
| 6 | Arrive Jean (`gagn`, Enter) and expand his row; click « Carte non valide aujourd'hui » | neutral chip « Carte non valide aujourd'hui »; « Carte expirée » reason gone from his row; the day board and his appointment detail show the note |
| 7 | Type `0102` (the last 4 digits of Jean's seeded phone `418-555-0102`), Enter | the phone search finds Jean; his row is highlighted and Enter announces « Déjà sur place »; nothing else is recorded |
| 8 | Type `ARRZ90011599`, Enter | « Aucun dossier avec cette carte » and « Nouveau patient » highlighted |
| 9 | Enter; type `Arrivee`, Tab, `Zzz-Test`, then « ⇄ »; the date shows 1990-01-15 with « Date lue sur la carte — vérifiez »; type phone `514-555-0142`, « Oui » to messages; Enter | patient created; the result panel shows « Sans rendez-vous » |
| 10 | Click « Sans rendez-vous », choose a type and specialty pair **with** a questionnaire, Enter | new row under « Sur place » with « Sans rendez-vous »; KPI 1; the row's link panel works |
| 11 | « Nouveau patient » → « Autre enfant du même parent »; Prénom `Zzz-Test Cadet`, date 2019-06-03; Enter | created with the copied phone (open the file: same phone, consent « Oui »); no duplicate warning |
| 12 | Walk-in for the child with a pair **without** a questionnaire | the line « Pas de questionnaire pour ce choix… »; Enter creates the row with « Sans questionnaire »; no « Questionnaire manquant » |
| 13 | Ctrl+Z (box empty) within 6 s | « Visite retirée »; the row is gone |
| 14 | Open « Nouveau patient » again, enter `Zzz-Test` / `Arrivee` / `15/01/1990`, Enter | « Doublon possible » with the existing file and « Utiliser ce dossier » focused |
| 15 | With the drawer open, scan (or paste quickly with a burst) `ROYS85522712` into « Prénom » | the drawer is not submitted; « Prénom » keeps its value; « Carte lue ✓ » appears in the card line |
| 16 | Search `zzz-test`; on one result's menu choose « Doublon de : Zzz-Test Cadet » | both rows show « Doublon possible signalé »; Patients → « Doublons signalés » lists the pair |
| 17 | Open Patients, type `TREM68541212` in the search | the URL has no `q=`; the hint about the Arrivals screen is shown |
| 18 | Open the file of « Zzz-Test Arrivee » created in step 9 with only a phone | the page renders, empty fields show « — » |
| 19 | Switch to ADMIN, Marie's file → access log | patient searched, arrival recorded, by « Dev Reception » |
| 20 | As RECEPTION, call `POST /api/patients/{id}/health-number/reveal` with the dev token | 403 |
| 21 | Repeat steps 2–5 at 390 × 844 | no horizontal scroll |

Test data created: « Zzz-Test Arrivee », « Zzz-Test Cadet », one duplicate flag, one walk-in; say so in the report.

---
# PHASE 1C — Pre-visit (« Préparer ma visite »)

Ships after the 1B gate (it fills `ArrivalRowDTO.previsit` and adds chips). The whole feature is behind the clinic
switch `previsit_enabled`, **default off**: with the switch off, `/q/{code}` behaves exactly as today and the message
texts are today's. The notice-and-consent step is shown only once the clinic has entered a notice text and version (the
wording is the privacy officer's). Go-live preconditions: §2.

## 12. Phase 1C — data model and API

### 12.0 Migration V9

File: `R/db/migration/common/V9__previsit.sql`:

```sql
CREATE TABLE appointment_previsits (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    appointment_id BIGINT NOT NULL,                      -- no FK; deleted with the appointment by the service
    started_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,     -- set by the first previsit write (attendance, cancel request or identity)
    attendance_confirmed_at TIMESTAMP(6) WITH TIME ZONE,
    completed_by_helper BOOLEAN DEFAULT FALSE NOT NULL,
    identity_failures INTEGER DEFAULT 0 NOT NULL,
    identity_locked_at TIMESTAMP(6) WITH TIME ZONE,
    identity_resets INTEGER DEFAULT 0 NOT NULL,
    identity_passed_at TIMESTAMP(6) WITH TIME ZONE,
    session_hash VARCHAR(64),
    session_link_id BIGINT,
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
    new_value_enc VARCHAR(1024),                         -- PhiCrypto.encrypt(value, patientId); NULL as soon as not PENDING
    status VARCHAR(10) NOT NULL,
    submitted_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    submitted_by VARCHAR(255) NOT NULL,                  -- patient:link:{linkId}
    decided_at TIMESTAMP(6) WITH TIME ZONE,
    decided_by_sub VARCHAR(255),
    decided_by_name VARCHAR(255),
    CONSTRAINT patient_change_requests_field_check CHECK (field IN ('EMAIL', 'PHONE')),
    CONSTRAINT patient_change_requests_status_check CHECK (status IN ('PENDING', 'APPLIED', 'REJECTED', 'REPLACED', 'EXPIRED')),
    CONSTRAINT patient_change_requests_value_check CHECK (status = 'PENDING' OR new_value_enc IS NULL)
);
CREATE INDEX idx_change_requests_patient_status ON patient_change_requests (patient_id, status);
CREATE INDEX idx_change_requests_appointment ON patient_change_requests (appointment_id);

ALTER TABLE patients ADD COLUMN demographics_confirmed_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE patients ADD COLUMN notice_version VARCHAR(20);
ALTER TABLE patients ADD COLUMN notice_ack_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE patients ADD COLUMN contact_owner VARCHAR(16);
ALTER TABLE patients ADD CONSTRAINT patients_contact_owner_check
    CHECK (contact_owner IN ('SELF', 'PARENT_OR_TUTOR', 'OTHER'));

ALTER TABLE appointments ADD COLUMN cancel_requested_at TIMESTAMP(6) WITH TIME ZONE;

ALTER TABLE clinic_settings ADD COLUMN previsit_enabled BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE clinic_settings ADD COLUMN privacy_notice_version VARCHAR(20);
ALTER TABLE clinic_settings ADD COLUMN privacy_notice_fr VARCHAR(4000);
ALTER TABLE clinic_settings ADD COLUMN privacy_notice_en VARCHAR(4000);
ALTER TABLE clinic_settings ADD COLUMN card_guidance_fr VARCHAR(500);
ALTER TABLE clinic_settings ADD COLUMN card_guidance_en VARCHAR(500);
ALTER TABLE clinic_settings ADD COLUMN previsit_updated_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE clinic_settings ADD COLUMN previsit_updated_by_sub VARCHAR(255);
ALTER TABLE clinic_settings ADD COLUMN previsit_updated_by_name VARCHAR(255);
```

plus, in the same file, the three constraints re-created with **all** V8 values and:

- `audit_events_action_check` += `PREVISIT_VIEWED`, `PREVISIT_STEP_COMPLETED`, `PREVISIT_COMPLETED`,
  `PREVISIT_IDENTITY_FAILED`, `PREVISIT_LOCKED`, `PREVISIT_IDENTITY_RESET`, `CHANGE_REQUEST_SUBMITTED`,
  `CHANGE_REQUEST_APPLIED`, `CHANGE_REQUEST_REJECTED`, `CANCEL_REQUESTED`, `CONTACT_OWNER_SET`,
  `PREVISIT_SETTINGS_UPDATED`;
- `audit_events_resource_type_check` += `PREVISIT`, `CHANGE_REQUEST`;
- `patient_activity_kind_check` += `PREVISIT_COMPLETED`, `APPOINTMENT_CANCEL_REQUESTED`.

No new notification template (the second nudge is deferred, §28).

Entities: `Models/AppointmentPrevisit` (`@Version`), `Models/PatientChangeRequest`; `Patient` (`demographicsConfirmedAt`,
`noticeVersion`, `noticeAckAt`, `@Enumerated(STRING) ContactOwner contactOwner`), `Appointment`
(`cancelRequestedAt`) and `ClinicSettings` get the new fields (Java defaults equal to the SQL defaults). New enum
`ContactOwner { SELF, PARENT_OR_TUTOR, OTHER }`. `IntegrationTest.resetNotificationSettings` must also reset:
`previsit_enabled = false, privacy_notice_version = null, privacy_notice_fr = null, privacy_notice_en = null,
card_guidance_fr = null, card_guidance_en = null, previsit_updated_at = null, previsit_updated_by_sub = null,
previsit_updated_by_name = null`. `MigrationTests`: list to `"9"`.

Retention of `appointment_previsits` and of decided change requests is a privacy-officer item (P5); until decided they
are kept, and the proposed value is already erased once decided.

### 12.1 Shared shapes

```jsonc
// PrevisitPublicDTO — member "previsit" of PublicSessionDTO (GET /api/public/q/{code}); null for FOLLOW_UP_CHECKIN
// and when previsit_enabled is false. Readable with the link alone (L0): no name, no contact value.
{ "state": "STARTED",                       // NONE | STARTED | COMPLETE
  "steps": { "attendance": "DONE",          // TODO | DONE | CANCEL_REQUESTED
             "identity": "TODO",            // TODO | PASSED (the request carries a valid session) | LOCKED | UNAVAILABLE (no date of birth on file)
             "contact": "TODO",             // TODO | DONE | HIDDEN (patient aged 14–17 on the appointment date, until P4)
             "card": "TODO",                // TODO | DONE
             "consent": "HIDDEN",           // TODO | DONE | HIDDEN (no notice configured, or patient aged 14–17)
             "questionnaire": "DONE" },     // TODO | DONE (an intake exists)
  "screens": 5,                             // screens this patient will see after the intro: identity + contact + card + consent + questionnaire, minus HIDDEN ones
  "returning": false,                       // contact confirmed < 12 months ago AND notice version unchanged
  "clinic": { "name": "Clinique Saint-Laurent", "phone": "514-555-0100" } }   // phone may be null

// PrevisitSummaryDTO — needs a valid X-Previsit-Session (L1)
{ "previsit": { /* PrevisitPublicDTO */ },
  "firstName": "Marie",
  "contact": { "emailMasked": "m•••@e•••.com", "phoneMasked": "••• ••• ••01",        // null when none on file
               "preferredChannel": "EMAIL", "language": "FR", "pending": ["PHONE"] }, // null when the contact step is HIDDEN
  "card": { "onFile": true, "expiry": "2027-03", "status": "OK", "guidance": null }, // guidance: clinic text for EXPIRED/EXPIRING, in the language of ?lang=FR|EN
  "consent": { "contactConsent": "UNKNOWN", "noticeVersion": "2026-11", "noticeText": "…", "acknowledged": false } }
                                                                                      // consent is null when the step is HIDDEN

// PrevisitRowDTO — member "previsit" of ArrivalRowDTO; null when previsit_enabled is false
{ "state": "STARTED", "attendanceConfirmedAt": "2026-11-25T23:10:00Z", "cancelRequestedAt": null,
  "byHelper": false,                        // always false for a patient under 14 (D23)
  "identityLocked": false, "identityResetsLeft": 2,
  "pendingChanges": [ { "id": 5, "field": "PHONE", "newValue": "418-555-0199", "consentKept": true } ] }
```

Masks: e-mail = first character of the local part + `•••@` + first character of the domain + `•••` + the last label
(`.com`); phone = `••• ••• ••` + last two digits. Never the full value on a public endpoint.

Step rules: `contact`, `card`, `consent` can only be done with a session. `state = COMPLETE` when `card` and
`questionnaire` are `DONE` and `contact` and `consent` are `DONE` or `HIDDEN`; `STARTED` when any step is done or a
row exists; else `NONE`. `completed_at` is set on the transition to `COMPLETE` (also by the questionnaire submit
when it is the last step). The `appointment_previsits` row is created by the first `previsit/*` **write**.

**"Prepared"** (used by the reminder) = **an intake exists**, exactly today's rule (D25). Remaining L1 steps of a
patient who skipped identity are listed on the done screen and finished at the desk; they never cause a message.

Age rule: the patient's age is computed at the business date of `scheduled_at`. 14–17 → `contact` and `consent`
`HIDDEN` (the link usually reaches a parent; "minors 14+ consent on their own" is a hard rule) until the privacy
officer decides P4.

### 12.2 Public endpoints

All new endpoints are under **`/api/public/previsit/…`** and carry the access code in the request header
**`X-Access-Code`** (never in the path, D17). The per-code rate bucket applies (the rate-limit filter reads the header
for this prefix); responses are `no-store`. A missing header, or an unknown, revoked or expired code, answers the
existing uniform `404 NOT_FOUND` "Link is invalid or expired". A `FOLLOW_UP` link, or a clinic with pre-visit off,
answers `409 PREVISIT_DISABLED`. Actor for audit: `patient:link:{linkId}`, name `Patient`. The existing `GET` and
`POST /api/public/q/{code}` keep their paths (the page link itself carries the code; the README asks operators to drop
request paths under `/api/public/q/` from access logs).

| Endpoint | Level | Request | Success | Errors |
|---|---|---|---|---|
| `GET /api/public/q/{code}` (existing) | L0 | optional `X-Previsit-Session` | `PublicSessionDTO` + `previsit` | 404 |
| `POST /api/public/previsit/attendance` | L0 | `{ "attending": true, "byHelper": false }` | `200` `PrevisitPublicDTO`; stamps `attendance_confirmed_at` (first time only) and `completed_by_helper` | `400` when `attending` is not true |
| `POST /api/public/previsit/cancel-request` | L0 | `{}` | `200` `PrevisitPublicDTO`; stamps `appointments.cancel_requested_at` (first time only); status unchanged | `409 INVALID_STATE` when the appointment is not open |
| `POST /api/public/previsit/identity` | L0 → L1 | `{ "dateOfBirth": "1968-04-12" }` | `200 { "session": "<43 base64url chars>", "expiresInSeconds": 1800, "summary": PrevisitSummaryDTO }` | `422 IDENTITY_MISMATCH` with `details.attemptsLeft` (4…1); `423 PREVISIT_LOCKED` (this and every later call until a staff reset); `409 IDENTITY_UNAVAILABLE` when the file has no date of birth; `400` bad date |
| `GET /api/public/previsit?lang=FR` | L1 | header `X-Previsit-Session` | `200 PrevisitSummaryDTO` | `403 IDENTITY_REQUIRED` (missing, wrong, expired session or a session of another link) |
| `PUT /api/public/previsit/contact` | L1 | `{ "unchanged": true }` **or** `{ "email": "…", "phone": "…", "preferredChannel": "SMS", "language": "EN" }` (any subset) | `200 PrevisitSummaryDTO` | `400 VALIDATION_FAILED` (`email`, `phone` by `Fields.PHONE`, `preferredChannel` → `no contact on file for this channel`); `409 PREVISIT_DISABLED` when the step is `HIDDEN`; `403` |
| `PUT /api/public/previsit/card` | L1 | `{ "expiry": "2027-03" }`, `{ "unchanged": true }` or `{ "unknown": true }` | `200 PrevisitSummaryDTO` | `400` (`cardExpiry`); `403` |
| `PUT /api/public/previsit/consent` | L1 | `{ "noticeVersion": "2026-11", "contactConsent": "GRANTED" }` (`GRANTED` or `WITHDRAWN`) | `200 PrevisitSummaryDTO` | `400` (`noticeVersion` → `is not the current notice`); `409 PREVISIT_DISABLED` when the step is `HIDDEN`; `403` |
| `POST /api/public/q/{code}` (existing) | L0 | questionnaire response | unchanged; afterwards recompute `completed_at` | unchanged |

Behaviour:

- **Identity**. Correct date → `identity_passed_at = now`, a new 32-byte random session (base64url); only
  `SHA-256(session)`, `session_link_id` (the link that was used) and `session_expires_at = now + 30 min` are stored.
  A new success replaces the previous session: **one device at a time is intended** (a helper's phone and the
  patient's phone do not both stay signed in; the other device gets `403 IDENTITY_REQUIRED` and re-enters the date,
  which counts no failure). A session is valid only while the appointment is open and its link id is the current
  link of the appointment (so a regenerated, revoked or closed link ends it). Wrong date → `identity_failures + 1`,
  committed (the service returns a result object, §3.4), audit `PREVISIT_IDENTITY_FAILED`, detail `attemptsLeft=3`;
  at 5 → `identity_locked_at = now`, audit `PREVISIT_LOCKED`. The lock is per appointment; the questionnaire, the
  messages and the desk keep working; a regenerated link does **not** reset it; staff can (§12.3). Compare dates in
  constant time over the ISO strings. The per-IP failure bucket is not charged (it counts 404 only).
- **Contact**. `unchanged: true`, or a body whose e-mail and phone equal the values on file → `contact_done_at`,
  `patients.demographics_confirmed_at = now`. A different e-mail or phone → one `patient_change_requests` row per
  field, `PENDING`, value encrypted with `PhiCrypto.encrypt(value, patientId)` (AAD `patient:{id}`); an earlier
  `PENDING` row of the same patient and field becomes `REPLACED` (value erased); `contact_changed = true`;
  `contact_done_at` set; `demographics_confirmed_at` **not** stamped; audit `CHANGE_REQUEST_SUBMITTED`, detail
  `field=PHONE`. The patient record's e-mail and phone are **not** touched (D21). `preferredChannel` is accepted only
  for a channel that has a value **on file now** (a phone proposed in the same request does not count until it is
  applied); `language` is written directly; both through `ContactPreferencesService` with the link actor, consent
  unchanged. This validation lives in `PrevisitService`.
- **Card**. `expiry` → `patients.health_card_expiry_*` with source `PATIENT` and `expiry_set_at = now` when it
  differs from the stored value; `unchanged` / `unknown` write nothing. Always sets `card_done_at`. The NAM is never
  asked, shown or accepted here.
- **Consent**. Requires the current `privacy_notice_version`. Writes `patients.notice_version`, `notice_ack_at`,
  `appointment_previsits.notice_version`, `consent_done_at`, and the contact consent through
  `ContactPreferencesService` with the link actor (existing audit `CONTACT_PREFERENCES_UPDATED`).
- **Cancel request**. Audit `CANCEL_REQUESTED` / `APPOINTMENT`; timeline `APPOINTMENT_CANCEL_REQUESTED`
  (`Cancellation requested by the patient` / `Annulation demandée par le patient`, actor type `PATIENT`).
- **Viewed**. `PREVISIT_VIEWED` / `PREVISIT`, resource id = appointment id, at most one per link per business day
  (checked with one query on `audit_events`), on `GET /api/public/q/{code}` when `previsit` is not null and on
  `GET /api/public/previsit`.
- Every completed step writes `PREVISIT_STEP_COMPLETED` / `PREVISIT`, resource id = appointment id, detail
  `step=CONTACT; changed=true; helper=false` (field names only). Completion writes `PREVISIT_COMPLETED` and the
  timeline kind `PREVISIT_COMPLETED` (`Pre-visit completed` / `Pré-visite terminée`, actor type `PATIENT`).
- `SecurityConfig.corsConfigurationSource`: add `X-Access-Code` and `X-Previsit-Session` to the allowed headers
  (today only `Authorization` and `Content-Type`); `SecurityConfig` headers add `Referrer-Policy: no-referrer` on
  every API response; the web `index.html` gets `<meta name="referrer" content="no-referrer">` so `/q/{code}` never
  leaks in a `Referer`.
- Rate limits: `R/application.yml` per-IP bucket goes from 60 to **120 per minute** (a waiting room shares one
  address and one pre-visit is about eight requests); per-code stays 30 per minute; failed-per-IP unchanged.
- Never returned by any public endpoint: last name, date of birth, full contact values, the NAM or its mask,
  anything about other appointments.

### 12.3 Staff endpoints

| Endpoint | Permission | Request → response | Notes |
|---|---|---|---|
| `POST /api/patients/{id}/change-requests/{rid}/apply` | `PATIENT_WRITE` | `{ "contactConsent": "GRANTED" \| "WITHDRAWN" \| null }` → `200 DeskPatientDTO` | **Only while the patient is at the desk**: an appointment of this patient has `arrived_at` on today's business date, else `409 NOT_AT_DESK`, message `The patient must be at the desk today`. **Consent**: `consentKept` is true when the request's appointment has a pre-visit whose `consent_done_at >= submitted_at` and the current consent is `GRANTED` (the patient answered « Oui » after proposing the change, in the same pre-visit); then the body may be `{}`, consent stays `GRANTED` and **no** outbox row is cancelled (the dispatcher resolves the recipient at send time, so pending rows go to the new value). Otherwise `contactConsent` is required (`400`, field `contactConsent`, `is required`) and becomes the new consent in the same transaction; pending rows of that channel are cancelled only for `WITHDRAWN`. Written through `PatientService.applyContactChange(patientId, field, value, consentAfter, actor)` (extracted; `PatientService.update` keeps today's reset-and-cancel behaviour for staff edits of the form). Stamps `phone_changed_at` / `email_changed_at`, `demographics_confirmed_at`; status `APPLIED`, value erased; audit `PATIENT_UPDATED` (field name), `CONTACT_PREFERENCES_UPDATED` (`contactConsent; via=apply`) when the consent changed, `CHANGE_REQUEST_APPLIED` (`field=PHONE` + `; consentKept` when kept). `404` unknown patient or request (or request of another patient); `409 INVALID_STATE` when not `PENDING`. |
| `POST /api/patients/{id}/change-requests/{rid}/reject` | `PATIENT_WRITE` | — → `200 DeskPatientDTO` | status `REJECTED`, value erased, audit `CHANGE_REQUEST_REJECTED`. Allowed any day. Same errors. |
| `GET /api/patients/{id}/change-requests?status=PENDING` | `PATIENT_READ` | → `[ { id, field, maskedValue, submittedAt, appointmentId, consentKept } ]` | For the patient-file header; masked values only. Audit `recordAccess(actor, PATIENT_FILE_VIEWED, id, CHANGE_REQUEST, null, "section=change-requests")`. |
| `POST /api/appointments/{id}/previsit/reset-identity` | `PATIENT_WRITE` | — → `200 ArrivalRowDTO` | resets `identity_failures` and `identity_locked_at`, `identity_resets + 1`; at most 2 per appointment (`409 INVALID_STATE` `No reset left`); audit `PREVISIT_IDENTITY_RESET` / `PREVISIT`. Any day while the appointment is open. |
| `PUT /api/patients/{id}/contact-owner` | `PATIENT_WRITE` | `{ "contactOwner": "SELF" \| "PARENT_OR_TUTOR" \| "OTHER" }` → `200 DeskPatientDTO` | audit `CONTACT_OWNER_SET` / `PATIENT`, detail = the value. |
| `GET /api/settings/previsit` | `SETTINGS_MANAGE` | → `PrevisitSettingsDTO` | |
| `PUT /api/settings/previsit` | `SETTINGS_MANAGE` | `PrevisitSettingsDTO` without the `updated*` members → the stored DTO | Validation: `privacyNoticeVersion` max 20, and when it is set both notice texts are required (max 4000, plain text); guidance texts max 500. Audit `PREVISIT_SETTINGS_UPDATED` / `CLINIC_SETTINGS`, detail = changed field names. |

```jsonc
// PrevisitSettingsDTO
{ "previsitEnabled": false,
  "privacyNoticeVersion": null, "privacyNoticeFr": null, "privacyNoticeEn": null,
  "cardGuidanceFr": null, "cardGuidanceEn": null,
  "updatedAt": null, "updatedByName": null }
```

Explicit policy decision (the "contact details" rule of the hard rules): all four roles, RECEPTION included, may apply
or reject a patient's proposal, because the same roles can already edit the contact fields; applying needs the patient
**at the desk today**, the panel says « Faites confirmer par le patient : 418-555-0199 », and the consent is decided in
the same action. From phase 2 every applied or staff-made change of e-mail, phone or birth date also sends a security
notice to the old value (§18.2) and starts the 7-day cooling period for portal codes.

Changes to earlier endpoints: `ArrivalsDTO` gains `"guidance": { "cardFr": "…", "cardEn": "…" }` (nullable members);
`ArrivalRowDTO.previsit` is filled; `DeskPatientDTO` gains `contactOwner`; `AppointmentDTO` and
`AppointmentDetailDTO` gain, appended, `cancelRequestedAt`. `DeskStateCalculator` adds:

| Code | Kind | Condition |
|---|---|---|
| `CONTACT_CHANGE_PENDING` | reason | at least one `PENDING` change request **for this patient** (any appointment) |
| `CANCEL_REQUESTED` | reason | `cancel_requested_at` set and the status still open |
| `ATTENDANCE_CONFIRMED` | notice | `attendance_confirmed_at` set |
| `PREVISIT_BY_HELPER` | notice | `completed_by_helper` and the patient is 14 or older |
| `IDENTITY_LOCKED` | notice | `identity_locked_at` set |
| `CARD_EXPIRY_BY_PATIENT` | notice | `health_card_expiry_source = PATIENT` and (`health_card_seen_at` is null or older than `health_card_expiry_set_at`) |
| `CONTACT_OWNER_TO_CONFIRM` | notice | patient aged 14–17 at the appointment date, not `contactMissing`, `contact_owner` is not `SELF` |

`CONTACT_CONFIRM_DUE` is **not** built (it would put a chip on every row at go-live; deferred, §28).
`AppointmentService.delete` also deletes the pre-visit row and the change requests of that appointment.
`PrevisitCleanupJob` (daily at 03:40 Toronto, job lock `previsit-cleanup`, actor `system:previsit-cleanup`): a
`PENDING` request becomes `EXPIRED` (value erased) when it is older than 7 days and the patient has no open
appointment on or after today, or when it is older than 90 days. Both durations are placeholders [PO].

Automated messages are **not** stopped while a change is pending (an unverified proposal must not be a way to stop a
surgery patient's follow-up messages); see Appendix B.

## 13. Phase 1C — policy, audit, notifications, state machines

### 13.1 `AccessPolicy` / `AccessMatrix` rows

| Method | Pattern | Permission | Roles | Insert directly after |
|---|---|---|---|---|
| GET | `/api/patients/*/change-requests` | `PATIENT_READ` | ALL | `GET /api/patients/*/notifications` |
| POST | `/api/patients/*/change-requests/*/apply` | `PATIENT_WRITE` | ALL | previous row |
| POST | `/api/patients/*/change-requests/*/reject` | `PATIENT_WRITE` | ALL | previous row |
| PUT | `/api/patients/*/contact-owner` | `PATIENT_WRITE` | ALL | previous row |
| POST | `/api/appointments/*/previsit/reset-identity` | `PATIENT_WRITE` | ALL | `PUT /api/appointments/*/card-note` |
| GET | `/api/settings/previsit` | `SETTINGS_MANAGE` | ADMIN_ONLY | `PUT /api/settings/retention` |
| PUT | `/api/settings/previsit` | `SETTINGS_MANAGE` | ADMIN_ONLY | previous row |

`{}` on `999999`: `GET change-requests`, `apply`, `reject` and `reset-identity` 404 (unknown patient or appointment); `contact-owner` 400 (body first); `PUT /api/settings/previsit` with `{}`
answers 200 or 400 (never 401/403 for ADMIN). The web allow-list already covers `/patients/*`, `/appointments/*` and
`/settings/*`. `SecurityTests`: the new public paths neither need nor accept a JWT; a request with the code in the path
under `/api/public/previsit/` is 404.

### 13.2 Notification templates

Placeholders stay the five allowed ones. No date, time, type or specialty. All texts are **placeholders until the
privacy officer and a Quebec translator sign them off**. U+00A0 before `:` in French, as in the existing constants.
`NotificationRenderer` chooses the text set: **pre-visit off → today's texts, unchanged**; pre-visit on → the texts
below. `NotificationTemplatesTests` covers both sets.

| Template | SMS / body, fr-CA (pre-visit on) | SMS / body, en-CA (pre-visit on) | Subject fr-CA | Subject en-CA |
|---|---|---|---|---|
| `APPOINTMENT_LINK` | `{clinicName} : Bonjour {firstName}, préparez votre visite en quelques minutes : {link}` | `{clinicName}: Hi {firstName}, prepare your visit in a few minutes: {link}` | `{clinicName} – Préparez votre visite` | `{clinicName} - Prepare your visit` |
| `APPOINTMENT_REMINDER` | `{clinicName} : Bonjour {firstName}, rappel : votre questionnaire avant la visite : {link}` | `{clinicName}: Reminder - Hi {firstName}, your questionnaire before the visit: {link}` | `{clinicName} – Rappel : votre questionnaire` | `{clinicName} - Reminder: your questionnaire` |

- `AppointmentReminderJob`: unchanged (it already skips appointments with an intake, which is "prepared", D25).
- No "your card expires" message: the warning lives inside the pre-visit page, so no health detail travels by SMS.
- For a patient under 14 the greeting « pour {firstName} » is a [PO] wording item (P4); batching several children's
  links into one message is deferred (§28).

### 13.3 State machines

**Pre-visit of an appointment**: `NONE → STARTED → COMPLETE` (§12.1); never goes back (a later pending change does
not un-complete it).

**Identity step**: `TODO ──correct date──▶ PASSED (30 min session, one device) ──expiry | new session elsewhere |
link regenerated──▶ TODO`; `TODO ──5th wrong date──▶ LOCKED ──staff reset (max 2)──▶ TODO`; `UNAVAILABLE` when the
file has no date of birth.

**Change request**: `PENDING ──apply (patient at the desk today)──▶ APPLIED` · `PENDING ──reject──▶ REJECTED` ·
`PENDING ──newer proposal for the same field──▶ REPLACED` · `PENDING ──cleanup job──▶ EXPIRED`. Final states never
change; the value is erased on leaving `PENDING`.

**Cancel request**: `none ──patient « Je ne peux pas venir »──▶ requested` (the status is unchanged; staff cancel with
the existing status change, or the patient comes anyway).

## 14. Phase 1C — frontend

### 14.1 Patient page `/q/:code` (existing `PatientQuestionnaireModule`)

`PatientQuestionnaireComponent` gains a stepper **only** for `kind === 'APPOINTMENT_INTAKE'` with a non-null
`session.previsit`; `FOLLOW_UP_CHECKIN` is untouched. States:
`loading | invalid | intro | identity | contact | card | consent | form | submitting | done | cancelRequested | already | error`.

| Screen | Content | Next |
|---|---|---|
| `intro` | « Préparez votre visite à {clinique} — environ 3 minutes. » Appointment date and place (as today). Tick box « J'aide un proche à remplir ». Two buttons: « Oui, je serai là » (primary) and « Je ne peux pas venir ». Language toggle. No step counter. | Yes → `POST attendance` → next TODO step. No → `POST cancel-request` → `cancelRequested`. |
| `cancelRequested` | « La clinique a reçu votre demande. Elle vous contactera si nécessaire. » and the clinic phone. Link « Je viendrai finalement » returns to the intro (nothing is undone on the server; the desk sees the request). | — |
| `identity` | « Pour protéger le dossier, entrez la date de naissance du patient. » Three `<select>` (jour, mois, année) — not a native date input. Link « Passer cette étape » (goes to the questionnaire). | `POST identity`. `422` → « La date ne correspond pas. Il vous reste {n} essais. » `423` → « Nous terminerons à l'accueil. Vous pouvez quand même remplir le questionnaire. » + button to the questionnaire. |
| `contact` (hidden when `HIDDEN`) | Masked values: « Courriel : m•••@e•••.com », « Cellulaire se terminant par 01 ». « C'est toujours bon » (primary) / « Modifier » (two inputs; helper text « Le changement sera confirmé avec vous à votre prochaine visite à la clinique. »). Channel and language choices. A missing value is asked plainly. | `PUT contact` |
| `card` | « Votre carte d'assurance maladie sera-t-elle valide le jour de la visite ? » With an expiry on file: « Expiration au dossier : mars 2027 » and « C'est exact » / « Modifier »; without: two selects (mois, année) and « Je ne sais pas ». If expired or expiring: the clinic's guidance text when there is one, and « Apportez votre carte. À voir à l'accueil. » Never the number. | `PUT card` |
| `consent` (hidden when `HIDDEN`) | The notice text (scrollable, 18 px), then « Acceptez-vous que la clinique communique avec vous par courriel ou texto ? » Oui / Non. | `PUT consent` |
| `form` | The existing `app-questionnaire-form`, unchanged. Content is a placeholder until a clinician validates it. | existing submit |
| `done` | « Vous êtes prêt(e). À votre arrivée, donnez votre nom à l'accueil ou présentez votre carte. » What remains, if anything (« Il reste : confirmer vos coordonnées — nous le ferons à l'accueil »). The messages tab as today. | — |

Rules: progress in words (« Étape 2 de 5 ») from `previsit.screens`, counting only the screens this patient will see,
intro excluded; one question per screen; one primary button at the bottom; « Retour » always available; steps already
`DONE` are skipped on reopening (resume where the patient stopped); when `returning` is true, `contact`, `card` and
`consent` collapse into one screen « Rien n'a changé » (one tap sends `contact {unchanged}`, `card {unchanged}` and —
only if the notice version is unchanged — nothing for consent) with a « Modifier » link; a `403 IDENTITY_REQUIRED` in
the middle (session expired or used on another device) returns to `identity` with « Pour continuer, confirmez de
nouveau la date de naissance » and keeps what was typed; every error state offers a next step and the clinic phone;
the same "invalid" message for unknown and expired links. The session token and the access code live in private
fields of the service instance (not storage, not URL beyond the page route itself); every new call sends
`X-Access-Code`.

Files: new small components in the same module — `pq-step-intro`, `pq-step-identity`, `pq-step-contact`,
`pq-step-card`, `pq-step-consent`, `pq-done`, `pq-cancel-requested`; texts in a new record pair
`patient-previsit.i18n.ts` (`PREVISIT_TEXT`, fr/en), added to `dictionaries.spec.ts` `PAIRS`; the stray hard-coded
`'non lus' : 'unread'` moves into `QUESTIONNAIRE_TEXT`. Only `.pq-*` / `.q-*` classes in `S/patient.css` (18 px base,
48 px controls, 560 px column); no `t` pipe and none of the shared components that use it.
`PublicQuestionnaire.service.ts` gains `attendance`, `cancelRequest`, `verifyIdentity`, `previsit`, `saveContact`,
`saveCard`, `saveConsent`; `models/public-session.model.ts` gains the optional `previsit` and the summary types. The
spec that runs the real interceptor with a throwing `StaffAuth` is extended to every new call. At 390 px everything is
one column; selects are full width.

### 14.2 Desk, appointment screens, patient file and settings

| Where | Change |
|---|---|
| Row chips | core keys `chip.reason.CONTACT_CHANGE_PENDING` (Contact change proposed / Nouvelles coordonnées proposées), `chip.reason.CANCEL_REQUESTED` (Cancellation requested / Annulation demandée — warning), `chip.reason.ATTENDANCE_CONFIRMED` (Attendance confirmed / Présence confirmée — good), `chip.reason.PREVISIT_BY_HELPER` (Filled in by a helper / Rempli par un proche), `chip.reason.IDENTITY_LOCKED` (Online check blocked / Vérification en ligne bloquée), `chip.reason.CARD_EXPIRY_BY_PATIENT` (Expiry given by the patient — check / Date indiquée par le patient — à voir), `chip.reason.CONTACT_OWNER_TO_CONFIRM` (Whose number? / À qui est ce numéro ?) |
| Fix panel `CONTACT_CHANGE_PENDING` | one line per proposal « Faites confirmer par le patient : 418-555-0199 »; when `consentKept`: one button « Appliquer »; otherwise two buttons « Appliquer — accepte les messages » / « Appliquer — refuse les messages » (each one click, one request); « Refuser ». When the patient has not arrived today the apply buttons are disabled with « Notez d'abord l'arrivée » |
| Fix panel `CANCEL_REQUESTED` | « Le patient a demandé d'annuler » + « Annuler le rendez-vous » (existing `POST /appointments/{id}/status` `CANCELLED`) |
| Fix panel `IDENTITY_LOCKED` | the steps still undone, each with its existing one-click control (consent Oui/Non, card expiry field, « Compléter le dossier » for contact) + « Débloquer la vérification en ligne » (`n` resets left) |
| Fix panel `CARD_EXPIRY_BY_PATIENT` | « expire MM-AAAA (déclaré) » + the expiry field; a scan or a staff expiry clears the notice |
| Fix panel `CONTACT_OWNER_TO_CONFIRM` | « Ce numéro est : celui du patient / celui d'un parent ou tuteur / autre » (three buttons → `PUT …/contact-owner`) |
| Fix panel `CARD_EXPIRED` / `CARD_EXPIRING` and card note | the clinic guidance text from `Arrivals.guidance` under the expiry line |
| Other days (`?date=`) | fix panels stay usable for actions that do not need today (reject, reset identity, consent, contact owner); arrival, card note and apply stay today-only |
| Day board and appointment detail | chip « Annulation demandée » with « Annuler le rendez-vous » |
| Patient file header (`patient-detail`) | when `GET …/change-requests` returns proposals: chip « Nouvelles coordonnées proposées (se terminant par 99) — à confirmer avec le patient à sa visite » with « Refuser »; « Appliquer » only when the patient arrived today |
| Services | `PatientDeskService.applyChange(patientId, requestId, contactConsent?)`, `rejectChange(…)`, `changeRequests(patientId)`, `setContactOwner(…)`; `ArrivalService.resetIdentity(appointmentId)`; `Settings.service.ts`: `previsit()`, `savePrevisit(body)` |
| Settings page (`PagesModule`, scope `pages`) | a card « Pré-visite » in the existing settings tabs: switch « Activer la pré-visite », notice version + two text areas marked « Texte à valider par le responsable de la protection des renseignements », card guidance fr/en marked « À valider avec votre agence de facturation ». Keys `settings.previsit.*` |

No QR code in 1C (deferred with its rules, §28).

## 15. Phase 1C — work packages, acceptance criteria, end-to-end script

### P1C-BE-0 — contract (first)

Owns: create `V9__previsit.sql`; create `M/Models/AppointmentPrevisit.java`, `PatientChangeRequest.java`,
`M/Repositories/AppointmentPrevisitRepository.java`, `PatientChangeRequestRepository.java`, `M/Enums/ContactOwner.java`;
edit `M/Models/Patient.java`, `Appointment.java`, `ClinicSettings.java`, `M/Mappers/PatientMapper.java` (ignores),
`AuditAction.java`, `AuditResource.java`, `ActivityKind.java`, `AccessPolicy.java`; create
`M/Models/Dto/PrevisitPublicDTO.java`, `PrevisitSummaryDTO.java`, `PrevisitRowDTO.java`, `PendingChangeDTO.java`,
`PrevisitSettingsDTO.java`; edit `ArrivalRowDTO.java` (type of `previsit`), `ArrivalsDTO.java` (`guidance`),
`DeskPatientDTO.java` + `DeskPatients.java` (`contactOwner`), `PublicSessionDTO.java` (`previsit`) — with the
mechanical `null` arguments at the construction sites in `PublicQuestionnaireService` (lines ~47 and ~52) and
`ArrivalService`; create `M/Services/PrevisitStatus.java` (component: `PrevisitPublicDTO publicView(Appointment,
String sessionOrNull)`, `PrevisitRowDTO rowView(Appointment)`, `int ageAt(Patient, Appointment)`),
`M/Services/ContactMasks.java`; edit `T/security/AccessMatrix.java`, `T/migration/MigrationTests.java`,
`T/support/IntegrationTest.java`; create `T/Services/ContactMasksTests.java`, `T/Services/PrevisitStatusTests.java`.

Acceptance: `mvn test` green except coverage of the seven new rows; masks never contain more than the first character
and the last label / last two digits; `PrevisitStatus` truth tables of §12.1 (screens count, COMPLETE rule, 14–17 →
contact and consent `HIDDEN`, under 14 → `byHelper` false).

### P1C-BE-A — public pre-visit API (parallel)

Owns: create `M/controller/PublicPrevisitController.java`, `M/Services/PrevisitService.java`, request records
(`PrevisitIdentityRequest`, `PrevisitContactRequest`, `PrevisitCardRequest`, `PrevisitConsentRequest`,
`PrevisitAttendanceRequest`); edit `M/Services/PublicQuestionnaireService.java` (`previsit` member, `PREVISIT_VIEWED`,
completion recompute), `M/config/SecurityConfig.java` (CORS headers, `Referrer-Policy`),
`M/config/security/PublicRateLimitFilter.java` (per-code bucket from `X-Access-Code` under `/api/public/previsit/`),
`R/application.yml` (per-IP 120); create `T/controller/PublicPrevisitTests.java`; edit `T/config/SecurityTests.java`,
`T/config/PublicRateLimitTests.java`, `T/controller/PublicQuestionnaireControllerTests.java`.

Acceptance:
- With `previsit_enabled = false` the JSON of `GET /api/public/q/{code}` has `"previsit": null` and every
  `previsit/*` call answers 409; all existing public tests pass unchanged.
- No new endpoint accepts the code in the path; a missing `X-Access-Code` → 404 identical to an unknown code; the
  per-code bucket counts header-borne codes.
- Wrong date four times → 422 with `attemptsLeft` 4, 3, 2, 1 and one `PREVISIT_IDENTITY_FAILED` each; fifth → 423;
  the counter survives each failed request (assert in the database); a correct date after the lock is still 423; the
  questionnaire `POST` still works; after a staff reset a correct date passes.
- The session is stored hashed and bound to the link; a second successful identity invalidates the first token; an
  expired token, or a token after the link was regenerated → 403.
- A changed phone creates one `PENDING` row with an encrypted value (the column never contains the plain number),
  leaves `patients.phone` unchanged and cancels no outbox row; `unchanged` stamps `demographics_confirmed_at`;
  `preferredChannel: SMS` with no phone on file → 400 even when a phone is proposed in the same body.
- A patient aged 16 on the appointment date: summary `contact` and `consent` are null, `PUT contact` and
  `PUT consent` → 409 `PREVISIT_DISABLED`, `PUT card` works.
- `cancel-request` stamps once, keeps the status, writes `CANCEL_REQUESTED` and the timeline row.
- `PREVISIT_VIEWED` is written once per link per day however often the page is reloaded.
- No public response contains the last name, the date of birth, a full e-mail or phone, or a NAM (assert on raw JSON).
- A preflight `OPTIONS` with `Access-Control-Request-Headers: x-access-code, x-previsit-session` is accepted for the
  configured origin; every API response has `Referrer-Policy: no-referrer`.
- 60 identity failures from one address on valid links do not produce a 429 for a different, valid link from the same
  address (the failure bucket is not charged).
- Audit rows use the actor `patient:link:{id}`, `actor_role` null, and carry field names only.

### P1C-BE-B — desk side and settings (parallel)

Owns: create `M/Services/ChangeRequestService.java`, `M/Services/jobs/PrevisitCleanupJob.java`,
`M/controller/DeskPrevisitController.java` (the five non-settings endpoints of §12.3); edit
`M/Services/PatientService.java` (`applyContactChange` extracted, used by `update` with today's behaviour),
`M/Services/ArrivalService.java`, `M/Services/DeskStateCalculator.java`, `M/Services/AppointmentService.java`
(`delete` cleanup, `cancelRequestedAt`), `M/Models/Dto/AppointmentDTO.java`, `AppointmentDetailDTO.java`,
`M/controller/SettingsController.java`, `M/Services/ClinicSettingsService.java`; create
`T/controller/ChangeRequestTests.java`, `T/controller/PrevisitSettingsTests.java`, `T/controller/DeskPrevisitTests.java`;
edit `T/controller/ArrivalTests.java`.

Acceptance:
- Apply before the patient arrived today → 409 `NOT_AT_DESK`, nothing changed; after arrival:
  - **consent kept** case (consent given in the same pre-visit after the proposal): the phone changes, consent stays
    `GRANTED`, no outbox row is cancelled, and **a follow-up SMS enqueued for that patient afterwards is sent to the
    new number** (dispatcher test with the logging sender);
  - otherwise `{}` → 400; `{contactConsent: "GRANTED"}` changes phone and consent in one request; `WITHDRAWN` cancels
    pending SMS rows;
  - `new_value_enc` is null afterwards; `PATIENT_UPDATED` + `CHANGE_REQUEST_APPLIED` written; `phone_changed_at` set.
- A second apply → 409; a request of another patient → 404; reject works any day.
- The arrivals row shows `CONTACT_CHANGE_PENDING` for a proposal made on **another** appointment of the patient, and
  not after apply; `CANCEL_REQUESTED` flips the row to `CHECK` and disappears when the appointment is cancelled;
  `PREVISIT_BY_HELPER` absent for a 9-year-old; `CARD_EXPIRY_BY_PATIENT` present after a patient expiry and absent
  after a scan; `CONTACT_OWNER_TO_CONFIRM` only for 14–17 until `contact-owner` is `SELF`.
- Reset identity twice → 200, the third → 409; the patient can pass identity after a reset.
- Settings validation of §12.3; RECEPTION gets 403 on both settings endpoints; the cleanup job expires only the
  requests described.

### P1C-BE-C — message texts (parallel)

Owns: `M/Services/notifications/NotificationTemplates.java`, `NotificationRenderer.java`; edit
`T/Services/notifications/NotificationTemplatesTests.java`, create `NotificationRendererPrevisitTests.java`.

Acceptance: with pre-visit off every rendered text is byte-identical to today's; with it on, the two texts of §13.2;
the placeholder whitelist test passes for both sets.

### P1C-FE-0 — web contract (first)

Owns: `W/models/arrival.model.ts` (`PrevisitSummary` replaces `unknown`; `guidance`; `contactOwner`),
`W/models/appointment.model.ts` (`cancelRequestedAt`), `W/models/settings.model.ts` (previsit settings),
`W/models/audit.model.ts` + `timeline.model.ts` (the 1C values), `PatientDesk.service.ts`, `Arrival.service.ts`,
`W/Services/Settings.service.ts` (+ specs), `status.ts` (the seven codes), core dictionaries, `api-errors.ts`
(`NOT_AT_DESK`, `IDENTITY_UNAVAILABLE`), `enum-values.ts` (`contactOwner`, audit and timeline values), `fixtures.ts`.
Acceptance: build, `i18n:check` 0, unit tests green.

### P1C-FE-A — patient page (parallel)

Owns: everything under `W/components/patient-questionnaire/**`, `W/Services/PublicQuestionnaire.service.ts` (+ spec),
`W/models/public-session.model.ts`, `S/patient.css`, `W/i18n/dictionaries.spec.ts` (the `PAIRS` entry),
`fe-aftercare-web/src/index.html` (referrer meta).

Acceptance: §14.1; with `previsit: null` the page renders exactly as before (existing specs untouched and green); no
call ever asks `StaffAuth` for a token; every new call sends `X-Access-Code` and no new call has the code in its URL;
the session token is in no storage and no URL (spies); « Étape n de N » matches `screens`; a 16-year-old sees no contact
or consent screen; French and English texts have parity and Quebec typography; 390 × 844 and 1440 × 900 screenshots
of every step; controls ≥ 48 px; contrast AA.

### P1C-FE-B — desk, appointment screens, patient-file header and settings (parallel)

Owns: `W/components/front-desk/**`, `W/i18n/dict/front-desk.*.ts`, `S/front-desk.css`, the appointment files of the §9
table, `W/components/patient-detail/**` (header chip), `W/components/settings/**`, `W/i18n/dict/pages.*.ts`,
`W/i18n/dict/patient-file.*.ts` (the header-chip keys).

Acceptance: §14.2; « Appliquer » sends one request and the chip disappears without a reload; the apply buttons are
disabled before the arrival; the settings card is visible to ADMIN only; budget and `i18n:check` pass.

### End-to-end script, phase 1C

Setup: database reset; as ADMIN open Settings → « Pré-visite », switch it on, notice version `test-1` with any
placeholder text in both languages, card guidance « Texte d'essai ». Jean's seeded link for **today's** 14:30
appointment: `/q/dev-jean-today-code-00000000000000000000000` (born 1959-11-03, phone `418-555-0102`, consent `GRANTED`,
card expired last month). The second link used in steps 14–16 is Jean's link for tomorrow,
`/q/dev-jean-intake-code-0000000000000000000000`.

| # | Who | Action | Expected |
|---|---|---|---|
| 1 | Patient | open Jean's link in a private window | intro screen, no step counter, no name, no contact value; network panel: no request has the code in its path except the page's existing `GET /api/public/q/…` |
| 2 | Patient | « Oui, je serai là » | identity screen « Étape 1 de 5 » with three selects |
| 3 | Patient | enter 1959-11-04 | « La date ne correspond pas. Il vous reste 4 essais. » |
| 4 | Patient | enter 1959-11-03 | contact screen with masked e-mail and « se terminant par 02 » |
| 5 | Patient | « Modifier », new cellulaire `418-555-0199`, continue | card screen; the helper line said the change is confirmed at the next visit |
| 6 | Patient | card: the seeded expiry (last month) is shown with the guidance text; « Modifier » → a month next year | consent screen |
| 7 | Patient | read the notice, « Oui » | questionnaire |
| 8 | Patient | fill and submit | « Vous êtes prêt(e). » |
| 9 | Patient | reload the link | done screen directly (nothing is asked twice) |
| 10 | RECEPTION | Arrivals (today) | Jean's 14:30 row: « À vérifier », chips « Nouvelles coordonnées proposées », « Présence confirmée », « Date indiquée par le patient — à voir »; « Questionnaire manquant » gone; the apply button is disabled with « Notez d'abord l'arrivée » |
| 11 | RECEPTION | type `gagn`, Enter | arrival recorded; nothing else was asked |
| 12 | RECEPTION | expand the row: « Faites confirmer par le patient : 418-555-0199 » and one button « Appliquer »; click it | chip disappears without a reload; Jean's file shows the new phone; contact consent is still « Oui » |
| 13 | RECEPTION | Appointments → Jean's appointment of tomorrow → « Envoyer le lien » by texto | sent (no consent error); the API log's logging sender line shows the new number in its masked form (ending 99) |
| 14 | Patient | on Jean's link for tomorrow, enter a wrong date five times | « Nous terminerons à l'accueil… »; the questionnaire button still works |
| 15 | RECEPTION | Arrivals `?date=` tomorrow, expand Jean's row (`IDENTITY_LOCKED`) → « Débloquer la vérification en ligne » | « 1 déblocage restant »; the patient can now pass the date |
| 16 | Patient | on the same link, « Je ne peux pas venir » | « La clinique a reçu votre demande. » |
| 17 | RECEPTION | day board of tomorrow | Jean's row « Annulation demandée » with « Annuler le rendez-vous »; click → cancelled |
| 18 | ADMIN | Jean's access log | entries by « Patient » for each step (field names only), the failed tries, the views (once per day), « Dev Reception » applied the change |
| 19 | ADMIN | switch pre-visit off; reopen any link | the page is the old questionnaire page; a new link message uses today's wording |

---
# PHASE 2 — Patient account and « Mon dossier » v1

## 16. Phase 2 — scope and switches

### 16.1 What ships

| Area | Content |
|---|---|
| Security world | A third filter chain for `/api/portal/**` with an opaque session cookie; its own policy table and tests |
| Sign-in | One-time code by e-mail or SMS (baseline); passkeys (optional package); no passwords |
| Account creation | (a) self-enrolment from the visit link after the birth-date step → `BASIC`; (b) desk invite by QR (10 minutes) or by message (72 hours) → `BASIC`, or `VERIFIED` when staff recorded how identity was checked; (c) « Identité vérifiée » at a later arrival, bound to the account by the code the patient shows from Mon dossier → `VERIFIED` |
| Portal sections | Home · Visits (with pre-visit) · My answers · Messages · My details · Medical summary* · Documents* · Who accessed my file · Download (PDF + FHIR R4 JSON) · Security. *behind clinic switches, default off |
| Staff side | Card « Mon dossier en ligne » in the patient file (invite, code-bound identity confirmation, « Réinitialiser l'accès en ligne »); "identity verified" on the arrivals row for patients who asked; document hold; settings card |
| Optional | Self-arrival « Je suis arrivé(e) » from the link page and the portal home (package P2-BE-X / P2-FE-X), default off |

Not in v1: clinician notes (phase 3 with a release rule), delegation (phase 3), correction requests as a workflow
(phase 3; v1 shows who to write to), accounts for patients under 14 (LRSSS art. 21 [V]).

### 16.2 Clinic switches (all default **off**; V10 columns on `clinic_settings`)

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
10. **Individual staff accounts at the desk** (no shared reception login; owner Q12): otherwise `arrived_by`, the
    verifier and the patient journal show false names, which undermines the art. 18 right.
11. The cooling period before codes go to a changed contact (placeholder 7 days) and whether one identifier may serve
    up to 3 accounts (couples) (P13).
12. The desk access reset of §18.5 is built and tested before the switch is on (a patient who changed phone must not
    be stuck).
13. The EFVP covers the SMS and e-mail providers, the old-value security notices and the portal codes sent outside
    the consent gate (P12).

## 17. Phase 2 — data model and migration V10

File: `R/db/migration/common/V10__patient_portal.sql`. Tables (portable subset; every `id` is
`BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY`; timestamps are `TIMESTAMP(6) WITH TIME ZONE`):

| Table | Columns | Constraints / indexes |
|---|---|---|
| `portal_accounts` | `id`, `patient_id BIGINT` (null for a delegate-only account), `display_name VARCHAR(120) NOT NULL`, `language VARCHAR(8)`, `assurance VARCHAR(10) NOT NULL`, `verified_at`, `verified_by_sub VARCHAR(255)`, `verified_by_name VARCHAR(255)`, `verified_method VARCHAR(24)`, `verification_requested_at`, `status VARCHAR(10) NOT NULL`, `created_via VARCHAR(12) NOT NULL`, `created_at NOT NULL`, `last_sign_in_at`, `version BIGINT DEFAULT 0 NOT NULL` | `uk_portal_accounts_patient UNIQUE (patient_id)`; CHECKs `portal_accounts_assurance_check` (`BASIC`,`VERIFIED`), `portal_accounts_status_check` (`ACTIVE`,`LOCKED`,`CLOSED`), `portal_accounts_created_via_check` (`LINK`,`DESK_QR`,`DESK_MESSAGE`,`DELEGATE`), `portal_accounts_verified_method_check` (`PHOTO_ID`,`HEALTH_CARD_WITH_PHOTO`,`KNOWN_TO_CLINIC`), `portal_accounts_language_check` (`FR`,`EN`) |
| `portal_identifiers` | `id`, `account_id BIGINT NOT NULL`, `kind VARCHAR(8) NOT NULL`, `value_enc VARCHAR(1024) NOT NULL`, `value_hash VARCHAR(64) NOT NULL`, `value_masked VARCHAR(80) NOT NULL`, `verified_at NOT NULL`, `created_at NOT NULL` | `uk_portal_identifiers_account_hash UNIQUE (account_id, value_hash)`; index on `value_hash` (one identifier serves at most 3 accounts, enforced in Java, [PO] P13); `portal_identifiers_kind_check` (`EMAIL`,`PHONE`); index on `account_id` |
| `portal_passkeys` | `id`, `account_id`, `credential_id VARCHAR(512) NOT NULL`, `public_key VARCHAR(2048) NOT NULL`, `sign_count BIGINT DEFAULT 0 NOT NULL`, `label VARCHAR(60)`, `created_at`, `last_used_at` | `uk_portal_passkeys_credential UNIQUE (credential_id)`; index on `account_id` |
| `portal_challenges` | `id`, `purpose VARCHAR(16) NOT NULL`, `account_id`, `patient_id`, `identifier_hash VARCHAR(64)`, `channel VARCHAR(8)`, `code_hash VARCHAR(64) NOT NULL`, `new_value_enc VARCHAR(1024)`, `expires_at NOT NULL`, `attempts INTEGER DEFAULT 0 NOT NULL`, `consumed_at`, `created_at NOT NULL` | `portal_challenges_purpose_check` (`ENROL`,`SIGN_IN`,`STEP_UP`,`VERIFY_CONTACT`,`VERIFY_ACCOUNT`,`ACCOUNT_CHOICE`,`PASSKEY`,`DESK_GRANT`); indexes on `identifier_hash`, `account_id` |
| `portal_sessions` | `id`, `account_id NOT NULL`, `token_hash VARCHAR(64) NOT NULL`, `csrf_hash VARCHAR(64) NOT NULL`, `created_at`, `last_seen_at`, `expires_at`, `step_up_at`, `revoked_at` | `uk_portal_sessions_token UNIQUE (token_hash)`; index on `account_id` |
| `portal_invites` | `id`, `patient_id NOT NULL`, `kind VARCHAR(12) NOT NULL`, `token_hash VARCHAR(64) NOT NULL`, `token_enc VARCHAR(512)` (message invites only; cleared on use or expiry), `identity_method VARCHAR(24)`, `failures INTEGER DEFAULT 0 NOT NULL`, `created_by_sub`, `created_by_name`, `created_at`, `expires_at`, `used_at` | `uk_portal_invites_token UNIQUE (token_hash)`; `portal_invites_kind_check` (`DESK_QR`,`DESK_MESSAGE`,`DESK_RESET`); index on `patient_id` |

Altered tables: `patient_documents` + `patient_hold_until DATE`, `patient_hold_reason VARCHAR(500)`,
`patient_hold_by_sub VARCHAR(255)`, `patient_hold_by_name VARCHAR(255)`, `patient_hold_set_at`; `clinic_settings` +
the §16.2 columns and `portal_updated_at`, `portal_updated_by_sub`, `portal_updated_by_name` (add them all to
`IntegrationTest.resetNotificationSettings`).

Constraints re-created with all V9 values plus — `audit_events_action_check`: `PORTAL_INVITE_ISSUED`,
`PORTAL_ACCOUNT_CREATED`, `PORTAL_SIGN_IN`, `PORTAL_CODE_SENT`, `PORTAL_IDENTITY_VERIFIED`, `PORTAL_ACCOUNT_LOCKED`,
`PORTAL_ACCOUNT_UNLOCKED`, `PORTAL_FILE_VIEWED`, `PORTAL_JOURNAL_VIEWED`, `PORTAL_EXPORTED`, `PORTAL_CONTACT_CHANGED`,
`PORTAL_CREDENTIAL_CHANGED`, `PORTAL_SESSIONS_REVOKED`, `DOCUMENT_HOLD_SET`, `DOCUMENT_HOLD_RELEASED`,
`PORTAL_SETTINGS_UPDATED`, `PORTAL_SIGN_IN_FAILED`, `PORTAL_ACCESS_VIEWED`, `PORTAL_ACCESS_RESET`, `PORTAL_ENROL_STARTED`,
`PORTAL_VERIFY_CODE_SHOWN`; `audit_events_resource_type_check`: `PORTAL_ACCOUNT`.

Secrets at rest: session tokens, CSRF values, invite tokens and codes are stored only as keyed hashes —
`PhiCrypto.keyedHash(String label, String value)` (built in 1B, §3.1.5). Labels:
`aftercare/portal-session/v1`, `aftercare/portal-csrf/v1`, `aftercare/portal-invite/v1`, `aftercare/portal-verify/v1`
(value = `accountId + ":" + code`), `aftercare/portal-code/v1`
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
| `POST /api/portal/auth/code` | none | `{ "identifier": "marie.tremblay@example.com" }` → always `202 {}` | Same response whether or not an `ACTIVE` account holds this identifier: the request only records the challenge and hands the send to an executor **after the transaction commits**, and the response is padded to a floor of 600 ms plus 0–50 ms of random jitter. If an account holds it: `SIGN_IN` challenge (6 digits, 10 minutes, 5 attempts), one code sent to that identifier (even when it serves several accounts). Send back-off per identifier: the 2nd send waits 1 minute, the 3rd 5, the 4th 15, then 60 (silently dropped inside the wait); 20 per IP per hour. |
| `POST /api/portal/auth/code/verify` | none | `{ "identifier", "code" }` → `200 PortalMeDTO` + cookie | `422 CODE_INVALID` for wrong, expired, consumed, unknown identifier and locked account alike; each failure writes `PORTAL_SIGN_IN_FAILED` (account id when known, never the identifier). 5 wrong codes on one challenge consume it; failures **never lock** an account (only staff do, D29). When the identifier serves several accounts: `200 { "accounts": [ { "choice": "<opaque 5-minute token>", "displayName": "Marie T." } ] }` and no cookie, then `POST /api/portal/auth/choose { "choice" }` → `200 PortalMeDTO` + cookie (the phase-3 « Dossier de : … » selector is reused). Success: `PORTAL_SIGN_IN`, `step_up_at = now`. |
| `POST /api/portal/auth/passkey/options`, `POST /api/portal/auth/passkey` | none | WebAuthn assertion with discoverable credentials → `200 PortalMeDTO` + cookie | `422 CODE_INVALID` uniform. Sets `step_up_at`. (Optional package.) |
| `POST /api/portal/auth/sign-out` | session | → `204`, cookie cleared, session revoked | |
| `POST /api/public/previsit/account` | `X-Access-Code` + `X-Previsit-Session` (L1) | `{ "channel": "EMAIL" }` → `202 { "sentTo": "m•••@e•••.com" }` | Allowed when: `portal_enabled` and `portal_self_enrol_enabled`, age ≥ 18, no account yet, a value on file for that channel **unchanged for at least 7 days** (`email_changed_at` / `phone_changed_at` null or older, [PO] P13), `contact_consent = GRANTED`. Otherwise `409 SEE_RECEPTION` with `details.reason` ∈ `PORTAL_OFF`, `UNDER_18`, `ACCOUNT_EXISTS`, `NO_CONTACT`, `CONTACT_RECENTLY_CHANGED`, `NO_CONSENT`, `IDENTIFIER_FULL` (one sentence per reason, §20.2). `ENROL` challenge; audit `PORTAL_ENROL_STARTED`. |
| `POST /api/public/previsit/account/verify` | L1 | `{ "code" }` → `201 PortalMeDTO` + cookie | Creates the account (`BASIC`, `created_via = LINK`), one verified identifier (the contact used), `PORTAL_ACCOUNT_CREATED`; sends the security notice to the **other** channel when there is one. `422 CODE_INVALID`. |
| `POST /api/portal/enrol/invite` | none | `{ "token", "dateOfBirth" }` → `200 { "enrolment": "<token>", "contacts": [ { "channel": "EMAIL", "masked": "…" } ] }` | Unknown, used, expired token or wrong date → the same `404 NOT_FOUND`; 5 failures kill the invite. `enrolment` is a 15-minute token (hashed). Success writes `PORTAL_ENROL_STARTED` (the response carries masked contacts). Only contacts unchanged for 7 days are offered, and with the same-actor rule of §18.5; a `DESK_RESET` invite instead asks the patient to type the new identifier and sends the code there. |
| `POST /api/portal/enrol/invite/code` | enrolment token | `{ "enrolment", "channel" }` → `202` | sends an `ENROL` code to the contact on file |
| `POST /api/portal/enrol/invite/verify` | enrolment token | `{ "enrolment", "code" }` → `201 PortalMeDTO` + cookie | `assurance = VERIFIED` when the invite has an `identity_method`, else `BASIC`; `created_via` from the invite kind |
| `GET /api/portal/me` | session | → `PortalMeDTO` | |
| `POST /api/portal/me/verification-request` | session, `BASIC` | → `204` | stamps `verification_requested_at`; the arrivals row then shows the notice `PORTAL_VERIFICATION_REQUESTED` |
| `POST /api/portal/me/verification-code` | session | → `200 { "code": "482913", "validUntil": "…" }` | 6 digits, 5 minutes, stored only as `keyedHash("aftercare/portal-verify/v1", accountId + ":" + code)` in a `VERIFY_ACCOUNT` challenge; a new call replaces the previous code; audit `PORTAL_VERIFY_CODE_SHOWN`. The patient shows it to staff at the desk (§18.5) |
| `POST /api/portal/auth/step-up/code`, `…/step-up/verify` `{code}`; `…/step-up/passkey/options`, `…/step-up/passkey` | session | → `200 { "stepUpValidUntil": "…" }` | fresh for 10 minutes |
| `PUT /api/portal/me/contact` | session + step-up | `{ "kind": "PHONE", "value": "514-555-0199" }` → `202` | `VERIFY_CONTACT` challenge; the code goes to the **new** value; whether the value already serves other accounts is checked only after the code is verified, never before sending |
| `POST /api/portal/me/contact/verify` | session + step-up | `{ "code" }` → `200 PortalMeDTO` | replaces the identifier; for the account's own patient also calls `PatientService.applyContactChange` (same consent reset and outbox cancel); sends the security notice to the **old** value; `PORTAL_CONTACT_CHANGED`; the consent is kept (the patient proved the new value). `409 CONFLICT` when the value already serves 3 accounts. |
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
| `GET /api/portal/patients/{pid}/access-log?page=&size=` | `JOURNAL` | `PageResponse<{ occurredAt, who: { kind: "STAFF" \| "SELF" \| "LINK" \| "DELEGATE" \| "SYSTEM", name }, role, what }>` |
| `POST /api/portal/patients/{pid}/export` | `DOWNLOAD` + step-up | `{ "format": "PDF" \| "FHIR" }` → the file, streamed, never stored; `Content-Disposition: attachment; filename="mon-dossier-2026-11-26.pdf"` (or `.json`, `application/fhir+json`); `403 STEP_UP_REQUIRED` |

Journal rules: source is `audit_events` for that patient. `who.name` = `actor_name` for staff rows; `actor_sub` is
**never** returned; the caller's own account → `SELF`; `patient:link:*` → `LINK` (« Par le lien de rendez-vous », with
« rempli par un proche » when that pre-visit was declared by a helper — links get forwarded); other accounts → `DELEGATE` with the
display name; `system:*` → `SYSTEM`. `role` = `actor_role` (null before V7). `what` is a stable code derived from the
action (`FILE_VIEWED`, `LIST_VIEWED`, `CARD_NUMBER_VIEWED`, `CARD_UPDATED`, `RECORD_UPDATED`, `DOCUMENT_VIEWED`,
`DOCUMENT_ADDED`, `MESSAGE`, `APPOINTMENT`, `ACCESS_MANAGEMENT`, `OTHER`), translated by the web app. `detail` is
never returned (reveal reasons are free text). The page states: « Cette liste montre les consultations enregistrées
depuis {date}. Pour la liste officielle, adressez-vous au responsable de la protection des renseignements. »

Export content = exactly the sections this account may see at that moment. FHIR R4 `Bundle` (`type: collection`):
`Patient`, `Appointment`, `QuestionnaireResponse` (intakes and daily check-ins), `Communication` (messages), and — when
visible — `AllergyIntolerance`, `MedicationStatement`, `Procedure`, `Condition`, `DocumentReference` (metadata, no
bytes). The PDF is the readable version of the same data (a PDF alone is not portability [V, public-sector guidance]).
`Patient` carries name, birth date and contacts of the account's own patient (a delegate's export: name only, §24.1);
`Patient.identifier` **never** carries the NAM, full or masked, and neither does the PDF.

### 18.4 Optional self-arrival (package X)

`POST /api/public/q/{code}/arrival` (L0) and `POST /api/portal/patients/{pid}/visits/{appointmentId}/arrival`
(`VISITS`), body `{ "deskCode": "4821" }` → `200 { "arrivedAt": "…" }`, `arrival_source = LINK` / `PORTAL`,
**no staff confirmation**. Available when `self_arrival_enabled`, the appointment is today, open, not arrived, `now`
is within `self_arrival_opens_minutes` before the start and the end of the business day, and the row's desk state is
`GO`. Otherwise `409 SEE_RECEPTION` (one message: « Passez à l'accueil, s'il vous plaît »), and the row gains the
notice `SELF_ARRIVAL_ATTEMPTED` so the secretary knows what the patient saw. A wrong `deskCode` →
`422 CODE_INVALID` with `details.attemptsLeft`; after 3 wrong codes for an appointment → `SEE_RECEPTION`. The desk
code is four digits (stored encrypted, context `clinic:self-arrival-code`); if Q9 is accepted it **rotates daily**
(derived each business day with `keyedHash("aftercare/self-arrival/v1", date)` and shown only on the staff Arrivals
page), so a code learned once does not work from home the next day.
Whether presence proof by a static code is acceptable is an owner decision (§29 Q9).

### 18.5 Staff endpoints

| Endpoint | Permission | Request → response |
|---|---|---|
| `GET /api/patients/{id}/portal-access` | `PATIENT_READ` | → `{ eligible, ineligibleReason: "UNDER_14" \| "MINOR_PENDING_POLICY" \| "NO_DATE_OF_BIRTH" \| "PORTAL_DISABLED" \| null, hasAccount, assurance, status, createdAt, lastSignInAt, verificationRequestedAt, verifiedAt, verifiedByName, pendingInvite: { kind, expiresAt } \| null }`. Audit `PORTAL_ACCESS_VIEWED` / `PORTAL_ACCOUNT`. |
| `POST /api/patients/{id}/portal-invite` | `PORTAL_INVITE` | `{ "kind": "DESK_QR" \| "DESK_MESSAGE", "channel": "EMAIL" \| "SMS", "identityMethod": null \| "PHOTO_ID" \| "HEALTH_CARD_WITH_PHOTO" \| "KNOWN_TO_CLINIC" }` → `201 { kind, expiresAt, url (DESK_QR only, returned once), sentTo (masked, DESK_MESSAGE only) }`. A new invite revokes the previous one. Errors: `409 INVALID_STATE` (account exists / not eligible), existing `NO_CONSENT`, `NO_RECIPIENT`, `CHANNEL_DISABLED` for a message. `HEALTH_CARD_WITH_PHOTO` means staff saw a card that carries a photo (labelled « Carte d'assurance maladie avec photo »); a card without a photo is not an identity method. Audit `PORTAL_INVITE_ISSUED`, detail `kind=DESK_QR; identity=PHOTO_ID`. With an `identityMethod`: `409 INVALID_STATE`, `details.reason = RECENT_CHANGE_BY_YOU`, when the same `actor_sub` changed this patient's e-mail, phone or birth date in the last 24 hours (one query on `PATIENT_UPDATED` rows). |
| `POST /api/patients/{id}/portal-access/verify` | `PORTAL_INVITE` | `{ "identityMethod", "accountCode" }` → portal-access DTO. `accountCode` is the 6-digit code the patient shows from Mon dossier (`POST /api/portal/me/verification-code`), so staff verify **the person who controls the account**, not whichever account is attached to the file; missing, wrong or expired → `422 CODE_INVALID` (5 tries per code, counted as in §3.4). Success: `BASIC → VERIFIED`, every **other** session of the account is revoked, `PORTAL_IDENTITY_VERIFIED`, security notice to **every** identifier of the account. `409 INVALID_STATE` without an active account; the same 24-hour same-actor rule as the invite. |
| `POST /api/patients/{id}/portal-access/reset` | `PORTAL_INVITE` | `{ "identityMethod" }` (required) → `201 { kind: "DESK_RESET", expiresAt, url }` — « Réinitialiser l'accès en ligne » for a patient who lost the phone or e-mail used to sign in. Only when the patient has an account and **arrived today** (`409 NOT_AT_DESK` otherwise). Issues a 10-minute desk QR; redeeming it (birth date, then the new identifier typed by the patient, then the code sent there) **replaces every identifier** of the account, revokes every session and passkey, and sends a security notice to the old values. Audit `PORTAL_ACCESS_RESET`. |
| `POST /api/patients/{id}/portal-access/lock`, `…/unlock` | `PORTAL_MANAGE` | `{ "reason": "…" }` (3–200) → DTO; lock revokes all sessions. This is the only way an account becomes `LOCKED` |
| `PUT /api/documents/{id}/patient-hold` | `CLINICAL_WRITE` | `{ "until": "2026-12-10", "reason": "…" }` — `until` after today and at most 30 days ahead [PO placeholder], reason 3–500 → `DocumentDTO` (+ `patientHoldUntil`, `patientHoldByName`); `DOCUMENT_HOLD_SET`. The hold ends by itself on that date (computed, no job). |
| `DELETE /api/documents/{id}/patient-hold` | `CLINICAL_WRITE` | → `DocumentDTO`; `DOCUMENT_HOLD_RELEASED` |
| `GET`, `PUT /api/settings/portal` | `SETTINGS_MANAGE` | the §16.2 switches (the desk code is write-only: the GET returns `selfArrivalCodeSet: true/false`) |

`ArrivalRowDTO.portal` = `{ "hasAccount": true, "assurance": "BASIC", "verificationRequested": true, "locked": false }`;
new notices `PORTAL_VERIFICATION_REQUESTED` and `PORTAL_LOCKED` (« Accès verrouillé — voir l'administration »); never
reasons: they never flip a row to `CHECK`.

Invite URL: `{frontend-base-url}/portal/invite#t=<token>` — the token is in the **fragment**, so it reaches no server
log. The QR encodes that URL and is rendered in the browser.

## 19. Phase 2 — policy, audit, notifications, state machines

### 19.1 Staff permissions and rows

`PORTAL_INVITE` (ADMIN, PHYSICIAN, NURSE, RECEPTION — reception pending §29 Q8) and `PORTAL_MANAGE` (ADMIN), appended
after `HEALTH_CARD_CAPTURE` in `Permission`; `RolePermissions`, the `MeControllerTests` lists, the web union,
`ROLE_PERMISSIONS` and the role-matrix grid follow.

| Method | Pattern | Permission | Roles | Insert after |
|---|---|---|---|---|
| GET | `/api/patients/*/portal-access` | `PATIENT_READ` | ALL | `PUT /api/patients/*/contact-owner` |
| POST | `/api/patients/*/portal-invite` | `PORTAL_INVITE` | ALL | previous |
| POST | `/api/patients/*/portal-access/verify` | `PORTAL_INVITE` | ALL | previous |
| POST | `/api/patients/*/portal-access/reset` | `PORTAL_INVITE` | ALL | previous |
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
| Notice: contact details changed at the clinic (to the old value) | `{clinicName} : les coordonnées de votre dossier ont été modifiées. Si ce n'est pas vous, communiquez avec la clinique{clinicPhoneSentenceFr}.` | `{clinicName}: the contact details in your file were changed. If this was not you, contact the clinic{clinicPhoneSentenceEn}.` |
| Notice: online access reset at the clinic | `{clinicName} : l'accès en ligne à votre dossier a été réinitialisé à la clinique. Si ce n'est pas vous, communiquez avec la clinique{clinicPhoneSentenceFr}.` | `{clinicName}: online access to your file was reset at the clinic. If this was not you, contact the clinic{clinicPhoneSentenceEn}.` |
| Notice (subject) | `{clinicName} – Avis de sécurité` | `{clinicName} - Security notice` |

From phase 2, `PatientService.update` and `PatientService.applyContactChange` call
`PortalMessenger.oldValueNotice(patientId, field, oldValue)` **after commit** for every change of e-mail or phone (sent
to the old value) and of birth date (sent to the current values), whether or not the patient has an account. It is a
transactional security message sent outside the consent gate and quiet hours ([PO] P12).

### 19.4 State machines

**Invite**: `ISSUED ──redeemed with the right birth date + code──▶ USED` · `ISSUED ──expiry (10 min QR / 72 h
message) | 5 failures | newer invite──▶ DEAD`.

**Account**: `(none) ──link enrolment | invite without identity method──▶ ACTIVE/BASIC ──staff verify──▶
ACTIVE/VERIFIED`; `(none) ──invite with identity method──▶ ACTIVE/VERIFIED`; `ACTIVE ──staff lock──▶ LOCKED ──staff unlock──▶ ACTIVE`
(failed codes never lock); `ACTIVE ──desk reset redeemed──▶ ACTIVE` (new identifiers, every session revoked); `any ──patient deleted | staff close (phase 3: death)──▶ CLOSED`.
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
- `409 SEE_RECEPTION` shows one sentence per `details.reason`, never a bare « voir l'accueil »: `UNDER_18` « L'accès en
  ligne est offert à partir de 18 ans. »; `NO_CONSENT` « Acceptez d'abord les messages de la clinique, ou demandez-le à
  l'accueil. »; `NO_CONTACT` and `CONTACT_RECENTLY_CHANGED` « Pour votre sécurité, l'accès se crée à l'accueil lors de
  votre prochaine visite. »; `ACCOUNT_EXISTS` « Un accès existe déjà : connectez-vous avec votre courriel ou
  cellulaire. »; `IDENTIFIER_FULL` « Ce courriel sert déjà à plusieurs dossiers : utilisez votre cellulaire. »;
  `PORTAL_OFF` « Service non offert par la clinique. ». Cases the desk cannot solve (a parent of a child under 14, a
  locked account) name « l'administration de la clinique »; the clinic phone is on every such screen.
- A `BASIC` account's home has the button « Afficher mon code de vérification » (6 digits with a 5-minute countdown)
  next to « Demander la confirmation ».
- Empty and error states: every list has an empty text; `401` → sign-in with « Votre session a expiré »; `404` on a
  section → home; network error → « Réessayer »; the clinic phone is on every error screen.
- WebAuthn through the browser API (`navigator.credentials`), no client library.
- Link page: the `done` screen of `/q/:code` gains « Créer mon accès à Mon dossier » when the session allows it
  (new member `previsit.canEnrol` of `PrevisitSummaryDTO`), with the channel choice and the code field.

### 20.3 Staff side

| Where | Change |
|---|---|
| Patient file (`PatientFileModule`, scope `patientFile`, keys `pf.portal.*`) | card « Mon dossier en ligne »: status chip (none / basic / verified / locked), last sign-in, « Inviter » (`*appCan="'PORTAL_INVITE'"`: QR dialog with a 10-minute countdown, or « Envoyer par courriel / texto »; optional select « Identité vérifiée par »), « Identité vérifiée » for a `BASIC` account (with the code field), « Réinitialiser l'accès en ligne » (`PORTAL_INVITE`, patient arrived today: identity select + QR), « Verrouiller » (`PORTAL_MANAGE`) |
| Documents tab | per document, for `CLINICAL_WRITE`: « Retenir pour le patient jusqu'au … » (date + reason) and « Libérer »; a held document shows a neutral chip « Retenu jusqu'au … » |
| Arrivals row | notice chip `chip.reason.PORTAL_VERIFICATION_REQUESTED` (Online access to confirm / Accès en ligne à confirmer); fix panel: select « Identité vérifiée par », field « Code affiché dans Mon dossier » (6 digits) + button « Confirmer »; notice `PORTAL_LOCKED` « Accès verrouillé — voir l'administration »; never blocks « Marquer l'arrivée » |
| Settings | card « Mon dossier » with the §16.2 switches, each with the line « Décision du responsable de la protection des renseignements requise » |

## 21. Phase 2 — work packages, acceptance criteria, end-to-end script

| Package | Owns (create unless "edit") | Depends on | Acceptance (summary) |
|---|---|---|---|
| **P2-BE-0 contract** (first) | `R/…/V10__patient_portal.sql`; entities and repositories for the six tables under `M/Models/portal/`, `M/Repositories/portal/`; edit `PatientDocument`, `ClinicSettings`, `Permission`, `RolePermissions`, `AuditAction`, `AuditResource`, `AccessPolicy`, `PhiCrypto` (new labels only; `keyedHash` exists since 1B); **the security plumbing every other package needs**: edit `M/config/SecurityConfig.java` (the `@Order(1)` portal chain and the second CORS configuration of §18.1), create `M/config/security/PortalSessionFilter.java`, `M/Services/portal/PortalSessionService.java` (`create(accountId) → {token, csrf}`, `resolve(token)`, `revoke`, `revokeAll`, idle/absolute expiry, `stepUp(sessionId)`), `M/config/security/PortalAccessPolicy.java` (every row of §18.2–18.4 already listed), `M/Services/portal/PortalAccess.java` (the resolver: own patient only in phase 2, sections by assurance and switches, 404/403 rules of §18.3), `M/Services/portal/PortalRules.java` (age constants and the pure `canSelfEnrol(Patient, ClinicSettings, boolean hasAccount, LocalDate today)`); DTO records `M/Models/Dto/portal/*`; edit `ArrivalRowDTO` (`portal` type) and `PrevisitSummaryDTO` (new boolean `canEnrol`, false until P2-BE-C fills it); edit `T/security/AccessMatrix`, `MeControllerTests`, `AccessPolicyCoverageTests` (skip `/api/portal/`), `MigrationTests`, `IntegrationTest`; create `T/security/PortalMatrix.java`, `PortalPolicyTests.java`, `PortalPolicyCoverageTests.java` (red until the handler packages land, like `AccessPolicyCoverageTests` in 1A), `T/support/PortalTestSessions.java` (inserts an account and a session row and returns the cookie and CSRF values, so BE-C/D/E/X test without the sign-in flow), `T/Services/portal/PortalAccessTests.java`, `PortalSessionServiceTests.java`; edit `T/config/SecurityTests.java` (staff JWT on `/api/portal/**` → 401, portal cookie on `/api/patients` → 401) | 1C | migration applies on H2 and PostgreSQL; `keyedHash` labels give different outputs; `blindIndex` output unchanged for existing rows; the cookie has the five attributes; idle and absolute expiry (clock); non-GET without CSRF → 403; `portal_enabled = false` → 404 everywhere; sessions stored only as keyed hashes |
| **P2-BE-A auth** | edit `PublicRateLimitFilter` (portal prefixes), `M/Services/PatientService.java` (old-value notices after commit, §19.3); create `M/Services/portal/PortalChallengeService`, `PortalAccountService`, `PortalMessenger`, `PortalMessages`; `M/controller/portal/PortalAuthController`, `PortalEnrolController`, `PortalMeController`, `M/controller/PublicPortalEnrolController` (the two `/api/public/previsit/account` endpoints; validates the `X-Previsit-Session` through the existing `PrevisitService` read method, no edit); tests `PortalAuthTests`, `PortalEnrolTests`, `PortalMessagesTests` | BE-0 | `auth/code` answers 202 with equal bodies and, over 40 calls each with the logging sender, a p95 duration difference under 50 ms between a known and an unknown identifier; a code works once; 5 wrong codes kill the challenge; 50 failures do not lock the account; the send back-off holds; a shared identifier returns the chooser; a contact changed 3 days ago gives `SEE_RECEPTION` `CONTACT_RECENTLY_CHANGED`; a staff change of phone sends the old-value notice; `verification-code` replaces the previous code; under-18 link enrolment → `SEE_RECEPTION`; invite: wrong birth date and unknown token give byte-identical 404s; tokens and codes are never stored in clear (assert on table contents); the security notice goes to the other channel |
| **P2-BE-B passkeys** (optional, after A) | `pom.xml` (one WebAuthn server library, lead approves), `M/Services/portal/PortalPasskeyService`, `M/controller/portal/PortalPasskeyController`, tests | BE-A | registration needs step-up; assertion signs in and sets step-up; a cloned-counter assertion is refused; relying-party id = host of `aftercare.frontend-base-url` |
| **P2-BE-C file API** | `M/Services/portal/PortalFileService`, `PortalJournalService`; `M/controller/portal/PortalFileController`; edit `M/Services/PrevisitService.java` (portal entry without the birth-date step; fills `PrevisitSummaryDTO.canEnrol` with `PortalRules.canSelfEnrol`); tests `PortalFileTests`, `PortalJournalTests` | BE-0 | another patient's id → 404 on every route; `BASIC` → 403 on verified sections; switches off → 404; the journal never contains a `sub` or a `detail` (assert on raw JSON, including a seeded reveal with a reason); every read writes one audit row with the portal actor; held document: list shows `held`, content → 404 |
| **P2-BE-D export** | `pom.xml` (one PDF library, lead approves; if P2-BE-B also needs `pom.xml`, BE-D goes second and only appends its dependency), `M/Services/portal/PortalExportService`, `FhirBundleBuilder`, `M/controller/portal/PortalExportController`, tests | BE-C (reads through `PortalFileService`) | step-up required; the bundle validates structurally (resource types, references resolve inside the bundle); switched-off sections are absent; nothing is written to disk; `PORTAL_EXPORTED` written |
| **P2-BE-E staff side** | `M/controller/PortalStaffController`, `M/Services/portal/PortalInviteService`; edit `DocumentService`, `DocumentController`, `DocumentDTO`, `SettingsController`, `ClinicSettingsService`, `ArrivalService`, `DeskStateCalculator`; tests `PortalStaffTests`, `DocumentHoldTests` | BE-0 | RECEPTION can invite and verify, cannot lock; verify without the account code → 422, with it the other sessions are revoked and every identifier gets a notice; the 24-hour same-actor rule blocks invite and verify; reset only for a patient arrived today, replaces identifiers and revokes sessions; `GET portal-access` writes `PORTAL_ACCESS_VIEWED`; under-14 → not eligible; a second invite kills the first; the QR URL is returned once and holds the token only in the fragment; hold longer than 30 days → 400; the arrivals row shows the notice only after a verification request |
| **P2-BE-X self-arrival** (optional) | `M/Services/SelfArrivalService`, `M/controller/PublicSelfArrivalController`, `M/controller/portal/PortalSelfArrivalController` (own files; its `PortalAccessPolicy` row is already added by BE-0), tests | BE-C, 1C | §18.4 rules; no staff click needed; refused cases answer one code; 3 wrong desk codes → `SEE_RECEPTION` |
| **P2-FE-0 contract** (first) | edit `W/app-routing.module.ts`, `W/i18n/i18n.service.ts` (boot skip), `W/i18n/dictionaries.spec.ts`, `fe-aftercare-web/src/styles.css`; create `S/portal.css`, `W/models/portal.model.ts` (every DTO of §18.2–18.5 as a TypeScript interface), `W/Services/PortalApi.service.ts` (+ spec incl. the no-staff-token proof; **one method per endpoint of §18.2–18.4**, so P2-FE-A and P2-FE-B only call it and never edit it), `W/components/portal/portal.module.ts` with `PortalShellComponent` and `portalAuthGuard`, two record files `W/components/portal/portal-auth.i18n.ts` (`signIn.*`, `invite.*`, `security.*`, `stepUp.*`, `errors.*`) and `portal-file.i18n.ts` (the other namespaces), each created with one key and both registered in `PAIRS`; the full route table of §20.1 in `portal.module.ts`, pointing at two NgModules it creates as stubs — `W/components/portal/auth/portal-auth-pages.module.ts` (stub components `PortalSignInComponent`, `PortalInviteComponent`, `PortalSecurityComponent`, `PortalStepUpDialogComponent`, exported) and `W/components/portal/file/portal-file-pages.module.ts` (stub components `PortalHomeComponent`, `PortalVisitsComponent`, `PortalVisitComponent`, `PortalAnswersComponent`, `PortalAnswerComponent`, `PortalMessagesComponent`, `PortalProfileComponent`, `PortalMedicalComponent`, `PortalDocumentsComponent`, `PortalJournalComponent`, `PortalDownloadComponent`) — and `W/components/portal/auth/portal-step-up.service.ts` with the signature `withStepUp<T>(call: () => Observable<T>): Observable<T>` (retries once after a successful step-up). **Afterwards `auth/**` and `portal-auth.i18n.ts` belong to P2-FE-A, `file/**` and `portal-file.i18n.ts` to P2-FE-B**; `portal.module.ts`, the shell and the guard stay with FE-0 (no later package in phase 2 edits them) | — | `/portal` loads outside the staff shell without a staff login; the initial bundle is unchanged within noise |
| **P2-FE-A auth pages** | `W/components/portal/auth/**`, `portal-auth.i18n.ts`; edit `W/components/patient-questionnaire/**` (enrol button on the `done` screen), `W/models/public-session.model.ts` (`canEnrol`), `W/Services/PublicQuestionnaire.service.ts` (+ spec: `requestAccount(code, channel)`, `verifyAccount(code, otp)`, still without the staff token) | FE-0 | flows of §18.2; the invite token is read from the fragment and removed from the address bar; same sentence for every identifier; 390 px and 1440 px screenshots |
| **P2-FE-B portal sections** | `W/components/portal/file/**`, `portal-file.i18n.ts` | FE-0 | only `sections` are shown; `403 STEP_UP_REQUIRED` opens the dialog and retries once; empty and error states; AA; 390 px |
| **P2-FE-C staff side** | `W/components/patient-file/portal-card/**` (declared in `W/components/patient-file/patient-file.module.ts`, placed in `W/components/patient-detail/patient-detail.component.html`; this package owns both files in phase 2), `W/components/patient-file/patient-documents/**`, `W/Services/PortalStaff.service.ts` (+ spec: portal-access, invite, verify, lock, unlock), `W/Services/Document.service.ts` (+ spec: hold, release), `W/components/front-desk/**`, `W/Services/PatientDesk.service.ts`, `W/components/settings/**`, `W/models/me.model.ts`, `W/testing/fixtures.ts`, `W/testing/role-matrix.spec.ts`, `W/i18n/dict/core.*`, `patient-file.*`, `pages.*`, `front-desk.*`, `W/shared/status.ts` | — | §20.3; buttons per role; `i18n:check` 0; budget |

End-to-end script, phase 2 (setup: reset; as ADMIN switch on pre-visit, `portal_enabled`,
`portal_self_enrol_enabled`; `LoggingEmailSender` prints codes in the API log — local profile only):

| # | Who | Action | Expected |
|---|---|---|---|
| 1 | Patient (Jean, link) | finish the pre-visit, then « Créer mon accès à Mon dossier », choose courriel | « Code envoyé à j•••@e•••.com » |
| 2 | Patient | enter the code from the log | lands on `/portal`; tiles: Visites, Mes réponses, Messages, Mes coordonnées; banner about confirming identity |
| 3 | Patient | open « Qui a consulté mon dossier » by URL `/portal/journal` | redirected home (section not available) |
| 4 | Patient | « Demander la confirmation » | banner changes to « Demande envoyée » |
| 5 | Patient + RECEPTION | the patient taps « Afficher mon code de vérification »; RECEPTION marks Jean's arrival, expands his row (« Accès en ligne à confirmer »), chooses « Pièce avec photo », types a wrong code, then the shown code, « Confirmer » | « Code incorrect » first, then the chip is gone; the arrival was never blocked |
| 6 | Patient | reload | tiles now include Qui a consulté, Télécharger (and Dossier médical / Documents only if the admin switched them on) |
| 7 | Patient | « Qui a consulté » | rows with « Dev Reception », role, « a consulté la liste des rendez-vous », « a confirmé votre identité »; own actions as « Vous »; no technical identifier anywhere |
| 8 | Patient | « Télécharger » → FHIR | step-up dialog; after the code a `.json` file downloads; a second download within 10 minutes asks nothing |
| 9 | Patient | sign out; sign in with an unknown e-mail | same sentence as for a known one; no code in the log |
| 10 | RECEPTION | Marie's file → « Inviter » → QR | QR with a countdown; opening the URL on another device asks the birth date, then a code |
| 11 | NURSE | Marie's documents: hold one until next week with a reason | Marie's portal (verified, documents on) shows « Un document sera disponible le … » |
| 12 | ADMIN | switch `portal_enabled` off | `/portal` shows « Service non offert »; `/api/portal/me` → 404 |
| 13 | Anyone | send a staff dev token to `/api/portal/me`; send the portal cookie to `/api/patients` | 401 and 401 |
| 14 | RECEPTION + Patient | switch the portal on again; Jean (arrived today) → file → « Réinitialiser l'accès en ligne », « Pièce avec photo » → QR; on another device the patient enters the birth date, a new e-mail `zzz-test-jean@example.com` and the code from the log | signed in; the old session is gone; the log shows a security notice to the old e-mail |

---

# PHASE 3 — Sharing, representatives, correction requests, visibility

## 22. Phase 3 — scope

### 22.1 What ships

| Area | Content |
|---|---|
| Patient-granted access « personne de confiance » | A `VERIFIED` adult chooses a person, sections and an end date; the person creates **their own** account; revocable at once; every access by the delegate appears in the patient's journal |
| Desk-assisted grant | For a patient without a smartphone or account: staff enter the delegate and the sections, a code goes to the **patient's own** phone or e-mail on file, the patient reads it out, staff type it. About 30 seconds, only on the patient's request and only while the patient is at the desk today |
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

## 23. Phase 3 — data model and migration V11

File: `R/db/migration/common/V11__delegated_access.sql`.

| Table | Columns | Constraints / indexes |
|---|---|---|
| `portal_delegations` | `id`, `patient_id NOT NULL`, `delegate_account_id` (null until accepted), `delegate_name VARCHAR(120) NOT NULL`, `kind VARCHAR(24) NOT NULL`, `basis VARCHAR(24) NOT NULL`, `scopes VARCHAR(120) NOT NULL` (comma-separated, validated in Java), `status VARCHAR(10) NOT NULL`, `starts_at`, `expires_at`, `review_at DATE`, `document_type VARCHAR(40)`, `document_date DATE`, `note VARCHAR(500)`, `created_by VARCHAR(255) NOT NULL` (actor string), `created_by_name VARCHAR(255)`, `created_at`, `ended_at`, `ended_by VARCHAR(255)`, `end_reason VARCHAR(24)`, `version BIGINT DEFAULT 0 NOT NULL` | CHECKs: kind (`PATIENT_GRANTED`,`LEGAL_REPRESENTATIVE`); basis (`CONSENT`,`PARENT_UNDER_14`,`TUTOR`,`MANDATARY`,`ART_24_OPINION`,`CARE_CONSENT_ART_22`); status (`PENDING`,`ACTIVE`,`ENDED`); end_reason (`REVOKED`,`RENOUNCED`,`EXPIRED`,`AGE_14`,`DECEASED`,`STAFF_ENDED`,`BLOCKED`,`DECLINED`); indexes on `patient_id`, `delegate_account_id` |
| `portal_delegation_invites` | `id`, `delegation_id NOT NULL`, `token_hash VARCHAR(64) NOT NULL`, `identifier_hash VARCHAR(64) NOT NULL`, `identifier_enc VARCHAR(1024)` (cleared on use), `channel VARCHAR(8)`, `expires_at` (7 days), `used_at`, `failures INTEGER DEFAULT 0 NOT NULL` | `uk_delegation_invites_token UNIQUE (token_hash)` |
| `privacy_requests` | `id`, `patient_id NOT NULL`, `account_id`, `kind VARCHAR(16) NOT NULL`, `text VARCHAR(2000) NOT NULL`, `received_at NOT NULL`, `due_at DATE NOT NULL` (received + 30 days), `status VARCHAR(10) NOT NULL`, `closed_at`, `closed_by_sub`, `closed_by_name`, `outcome VARCHAR(16)`, `outcome_note VARCHAR(1000)` | CHECKs: kind (`ACCESS`,`RECTIFICATION`); status (`OPEN`,`CLOSED`); outcome (`GRANTED`,`PARTIAL`,`REFUSED`); index on `(status, due_at)` |

Altered: `patients` + `deceased_at DATE`, `representation_block BOOLEAN DEFAULT FALSE NOT NULL`; `care_notes` +
`patient_visible_at`, `patient_visible_by_sub VARCHAR(255)`, `patient_visible_by_name VARCHAR(255)`; `clinic_settings` +
`delegation_enabled BOOLEAN DEFAULT FALSE NOT NULL`, `delegation_minor_enabled BOOLEAN DEFAULT FALSE NOT NULL`,
`portal_show_notes BOOLEAN DEFAULT FALSE NOT NULL` (reset list of `IntegrationTest` again).

Constraints re-created with all V10 values plus — audit actions: `DELEGATIONS_VIEWED`, `DELEGATION_GRANTED`, `DELEGATION_ACCEPTED`,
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
`JOURNAL` or `PROFILE` writes; a delegate with `DOWNLOAD` exports only the delegated sections, and its `Patient`
resource carries the name only (no birth date, contacts or address). A `LEGAL_REPRESENTATIVE` delegation stays
`PENDING` — and `PortalAccess.resolve` refuses it — until the delegate's own account is `VERIFIED` through the
code-bound desk verification of §18.5.
`PortalAccess.resolve` order: own patient → active delegation with the section, `starts_at ≤ now < expires_at`,
patient not deceased, not blocked, and for `PARENT_UNDER_14` the patient is still under 14 **at request time**
→ otherwise 404.

### 24.2 Staff endpoints and rows

| Method, pattern | Permission | Roles | Request → response |
|---|---|---|---|
| `GET /api/patients/*/delegations` | `PATIENT_READ` | ALL | → the list of §24.1 plus `createdByName`, `documentType`, `documentDate`, `reviewAt` (no identifiers); audit `DELEGATIONS_VIEWED` / `DELEGATION` |
| `POST /api/patients/*/delegations/desk-grant/start` | `PORTAL_INVITE` | ALL (reception [PO]) | `{ delegateName, delegateIdentifier, scopes, expiresAt, channel }` → `202 { grantId, sentTo (masked, the **patient's** contact) }`; `NO_RECIPIENT` when the patient has no contact on file; `409 NOT_AT_DESK` unless the patient arrived today (a desk grant must not be phishable by phone) |
| `POST /api/patients/*/delegations/desk-grant/confirm` | `PORTAL_INVITE` | ALL | `{ grantId, patientCode }` → `201` delegation (`PENDING`, invite sent to the delegate); `422 CODE_INVALID`; audit `DELEGATION_GRANTED`, detail `desk-assisted` |
| `POST /api/patients/*/representatives` | `PORTAL_MANAGE` | ADMIN_ONLY | `{ basis, delegateName, delegateIdentifier, documentType, documentDate, reviewAt, scopes?, note }` → `201`; `REPRESENTATIVE_RECORDED`, detail `basis=TUTOR` (never the document content); `409 INVALID_STATE` for `PARENT_UNDER_14` on a patient aged 14+ or with `representation_block` |
| `POST /api/patients/*/representatives/*/end` | `PORTAL_MANAGE` | ADMIN_ONLY | `{ reason }` → `200`; `REPRESENTATIVE_ENDED` |
| `POST /api/patients/*/deceased` | `PORTAL_MANAGE` | ADMIN_ONLY | `{ date }` → `200`; ends every delegation and closes the account; `PATIENT_DECEASED_SET` [PO] |
| `PUT /api/notes/*/patient-visibility` | `CLINICAL_WRITE` | CLINICAL | `{ "visible": true }` → `CareNoteDTO`; `NOTE_VISIBILITY_CHANGED` |
| `GET /api/privacy-requests` | `PORTAL_MANAGE` | ADMIN_ONLY | `?status=OPEN` → page, soonest `dueAt` first |
| `POST /api/privacy-requests/*/close` | `PORTAL_MANAGE` | ADMIN_ONLY | `{ outcome, note }` → `200`; `PRIVACY_REQUEST_CLOSED` |
| `GET`, `PUT /api/settings/sharing` | `SETTINGS_MANAGE` | ADMIN_ONLY | the three V11 switches |

`/api/privacy-requests` is the **only new staff prefix of the whole spec**: the package that adds it also adds
`/privacy-requests` and `/privacy-requests/*` to `staffApiAllowedList` and updates the exact-list assertion in
`auth.config.spec.ts` (21 → 23 entries).

### 24.3 Messages (`PortalMessages`, placeholders until [PO]/translator)

| Message | fr-CA | en-CA |
|---|---|---|
| Delegate invitation | `{clinicName} : une personne souhaite vous donner accès à son dossier en ligne. Pour accepter, d'ici 7 jours : {link}` | `{clinicName}: someone would like to give you access to their online file. To accept, within 7 days: {link}` |
| To the patient: access granted | `{clinicName} : un accès à votre dossier en ligne a été accordé. Si ce n'est pas vous, communiquez avec la clinique{clinicPhoneSentenceFr}.` | `{clinicName}: access to your online file was granted. If this was not you, contact the clinic{clinicPhoneSentenceEn}.` |
| To the patient and the delegate: access ended | `{clinicName} : un accès à un dossier en ligne a pris fin.` | `{clinicName}: an access to an online file has ended.` |
| Desk-grant code (to the patient) | `{clinicName} : pour autoriser l'accès demandé à l'accueil, donnez ce code à la réception : {code}. Donnez ce code uniquement en personne au comptoir, jamais au téléphone.` | `{clinicName}: to authorise the access requested at the front desk, give this code to reception: {code}. Give it only in person at the desk, never over the phone.` |

### 24.4 Job and state machines

`DelegationTransitionJob` (nightly 02:30 Toronto, job lock `delegation-transition`, actor
`system:delegation-transition`): ends `PARENT_UNDER_14` rows whose patient is 14 today or older (`AGE_14`), `ACTIVE`
rows past `expires_at` (`EXPIRED`), `PENDING` rows whose invite expired (`DECLINED`), all rows of deceased patients
(`DECEASED`); writes `DELEGATION_ENDED` per row and sends the "access ended" notice. The resolver enforces the same
rules at request time, so the job is bookkeeping, not the guard.

**Delegation**: `PENDING ──delegate accepts──▶ ACTIVE ──revoke | renounce | expiry | 14th birthday | death | staff
end | block──▶ ENDED`; `PENDING ──invite expired | patient cancels──▶ ENDED`. `ENDED` is final (a renewal is a new row). A
`LEGAL_REPRESENTATIVE` leaves `PENDING` only when accepted **and** the delegate account is `VERIFIED`.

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
| **P3-BE-0 contract** (first) | V11; entities and repositories; enum and constraint additions; `AccessPolicy` + `AccessMatrix` + `PortalAccessPolicy` + `PortalMatrix` rows; `ClinicSettings`, `IntegrationTest`, `MigrationTests`; DTO records; **all four phase-3 texts of §24.3 in `M/Services/portal/PortalMessages.java`** (+ its whitelist test), so BE-A and BE-B only call them | migration applies; matrix green except handler coverage |
| **P3-BE-A resolver and patient-granted** | edit `M/Services/portal/PortalAccess.java`; create `DelegationService`, `PortalDelegationController`, `PortalDelegateEnrolController` (the three `/api/portal/enrol/delegation*` endpoints), tests | a delegate sees exactly the granted sections and 404 elsewhere; revocation takes effect on the next request; an expired grant gives 404 without the job having run; a delegate never gets `JOURNAL`; every delegate read writes an audit row with `delegate:account:{id}` and the patient's journal shows it by name; minors blocked unless the switch is on; a representative whose account is `BASIC` gets 404; a delegate's FHIR `Patient` has the name only |
| **P3-BE-B staff side** | create `DelegationStaffController`, `RepresentativeService`, the desk-grant flow, the `deceased` endpoint, `DelegationTransitionJob`, tests | RECEPTION cannot record a representative (403); `PARENT_UNDER_14` refused at 14+; the job ends parental access on the 14th birthday (clock test) and the resolver already refuses that morning; desk grant needs the patient's code and the patient's arrival today; `GET delegations` writes `DELEGATIONS_VIEWED`; no document content is stored |
| **P3-BE-C requests and notes** | `PrivacyRequestService`, `PrivacyRequestController` (staff + portal), note visibility in `NoteService` / `NoteController` / `CareNoteDTO`, portal notes endpoint, settings endpoints; edit `PortalExportService` / `FhirBundleBuilder` (released notes only, as `DocumentReference` with a `text/plain` attachment, when `portal_show_notes` is on), tests | `due_at` = received + 30 days in the business zone; only ADMIN lists and closes; an unreleased note is absent from the portal and from the export |
| **P3-FE-A portal side** | everything under `W/components/portal/**` in phase 3 (new `sharing/**` and `requests/**`, the profile selector in `PortalShellComponent`, the `p/:pid` routing in `portal.module.ts`, the notes list in `PortalMedicalComponent`, the delegation landing page), `W/Services/PortalApi.service.ts` (+ spec), `W/models/portal.model.ts`, `portal-sharing.i18n.ts`, its `PAIRS` entry in `W/i18n/dictionaries.spec.ts` | flows above; a delegate cannot reach the sharing or security pages of the patient; 390 px |
| **P3-FE-B staff and requests** | `W/components/patient-file/delegation-card/**` (new; declared in `patient-file.module.ts` and placed in `patient-detail.component.html`, both owned by this package in phase 3), the notes toggle in `W/components/patient-file/patient-timeline/**` and `W/Services/Timeline.service.ts`, `W/Services/Delegation.service.ts` (new), settings tabs (`W/components/settings/**`), `W/auth.config.ts` + `auth.config.spec.ts` (the two new entries), `Services/PrivacyRequest.service.ts`, dictionaries | role visibility; the allow-list spec lists exactly 23 entries; `i18n:check` 0 |

End-to-end script, phase 3 (setup: phase-2 state with Marie `VERIFIED`; ADMIN switches `delegation_enabled` on):

| # | Who | Action | Expected |
|---|---|---|---|
| 1 | Marie | Portal → « Partager avec un proche » → name « Zzz-Test Fille », her e-mail, sections Visites + Messages, 90 days | step-up, then « Invitation envoyée »; the row shows « En attente » |
| 2 | Delegate | open the link from the log, create an account with the code | « Vous avez maintenant accès au dossier de Marie »; tiles: Visites, Messages only |
| 3 | Delegate | try `/portal/p/{marie}/medical` and `/journal` | redirected home (404 from the API) |
| 4 | Marie | « Qui a consulté » | « Zzz-Test Fille — a consulté vos rendez-vous » |
| 5 | Marie | « Retirer l'accès » | the delegate's next click shows « Cet accès a pris fin » |
| 6 | RECEPTION | mark Jean's arrival today; Jean's file → « Partager avec un proche (à l'accueil) », fill, « Envoyer le code au patient »; type the code from the log | grant created; RECEPTION sees no « Inscrire un représentant légal » button |
| 7 | ADMIN | record a `PARENT_UNDER_14` representative on a test child « Zzz-Test Enfant » born 13 years and 364 days ago; advance the clock one day (test) or wait | access works today, ends on the birthday; the list shows « Fin : 14 ans » |
| 8 | Marie | « Demander une correction », text | « Réponse attendue au plus tard le … (30 jours) »; ADMIN sees it under Settings → Demandes |
| 9 | NURSE | release one note of Marie; ADMIN switches `portal_show_notes` on | Marie sees that note only |

---

## 27. Staff workload check

"Before" is the application as it is today (2026-11-26); "after" is this spec. Keystrokes count typed characters;
"scan" is one scanner trigger. Minutes and seconds are estimates until a stopwatch pilot in a partner clinic.

| Staff step | Before | After |
|---|---|---|
| Note that a patient with an appointment has arrived | Not possible in the product (paper or memory) | 3–4 letters + Enter (1A), or scan + Enter (1B) |
| Same, on a return visit with the card on file | — | scan + Enter; nothing else is asked when the row is « Prêt » (1B) |
| A parent with two children booked together | — | one arrival + one Enter for the others from the toast (1B) |
| Find a patient's file from the desk | Patients (1 click) + type the name + « Ouvrir » (1 click) | type in the box + Shift+Enter (today's rows in 1A; any file, by name, birth date, phone digits or card in 1B) |
| Answer a caller "à quelle heure est mon rendez-vous ?" | Patients or day board, search | type name or the last 4 digits of the phone; nothing is recorded unless the row is arrived on purpose (1B) |
| Create a patient at the desk | 2 clicks to open the drawer, **8 mandatory fields**, 1 click to save | Enter on « Nouveau patient », **3 fields** (2 when the birth date is read from the card) + optional phone and one consent tap, Enter (1B) |
| Second child of the same parent | 8 fields again | « Autre enfant du même parent » + first name + birth date (1B) |
| Put the NAM on the file | Reception cannot. A nurse: open file → Medical → edit (3 clicks) + 12 characters + save | 0 extra: the scan that found the patient stores it (or 12 typed characters once) (1B) |
| Card expiry | Not recorded; discovered at the counter | 4 digits + Enter in the same box, once per card life (4 to 8 years [S]), skippable; 0 when the patient declared it at home (1C) |
| Expired card or no card: note for whoever bills | Paper note beside the screen | 1 optional click on the row (1B) |
| Walk-in for a known patient | Appointments → New (2 clicks), pick the patient in a select of all patients, type, specialty, date and time (must be in the future, so "now" is refused), duration, save: about 6 inputs + 3 clicks | search result → « Sans rendez-vous » (1 click), 2 pre-filled selects, Enter; never a dead end when no questionnaire exists (1B) |
| Check for an existing file before creating | Manual search, nothing warns | Automatic, wider rule; 1 Enter on « Utiliser ce dossier »; a known duplicate is flagged in 1 click (1B) |
| Questionnaire missing at arrival | Open the appointment (2 clicks), regenerate or send the link (1–2 clicks); fails silently without consent | Expand the row (1 click) + consent tap if needed + 1 click (1A) |
| Record contact consent | Open file → contact preferences → choose → save (about 4 clicks) | 1 click on the row or in the appointment form at booking (1A); 0 when the patient answered at home (1C) |
| Ask "have your contact details changed?" and update | Spoken; on a change: open file, edit drawer, type, save (about 4 clicks + typing) | 0 when the patient confirmed at home; 1 click « Appliquer » (consent included) when they proposed a change (1C) |
| Confirm attendance by phone the day before | A call per patient | 0 for patients who tapped « Oui, je serai là » (1C) |
| A patient who cannot come | Patient calls | 0 calls: « Annulation demandée » on the row, 1 click to cancel (1C) |
| Locked online check | — | 1 click « Débloquer » or finish at the desk with the existing one-click controls (1C) |
| Undo a wrong arrival | — | Ctrl+Z (empty box) within 6 s, or 1 click on the row all day |
| Mark a self-arrival as seen | — | 0: self-arrival sets the real timestamp (phase 2, optional) |
| Create a patient account | — | 0 by default (the patient does it from the link); desk invite: 1 click + scan by the patient (phase 2) |
| Confirm identity for the whole file | — | 1 select + type the 6-digit code the patient shows + 1 click, once per patient, only for patients who asked, at an arrival that is already happening (phase 2) |
| Patient changed phone and cannot sign in | — | « Réinitialiser l'accès en ligne » at the desk: 1 select + QR (phase 2) |
| Hold a document from the patient | — | 0 by default; exception: a date and a reason by a clinician |
| Family access for a patient without a smartphone | Paper authorisation | About 30 seconds at the desk, only on request and only while the patient is there (phase 3) |
| Privacy requests | Paper, 30-day clock tracked by hand | A list with the due date (administrator only) |
| New things reception must watch | — | None: no inbox, no pop-up; states are chips on the row they already look at; the list refreshes itself every 20 s |
| One-time costs | — | Plug in a USB scanner (keyboard mode, Enter suffix); learn one screen with one box; the admin enters settings once |

Steps that this spec **adds** and why they are accepted: the Enter that records an arrival (it replaces paper and is
also the search and the card capture); the optional expiry (once per card, typed in the same box); the optional card
note (replaces a paper note); « Appliquer » on a proposed contact change (replaces a spoken question and a four-click
edit, and now carries the consent so nothing is asked twice); the consent tap at booking (it is what makes the link
message go out at all); the identity confirmation (once per patient, optional).

## 28. Deliberately not built (and deferred)

| Not built | Why |
|---|---|
| A new `ARRIVED` appointment status | D2 |
| Storing or uploading a card image, camera frame or raw barcode payload; OCR | Hard rule; CAI position [V]; OCR is about 2 MB and its output must be proofread |
| Camera barcode scanning, 2D-code field parser | Symbology and payload unpublished [S]; test real cards of both generations first. Later option: lazy self-hosted `zxing-wasm` (its default wasm location is a public CDN and must be overridden) |
| NAM check-digit rejection, "valid with RAMQ", live eligibility, card sequence number | No public algorithm; no access to the RAMQ service [S]; necessity (art. 13) |
| Deriving sex or gender from the NAM; matching its letters to the current name | Wrong by design (X marker, birth surname) [V] |
| NAM as identifier, login factor or anything on a public page; unique constraint on it | A-29 art. 9.0.0.1; existence oracle; infant on a parent's card |
| Patient merge | Irreversible across audit, documents, messages; needs its own spec. A duplicate **flag** is built (1B) |
| Fees, receipts, RAMQ refund forms, billing codes | Not a billing product; one optional card note per arrived row is built (1B) |
| Kiosk, shared tablet, names on a waiting-room display, ticket numbers, geofencing | Hardware, greeter, CSA/ASC B651.2, a [PO] rule for displays; phone-first covers more people |
| Mandatory pre-visit | Top patient complaint; harms exactly the elderly patient |
| Patient self-cancellation, reschedule, waitlist backfill, reply-to-confirm, no-show fee | No slot model (`clinician` is free text); a cancel **request** is built (1C); recommended next project |
| Approval inbox for patient changes | It would be an inbox. Proposals appear on the arrivals row and in the patient-file header only |
| Passwords; Auth0, social or SAG sign-in for patients | Failure point for older patients; tells a third party who is a patient; SAG not known to be open to private vendors |
| Portal accounts under 14; self-enrolment under 18 | Art. 21 [V]; contact ownership for 14–17 undecided |
| Category-wide result delays | Ministry DSQ policy, not clinic law; only individual documented holds |
| Restriction of a named staff member (art. 7) as a toggle | It is a signed written notice with staff follow-up; goes through the privacy request list |
| After-death access | Separate regime (art. 27–31); access simply ends |
| WebSocket / SSE | Polling is enough for a desk and adds no infrastructure |

**Deferred** (designed enough to restart, not in any phase's packages):

| Deferred | Rule to keep when it is built |
|---|---|
| Optimistic lock `patients.version` and `PUT` conflict | Exclude card, consent, notice, key and stamp fields from the lock (`@OptimisticLock(excluded = true)`) so desk activity never conflicts with a clinician's edit drawer |
| `patients.created_at` | — |
| QR code of the link on the row | Rendered client-side by a small MIT library in the lazy chunk (measured with `npm pack`, no CDN); hidden after 60 seconds or at the next key press, shown again only on click |
| Second reminder `PREVISIT_NUDGE` | Only to patients without an intake; same-recipient same-day links of several children batched into one message listing the first names |
| `CONTACT_CONFIRM_DUE` notice | Only when pre-visit is on, the patient opened the link and did not finish the contact step; never for patients who never used the link |
| Idle lock of the whole staff app (default 10 minutes) | **Go-live precondition** for 1A in production (§2); 1A only masks the Arrivals list |
| Paged and audited `GET /api/patients`, or `403` for RECEPTION with the patients page moved to `POST /api/patients/search` | **Go-live precondition** for 1B in production (§30) |
| Fast user switching at a shared desk PC | Needed for a truthful audit trail; individual staff accounts at the desk are a precondition for `portal_enabled` (§16.3) |
| Server-side paging of the appointment form's patient select | Use the 1B search endpoint |

## 29. Open questions and the safe defaults chosen

None of these blocks the implementation of phase 1A. The default is what the code does until someone decides otherwise.
Go-live preconditions per phase are in §2.

**Owner**

| # | Question | Default in this spec |
|---|---|---|
| Q1 | May RECEPTION look a patient up by NAM, set a NAM on a file that has none, replace a parent's card on an infant's file, set the expiry and undo its own attach within 10 minutes (`HEALTH_CARD_CAPTURE`), without ever seeing, revealing or clearing it? | Yes (1B). Without it the owner's request (card at check-in) cannot be met |
| Q2 | E-mail, phone, gender and address become optional for every patient (phone stays visible in the desk form) | Yes (1B) |
| Q3 | A patient's contact change from a link is a proposal that staff apply with one action **only while the patient is at the desk** | Proposal, at the desk |
| Q4 | Index key derived from `PHI_ENCRYPTION_KEY` (nothing to provision) or a separate `PHI_INDEX_KEY` | Derived |
| Q5 | Should reception land on Arrivals after sign-in, and should Arrivals get its own top-bar item? | No to both; the Appointments item opens the last view used in that browser, so a secretary lands on Arrivals in one click |
| Q6 | Buy one recommended USB 2D imager per desk and test it with real cards of both generations (Caps Lock, keyboard layout, **and the order in which the expiry is printed**) before printing the setup sheet | Typing works without it; the expiry parser accepts MMAA and AAAA-MM |
| Q7 | Accept, later, the QR library and, in phase 2, one WebAuthn and one PDF library | QR deferred; passkeys and PDF are separate packages |
| Q8 | May RECEPTION invite patients to the portal, confirm identity and reset online access (`PORTAL_INVITE`)? | Yes, pending the privacy officer |
| Q9 | Self-arrival with a desk code as the only presence check | Feature off; if accepted, the code rotates daily |
| Q10 | Patient self-cancellation and waitlist as the next project | Not built; a cancel request is |
| Q11 | Before production: an idle lock of the staff app (1A) and a paged, audited patient list for reception (1B) — who builds them and when? | Listed as go-live preconditions; not in the phase packages |
| Q12 | Individual staff accounts at the desk (no shared login) before the portal is switched on | Precondition for `portal_enabled` |
| Q13 | Reception receives the plain link code (« Nouveau lien », existing `AppointmentWithCodeDTO`) and a usable link opens the patient's whole message thread: should reception get only « Envoyer le lien » (no copy field), or should a staff-issued link stop opening the thread? | Unchanged existing behaviour; issuance is audited from 1A (`ACCESS_LINK_ISSUED`) and the thread closes at the start time (D16); decide before 1A production |

**Privacy officer**

| # | Question | Default in this spec |
|---|---|---|
| P1 | Recording the NAM for care that is not publicly funded (LRSSS art. 13) | NAM always optional; « Pas de carte au dossier » is information, never a to-do |
| P2 | The old mask plus the birth date and sex reconstructed the number | Resolved in 1B: the stored mask keeps the last two characters only; confirm the new form is acceptable |
| P3 | Collection notice (art. 14, six items) and consent wording; notice versioning | Pre-visit off; the notice step is hidden until a text is entered; every text is marked « à valider » |
| P4 | 14–17: who receives the visit link, whether the pre-visit may show contact and consent steps to them, wording for under-14 (« pour votre enfant ») | Contact and consent steps hidden for 14–17; links unchanged from today |
| P5 | Retention of pre-visit rows, change requests, portal sessions, challenges, invites, duplicate flags | Kept; secrets and proposed values are erased when used |
| P6 | Patient journal: which events, list views shown or collapsed, staff roles shown | Portal off |
| P7 | Everything in §16.3 and §22.2 | Portal and sharing off |
| P8 | Expired-card guidance text (the patient pays and has one year to claim from RAMQ; exceptions [V Protecteur du citoyen]); the clinic's exact billing rule is unverified | No built-in text; the clinic writes its own in settings, marked « à valider avec votre agence de facturation » |
| P9 | Is each customer clinic an LRSSS « cabinet privé de professionnel »? | Assumed |
| P10 | Verbal consent recorded by staff at the desk or at booking (wording of the question, what is documented) | One click, audited with `via=desk`; question text marked placeholder |
| P11 | Copying a parent's contact and consent to a sibling's new file (« Autre enfant du même parent ») | Copied, audited `copiedContact` |
| P12 | Is the appointment link (and the portal code) a transactional message that may be sent without `contact_consent = GRANTED`? | No: consent is required as today; the desk asks it in one click |
| P13 | Portal: may one e-mail or phone serve up to 3 accounts (couples)? Length of the cooling period before codes go to a changed contact (placeholder 7 days) | Allowed, max 3; 7 days |
| P14 | At a patient's 14th birthday, must automated links to a contact owned by a parent stop until confirmed? | Not stopped; the row shows « À qui est ce numéro ? » for 14–17 |
| P15 | EFVP or documented exemption per phase (1A list audit and desk consent; 1B NAM processing; 1C public collection and SMS/e-mail providers possibly outside Quebec) | Go-live preconditions in §2 |

**Clinician**: questionnaire content stays a placeholder; which documents and notes patients see, and the maximum hold.

## 30. Risks

| Risk | Mitigation |
|---|---|
| A leak of the PHI key reveals the NAMs, the index and every keyed hash | Same exposure as today for the NAMs; the index adds nothing an attacker with the key does not already have. No key id or rotation exists (known limitation); rebuild procedure in §3.1.5 |
| The old masked NAM was reconstructable with the birth date (verified in code) | Fixed in 1B (D10, V8 rewrite); D10 for every new DTO |
| Staff could test guessed NAMs through the lookup | Permission, 120 lookups per hour per subject (× number of API instances, in memory), one audit row per result, `probe_hash` on fruitless lookups, yearly access review (R-22.1 r.2 art. 7 [V]) |
| **A stolen or unattended reception session** | What it can do after 1B: search every file by name, birth date, phone digits or card (300 + 120 per hour, audited); read today's arrivals list (audited once per day); attach a NAM to a file without one (audited, undo window 10 min); create patients and walk-ins; record consent; apply a contact proposal for a patient marked arrived today (1C); edit contact details through the existing `PUT /api/patients/{id}` (existing, `PATIENT_WRITE`); and, until the precondition of §28 is met, **dump every patient with e-mail, phone and city through `GET /api/patients`** (existing, unpaged, unaudited). From phase 2: invite, verify (needs the code the patient shows in Mon dossier), reset access (in person, arrived today), desk grant (arrived today). Mitigations: Arrivals idle masking (1A), app idle lock and paged list as go-live preconditions, individual accounts before the portal, phase-2 cooling period and old-value notices |
| Link issuance gives thread access (verified in code by a parallel review, journal `efvp-redteam`): reception sees the plain code of « Nouveau lien », and a usable link opens the patient's whole message thread without `CLINICAL_READ` and unaudited; reception can also record consent right after editing an e-mail | Existing behaviour, not widened by this spec: the 1A desk shows the same copy field the appointment detail already shows. Now audited (`ACCESS_LINK_ISSUED`, consent `via=desk`); the thread closes at the start time (D16); old-value notices from phase 2; owner question Q13 before 1A production |
| Wrong file picked for a common name | Birth date on the highlighted row and every candidate; name matches never link automatically; candidates never pre-highlighted; `HEALTH_NUMBER_MISMATCH` stops the attach (arrival still possible); desk undo of an attach |
| A scan lands in the wrong field or is mangled by Caps Lock or the keyboard layout | Focus never leaves the box on its own; scan guard on every desk field; server rejects NAM-shaped names and clinician values; upper-case normalisation and shape validation; typing is an equal path; test before the setup sheet |
| Relaxed `PatientDTO` creates files that cannot be notified | Phone visible in the desk form; notifications already skip with `NO_RECIPIENT`; the row shows « Aucun moyen de contact » |
| Longer link life | Only the questionnaire and pre-visit; the thread keeps the start-time cut-off; reminders never after the start |
| Reads still not audited: `GET /api/patients` (whole list), timeline, documents list, check-ins, alerts, follow-ups, contacts, care team, preferences, notifications, inbox, existing link reads | Out of scope here; `AuditService.recordListView` / `recordAccessBatch` are built so those endpoints can adopt them. The patient journal (phase 2) must say it is not the official register |
| Plaintext PHI columns added by this spec (EFVP inventory) | `patient_duplicate_flags` (ids only), `appointments.card_note` (a code), `privacy_requests.text`, `portal_delegations.note`; the proposed contact value is encrypted (`new_value_enc`) and erased when decided |
| Audit growth from list views | One row per actor, patient and day |
| Birth date as the public check is weak (family knows it) | It opens only masked data, proposals and the patient's own consent; 5 tries; contact and consent hidden for 14–17; applying a proposal needs the patient at the desk; the whole file needs a verified, code-bound account |
| Shared waiting-room address hits rate limits | Per-IP 120 per minute; identity failures do not charge the failure bucket; trusted proxies must be configured before pre-visit goes live |
| Rate limits are in memory per instance | The identity counter, code attempts and invite failures live in the database and are the real guards; the staff limits are stated as "per instance" |
| Portal is a new attack surface | Separate chain, hashed opaque sessions, uniform responses and timing, 404 for foreign patients, no PHI in URLs (codes in headers, tokens in fragments), step-up, switches default off, EFVP first, no remote lock-out |
| SMS code interception | Codes never unlock export or sharing without step-up on a session; security notice on the other channel and to old values |
| Cookie not sent because the API and the web app are on different sites | Deployment requirement stated in §18.1; `FRONTEND_BASE_URL` remains a known gap |
| A 14–17 patient's care leaks to a parent | Contact and consent hidden in the pre-visit; no parental access after 14 without a recorded art. 24 decision; minors cannot self-enrol; « À qui est ce numéro ? » notice; phase 3 blocked on [PO] |
| Shared front-desk logins make `arrived_by` and the journal wrong | Individual accounts are a precondition for `portal_enabled` (§16.3); until then `arrived_by` is "the desk" |
| Placeholders shipped as final | Notice, consent, guidance, reminder wording and questionnaires are marked « à valider » in the settings UI and in this spec |
| Bundle budget (650 kB, 633.58 kB recorded; the budget is a warning only) | Acceptance reads the warning text and reports the number; eager additions listed per phase; everything else lazy |
| Local seed changes only show on an empty database | Reset documented; `LocalProfileTests` pins the counts |
| Benefit unknown until used | Measure: seconds from first key to arrival, share of arrivals by card vs name, duplicates avoided and flagged, pre-visit completion (expect half to two-thirds at best [vendor figures only]), « Rien n'a changé » share, proposals applied, cancel requests |

---

## Appendix A — how the r3 critiques were resolved

S = secretary, P = security-privacy, F = feasibility. "§" points to where the change lives.

| # | Critique | Resolution | Where |
|---|---|---|---|
| S1 | Apply wipes consent, stops messages | Consent kept when given after the proposal in the same pre-visit (no cancel); otherwise consent asked inside the one apply action; test "follow-up SMS still sent to the new number" | §12.3, P1C-BE-B |
| S2 | New patients never get the link | One-click consent in the fix panel above « Envoyer le lien », in the appointment form (1A) and in the quick drawer (1B); [PO] P12 on transactional links | §5.5, §7.5, §7.9, §11.5, §29 |
| S3 | Scan into the wrong field | Focus never moves out of the box; expiry typed in the box while the toast shows; scan guard on every desk field; burst never submits; specs | D35, §11.5 |
| S4 | Walk-in dead end | Walk-in created without a questionnaire when none matches; `walkInOptions` warns before submit; both cases tested | D36, §11.3 |
| S5 | No desk tool when the phone changed | « Réinitialiser l'accès en ligne » (in person, identity method, arrived today), built in phase 2 before `portal_enabled` | §18.5, §21 |
| S6 | Ctrl+Z undoes the wrong thing | Undo only with an empty box | D5, §7.3 |
| S7 | Phone lookups cause false arrivals; no phone search | Result panel, never a walk-in on Enter; `phoneDigits` search | §11.3, §11.5 |
| S8 | Compound names, date habits | Parts + joined forms, ST/STE, `name_tokens`; JJ/MM/AAAA and JJMMAAAA | §7.3, §11.1, §11.3 |
| S9 | Narrow duplicate guard; no flag | Wider rule (either name key, swapped day/month, phone + name or date); one-click flag, chip, admin list; « Même carte sur n dossiers » | §11.3, §11.5 |
| S10 | Mother with two children | Family toast (one Enter), « Autre enfant du même parent » (`copyContactFrom`), no helper chip under 14 | §11.2, §11.5, §12.3 |
| S11 | Infant on a parent's card; mismatch dead end | `health_number_shared_reason`, desk replacement for `PARENT_CARD_CHILD_UNDER_1` with a consistent number; « Noter l'arrivée sans la carte » | §11.3, §11.5 |
| S12 | Expired/no card still on paper | Optional card note on the arrived row, on the day board and detail; guidance text in the panel; reason cleared | §11.3 |
| S13 | Reminders to patients who did the questionnaire | Prepared = intake exists; no nudge | D25, §12.1, §13.2 |
| S14 | « Je ne peux pas venir » causes a call | `cancel_requested_at`, reason chip, one-click cancel | D22, §12.2, §14.2 |
| S15 | Locked identity, no desk action | Panel lists undone steps with controls + staff reset (max 2) | §12.3, §14.2 |
| S16 | Proposals only on the arrivals row | Also in the patient-file header (reject any time, apply when at the desk); sends not stopped (Appendix B) | §12.3, §14.2 |
| S17 | Phone hidden in the drawer | Phone visible and optional | D11, §11.5 |
| S18 | Couples sharing one e-mail | One identifier on up to 3 accounts, chooser after the code [PO] P13; refusal says « utilisez votre cellulaire » | §17, §18.2 |
| S19 | One « voir l'accueil » for everything | `SEE_RECEPTION` with `details.reason` and one sentence per reason, clinic phone; « Accès verrouillé — voir l'administration » on the row | §18.2, §20.2, §18.5 |
| S20 | Expiry format | Accepts MMAA and AAAA-MM with or without separators, echoes « expire mars 2027 », refuses implausible years; print order checked with Q6 | §11.5 |
| S21 | Name order in the drawer | « ⇄ » swap | §11.5 |
| S22 | Shared login hits the limit | Remaining time in the 429 message; limits configurable per instance; individual accounts recommended (Appendix B for "per desk") | §11.3 |
| S23 | Land on Arrivals | Last Appointments view remembered per browser | §7.1 |
| S24 | « À vérifier » inflated | Walk-ins never get `QUESTIONNAIRE_MISSING`; `CONTACT_CONFIRM_DUE` deferred | §5.1, §28 |
| S25 | Walk-in undo after the questionnaire | `walk-in/undo`: delete or cancel | §11.3 |
| S26 | Near-identical family texts | « pour {firstName} » stays [PO] P4; batching recorded with the deferred nudge | §13.2, §28 |
| P1 | Verification not bound to the account | Code shown in Mon dossier, `accountCode` required, other sessions revoked, notice to all identifiers | D27, §18.2, §18.5 |
| P2 | Takeover via reception | (a) change stamps from V8, codes only to contacts unchanged ≥ 7 days; (b) old-value notices from phase 2; (c) same-actor 24-hour rule | §11.1, §18.2, §18.5 |
| P3 | Apply without presence | `NOT_AT_DESK` unless arrived today; « Faites confirmer par le patient » | D21, §12.3 |
| P4 | 14–17 in the pre-visit | Contact and consent `HIDDEN`, `409 PREVISIT_DISABLED`, tests, P4 | §12.1, §12.2, P1C-BE-A |
| P5 | No EFVP decision for 1A/1B | Go-live preconditions per phase | §2, P15 |
| P6 | Mask reconstructs the NAM | Stored mask = last two characters (V8 SQL + `mask`) | D10, §3.1.4, §11.1 |
| P7 | One Enter attaches to the wrong candidate | No pre-highlight, 2 letters matching one candidate; desk undo `DELETE …/health-card` wired to the toast | §11.3, §11.5 |
| P8 | `OTHER` and several matches | Reception: infant reason only, under one year; `OTHER` needs `CLINICAL_WRITE`; several matches highlight nothing | §11.3, §11.5 |
| P9 | NAM stored as a name | Server rejects NAM-shaped names and clinician; scan guard (message bodies: Appendix B) | §3.1.12, §11.5 |
| P10 | Code in URL path | New endpoints under `/api/public/previsit/*` with `X-Access-Code`; `Referrer-Policy` and meta; README log rule | D17, §12.2 |
| P11 | QR replay; thread open all day | QR deferred with the 60-second rule; thread keeps the start-time cut-off | D16, §5.6, §28 |
| P12 | Session leftovers | Arrivals idle masking stops polling; app idle lock as go-live precondition | §7.6, §2, §28 |
| P13 | Stolen reception session | Soft cap 300/h + `SEARCH_LIMIT_REACHED`; capability row in §30; list access as precondition (Appendix B for timing) | §11.3, §30 |
| P14 | Unaudited reads and events | `PREVISIT_VIEWED`, `PREVISIT_IDENTITY_FAILED`, `ACCESS_LINK_ISSUED` (regenerate, walk-in), portal-access and delegations GETs, `PORTAL_SIGN_IN_FAILED`, enrol/invite, walk-in undo, `probe_hash` | §6.2, §11.4, §12.2, §18, §24 |
| P15 | Remote lock-out | No lock from failures; per-challenge attempts and send back-off; pre-visit reset endpoint | D29, §18.2, §12.3 |
| P16 | Timing oracle | Send after commit from an executor, 600 ms floor with jitter, p95 test | §18.2, §21 |
| P17 | FHIR `Patient` content | No NAM in identifier or PDF; delegate export: name only | §18.3, §24.1 |
| P18 | Representatives on unidentified accounts | `LEGAL_REPRESENTATIVE` `PENDING` until the delegate account is verified with the bound code | §24.1, §24.4 |
| P19 | 14th birthday, parent's contact | `contact_owner` (V9), notice `CONTACT_OWNER_TO_CONFIRM`; stopping links is [PO] P14 | §12.0, §12.3 |
| P20 | Desk grant phishable | Patient must have arrived today; SMS « uniquement en personne » | §24.2, §24.3 |
| P21 | Shared logins only organisational | Precondition in §16.3 | §16.3 |
| P22 | Session hash after revoke | Session bound to the current link id and an open appointment | §12.2 |
| P23 | Journal « Vous » for links | `LINK` kind « Par le lien de rendez-vous » | §18.3 |
| P24 | Consent reset on apply | As S1 | §12.3 |
| P25 | Shoulder-surfing | Age on rows, birth date only on the highlighted or expanded row (typing mask: Appendix B) | §7.2 |
| P26 | In-memory limit | Stated as × instances | §11.3, §30 |
| P27 | Identifier check before the code | Check after the code is verified | §18.2 |
| P28 | Plaintext PHI | `new_value_enc`; the others listed in §30 | §12.0, §30 |
| P29 | Static desk code | Rotates daily if Q9 is accepted | §18.4 |
| F1 | Patient file crashes on nulls | Nullable web model with fixtures (FE-0), null-safe file and list, acceptance test | §11.5, P1B-FE-C |
| F2 | Web audit, timeline, notification enums | Listed in each phase's FE-0 (1A, 1B, 1C); no new notification template any more | §7.10, §11.5, P1C-FE-0 |
| F3 | Appointment query in a file BE-A does not own | P1B-BE-0 adds the finder; BE-B owns the file afterwards | §11.7 |
| F4 | Record changes break callers | Contract packages make mechanical `null` edits at construction sites (rule in §9); `AppointmentDetailDTO` owned with `AppointmentDTO` | §9, §11.7, §15 |
| F5 | Compound names | `NameKeys.parts`, `name_tokens`, longest-token fetch, same rule in `desk-search.ts`, tests | §7.3, §11.1 |
| F6 | `@Version` conflicts | Deferred with the exclusion rule | §28 |
| F7 | `actor_role` on system rows | Only when the actor is the authenticated subject; test | §3.3, P1A-BE-0 |
| F8 | 429 header | Controller `ResponseEntity`, `details.retryAfterSeconds` | §3.4, §11.3 |
| F9 | Two 409 mechanisms | Throw for guards, result objects for counters, `ResponseEntity` for headers | §3.4 |
| F10 | Reminders after the start | Dispatcher guard in 1A | §5.6 |
| F11 | Shared test DB | Assertions on own ids, `uniqueNam()`, helpers owned by BE-0 | §9, P1A-BE-B, P1B-BE-0 |
| F12 | Proposal scoped to the appointment | Patient-scoped reason; cleanup by open appointments of the patient | §12.3 |
| F13 | Consent discarded on apply | As S1 | §12.3 |
| F14 | More messages with pre-visit | Prepared = intake exists | D25 |
| F15 | New texts with pre-visit off | Two text sets in `NotificationRenderer` | §13.2 |
| F16 | Patient-typed expiry clears the card reason | `CARD_EXPIRY_BY_PATIENT` notice, « (déclaré) » | §12.3, §14.2 |
| F17 | `CONTACT_CONFIRM_DUE` on every row | Deferred | §28 |
| F18 | Consent panel lacks channel/language | `DeskPatientDTO` carries them; dedicated `contact-consent` endpoint; P10 | §5.1, §5.5 |
| F19 | Walk-in 409 has no UI; arrival undo on walk-in | Walk-in without questionnaire + line in the form; `DELETE …/arrival` 409, `walk-in/undo` | §11.3 |
| F20 | Budget passes while over | Read the warning, report the number; eager list corrected | §7.10 |
| F21 | Model fields break fixtures | FE-0 owns model edits with fixtures; new fields optional | §9, §7.10, §11.5 |
| F22 | Pill group | `?view=`, three `routerLink` anchors with `aria-current` | §7.1 |
| F23 | Hash fallback; clinical PUT duplicates | Decrypt-compare-write fallback; clinical `409 HEALTH_NUMBER_IN_USE` | §11.3 |
| F24 | Backfill in tests | Intended, `@Order(3)`, no-op on empty DB, asserted in `LocalProfileTests` | §11.1, §11.6 |
| F25 | Step states | Identity `PASSED`, `screens` counter, row created by the first write, script text fixed | §12.1, §15 |
| F26 | `?lang` casing; SMS without phone | `?lang=FR|EN`; rejected until applied, in `PrevisitService` | §12.2 |
| F27 | D5 vs §7.3 | `Ctrl+Z` | D5 |
| F28 | Focus exceptions | Listed; focus returns to the box | §7.3, §11.5 |
| F29 | `{seen:true}` only; seen on arrived scan | Both stated | §11.5, §11.4 |
| F30 | Placeholder types | `PrevisitSummary = unknown`, `PortalSummary = unknown` in 1A | §7.10 |
| F31 | Two concurrent sessions | One device at a time, intended | §12.2 |
| F32 | Wrong code for `UNAVAILABLE` | `409 IDENTITY_UNAVAILABLE` | §3.4, §12.2 |
| F33 | Phase 1 too big | Cut into 1A (V7), 1B (V8), 1C (V9); deferrals in §28 | §2, header |

## Appendix B — rejected critique (fully or in part)

| # | What was not taken | Why |
|---|---|---|
| S4 (alternative) | Restricting walk-in selects to pairs with a questionnaire only | It keeps the dead end for every pair without one; a walk-in without a questionnaire is created instead (the feasibility critic's "creates nothing" is overridden for the same reason) |
| S9a (part) | A duplicate candidate on the same phone alone | Siblings share the parent's phone; every second child would raise a warning. The phone counts together with the same first name or birth date |
| S16 (part) | Stopping automated sends to a channel with a pending change | A proposal is unverified (link + birth date); it must not be a way to silence a surgery patient's follow-up messages, and it would recreate the silent stop of S1. The proposal is shown in two places and expires |
| S16 (part) | Applying a proposal from the patient file at any time | Conflicts with P3 (presence proof). Refusal is allowed any time; applying needs the patient at the desk today |
| S19 (part) | RECEPTION may unlock a locked portal account | Accounts are no longer locked by failed codes (P15); a lock is a deliberate administrator action, so unlocking stays `PORTAL_MANAGE`; the row says « Accès verrouillé — voir l'administration » |
| S22 (part) | A limit "per desk" | The API cannot tell workstations apart behind one login; the limits are per staff subject and configurable, the 429 says when to retry, and name search keeps working after the card limit |
| S23 (part) | Landing on Arrivals at sign-in | Owner question Q5; the remembered view gives it in one click without changing the landing page |
| S24 (part) | `CONTACT_CONFIRM_DUE` from 12 months after go-live | The notice is deferred entirely (F17), which removes the inflation without a date rule |
| S26 (part) | Batching children's links into one message now | Needs a change in the notification outbox (one message for several appointments); recorded with the deferred nudge |
| P2b (timing) | Old-value security notices from phase 1B | They need `PortalMessenger` (phase 2) and a decision on sending outside the consent gate (P12). Before phase 2 there is no account to take over; the 1C redirect risk is closed by the presence rule (P3) |
| P9 (part) | Rejecting NAM-shaped text in message bodies | A patient may legitimately write their number to the clinic; blocking it at the server would frustrate and gives no protection against a deliberate writer. The desk scan guard covers the accidental case; message bodies are listed as plaintext PHI in the EFVP inventory |
| P10 (part) | Moving the existing `GET`/`POST /api/public/q/{code}` | Existing contract used by every link already sent; the page route carries the code anyway. New endpoints use the header; operators drop those paths from access logs |
| P12 (part) | An app-wide idle lock inside 1A | It is a staff-authentication change across the shell, outside the 1A file set; made a go-live precondition, and 1A masks the Arrivals list |
| P13 (part) | `403` on `GET /api/patients` for RECEPTION before 1A | 1A adds no way to list patients; the existing page needs a paged replacement, which uses the 1B search. Precondition moved to 1B production |
| P19 (part) | Stopping automated links at the 14th birthday by default | Would silently stop follow-up messages of every teen whose owner is unknown (the null case); kept as [PO] P14 with a desk notice |
| P25 (part) | Masking the NAM in the box after the 4th character while typed | Hides typing errors in the one field where the secretary checks the number; the box is cleared on Enter and the value never persists |
| P26 (part) | Moving the staff lookup counter to the database | The database guards are the identity and code counters; the staff limit is a soft brake and is stated as per instance |
| P28 (part) | Encrypting `privacy_requests.text` and `portal_delegations.note` now | Free text read by administrators; listed in the EFVP inventory (§30) for the privacy officer to decide |
| F13 ([PO] flag) | Making the consent carry-over a privacy-officer question | The patient answered « Oui » after typing the new number in the same visit preparation, under the current notice; carrying it is not a new decision. The verbal-consent question (P10) covers the desk case |
| F19 (part) | "Walk-in with an unmapped pair creates nothing" | S4 wins: created without a questionnaire, with the explanatory line |
