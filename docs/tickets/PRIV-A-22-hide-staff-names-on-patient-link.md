# PRIV-A-22 — Show a role label instead of the staff member's name on the patient link, and fix two false comments

| Field | Value |
|---|---|
| Source | EFVP action A-22 (`docs/compliance/README.md`, `efvp-produit.md` §10 and appendix A); risk R-22 |
| Severity / gate | Low / 1B |
| Status | implemented and lead-verified 2026-11-27 (review fixes applied, full gate green), awaiting commit |
| Type | code |
| Size | S (< ½ day) |
| Depends on | none (the web already falls back to a role label) |
| Batch | B1 |

## Why
Staff names are personal information of the staff (P-39.1 for the clinic employer) and, read through a forwarded or
scanned link, they tell a third party which professional follows the patient (e.g. a named psychologist or surgeon).
The class comment promises the opposite ("Exposes no names"), and `AccessLinkService` claims codes are "never stored"
while `code_enc` stores them reversibly: wrong comments mislead reviewers and the EFVP evidence.

## Current state (verified in code)
- `M/Services/PublicMessageService.java:23-24` class comment: "Patient side of messaging, authenticated only by the
  access code. Exposes no names, subs or link ids."
- `PublicMessageService.toDto` (`:105-109`) returns `m.getStaffName()` for every staff message, in
  `PublicMessageDTO.senderName` (`M/Models/Dto/PublicMessageDTO.java`, field `senderName`, not `staffName`).
- `M/Services/AccessLinkService.java:28-31` class comment: "The plaintext code is returned once and never stored or
  logged; only its SHA-256 hex is persisted." — but `save` stores `codeEnc` (`:262-271`, AES-GCM, AAD `access-link:{patientId}`,
  `:253-256`) and `currentCodeFor*` decrypts it for the notification renderer (`:205-217`).
- Web: `W/app/components/patient-questionnaire/patient-messages/patient-messages.component.ts:61-63`
  `who(m)` → `m.senderName ?? this.t.careTeam`; `careTeam` = « Équipe de soins » / "Care team"
  (`patient-messages.i18n.ts:15`, `:34`). So a null `senderName` already renders the role label.

## Change
1. `PublicMessageService.toDto`: `senderName` is always `null` (keep the field so the web contract does not change).
   Default per the README; a clinic setting to show names is **not** built until the privacy officer asks for it.
2. Class comment of `PublicMessageService`: "Patient side of messaging, authenticated only by the access code. Returns no
   staff names, subjects or link ids; staff messages are labelled by the web as « Équipe de soins »."
3. Class comment of `AccessLinkService`: "Issues and resolves patient access codes. The code is looked up by its SHA-256
   hex and also stored AES-GCM-encrypted (`code_enc`, AAD `access-link:{patientId}`) so that notifications can carry a
   working link; only the notification renderer may decrypt it. Codes, hashes and public request paths must never be
   logged or returned to a caller without `CLINICAL_READ` (A-44)."
4. EFVP evidence: update `docs/compliance/efvp-produit.md` appendix A rows that cite these two comments (change-control
   §12, lead edits).

No UI string change (the existing `careTeam` key is used).

## Acceptance tests
1. JUnit `PublicMessageControllerTests`: a staff message sent by « Dev Nurse » → the public thread JSON has
   `"senderName":null` for it and the raw body does not contain `Dev Nurse` or the staff `sub`.
2. JUnit: a patient message still has `senderName: null` and `sender: "PATIENT"` (unchanged).
3. Karma (existing `patient-messages` spec, add a case): a staff message with `senderName: null` shows « Équipe de soins »
   in fr and "Care team" in en.
4. `git grep -n "never stored" HEAD -- src/main` returns nothing after the change.

## Files likely touched
`M/Services/PublicMessageService.java`, `M/Services/AccessLinkService.java` (comment only),
`T/controller/PublicMessageControllerTests.java`, `W/app/components/patient-questionnaire/patient-messages/*.spec.ts`,
`docs/compliance/efvp-produit.md` (appendix A, lead).

Overlap with 1B (§11.7): **no** (neither file is in a 1B package; `PublicMessageService` was swapped by the 1A lead to
`usableThreadLink` and is in nobody's ownership list — coordinate only with PRIV-A-44, which also edits it).

## Out of scope / open questions
- [PO] Whether a clinic may opt in to showing the staff member's name (or their profession) to the patient. Default:
  role label only.
- What the link opens: PRIV-A-44.
