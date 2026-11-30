# DESK-01 — Card does not match the file: ask "are you sure?" and allow replacing

| Field | Value |
|---|---|
| Source | Owner decision 2026-11-30 ("it should ask are you sure and say it doesn't seem to match, but we can still enforce"); 1B review finding (HEALTH_NUMBER_MISMATCH) |
| Severity / gate | Medium / 1A(EFVP) desk |
| Status | todo |
| Type | code |
| Size | S-M |
| Depends on | A-40 gates (already done), 1B desk code |
| Batch | Wave 3a (first) |

## Why
Today a desk card read on a file that already holds a different number is a dead end: 409 and « demandez au
personnel clinique ». That adds a step for the secretary (owner rule: never add work at the desk). The owner
decided: warn that it does not seem to match, ask for confirmation, and let the secretary replace the number.

## Current state (verified in code)
- `Services/HealthCardService.java:104-118`: when the file has a number and the submitted one differs, it throws
  409 `HEALTH_NUMBER_MISMATCH` (except the under-1 parent-card case, which replaces and audits `REPLACED_DETAIL`).
- `Services/DeskProbes.java:80`: the 409 is audited (PATIENT_SEARCHED) and rate-limited in the controller.
- Web `front-desk/arrivals/arrivals.component.ts:855`: shows banner kind `mismatch` with `fd.card.mismatch`
  (« Ce dossier contient déjà un autre numéro. Vérifiez le patient ou demandez au personnel clinique. »).

## Change
1. API: the `PUT /api/patients/{id}/health-card` request gains optional `Boolean confirmReplace`.
   - absent/false: unchanged (409 HEALTH_NUMBER_MISMATCH, audited, limiter token spent).
   - true and the numbers differ: replace the stored number (same `storeNumber` path, source desk), provided the
     new number is not on another file (the existing HEALTH_NUMBER_IN_USE / sharedCardReason rules still apply,
     checked BEFORE replacing). Audit `HEALTH_NUMBER_SET` with detail `replaced; source=desk; confirmed`
     (no number, no mask, no hash in the detail). The limiter token is still spent. Gate `NAM_COLLECTION` and
     permission `HEALTH_CARD_CAPTURE` unchanged. No new endpoint, no AccessPolicy change, no migration.
   - true and the numbers are the same: behaves as today (check=same).
2. Web (Arrivals): the mismatch banner becomes a question, fr « Ce numéro ne semble pas correspondre à celui du
   dossier. Êtes-vous sûr(e) qu'il s'agit du bon patient ? » / en "This number doesn't seem to match the one on
   file. Are you sure this is the right patient?", with two buttons « Remplacer le numéro » / "Replace the number"
   and « Annuler » / "Cancel". Status is glyph + word (warning ●), no colour-only cue, no left border.
   - INVARIANT: Enter never confirms the replacement (a scanner sends Enter). Only a click, or Tab to the button
     then Space, confirms. Focus stays in `#arrival-box`; Escape = cancel. After success: the usual
     « carte ajoutée » toast and the row stays highlighted.
   - The NAM is never rendered in the banner, the URL or a log.
3. `error.code.HEALTH_NUMBER_MISMATCH` (core) gets the same softer wording for other callers.

## Acceptance tests
1. JUnit: PUT without confirmReplace on a file with another number → 409 HEALTH_NUMBER_MISMATCH, stored number
   unchanged (blind-index hash unchanged), one PATIENT_SEARCHED audit row.
2. JUnit: same with `confirmReplace:true` → 200, hash now equals the new number's hash, one HEALTH_NUMBER_SET row
   whose detail is exactly `replaced; source=desk; confirmed`; the detail and the response contain no NAM.
3. JUnit: `confirmReplace:true` with a number held by ANOTHER file and no sharedCardReason → 409
   HEALTH_NUMBER_IN_USE and the stored number is unchanged.
4. JUnit: with privacy gate NAM_COLLECTION enforced-off → 409 NAM_COLLECTION_OFF even with confirmReplace.
5. Karma: mismatch banner shows the question and both buttons; pressing Enter in the box does NOT send a second
   PUT; clicking « Remplacer le numéro » sends PUT with `confirmReplace:true`; Escape/Annuler clears the banner.
6. Karma/i18n: both languages present, `npm run i18n:check` 0 findings.
7. Live (Playwright, RECEPTION): type Marie's file, attach Jean-shaped unused test number → question appears →
   click replace → toast; `audit_events` has the row; no NAM in any URL or in the API log.

## Files likely touched
`M Services/HealthCardService.java`, the health-card request record, `T controller/HealthCardTests.java` (or a new
`HealthCardReplaceTests`), `W front-desk/arrivals/arrivals.component.(ts|html)`, `W front-desk.css` (tokens only),
`W i18n/dict/front-desk.(fr|en).ts`, `core.(fr|en).ts`, `W arrivals-1b.component.spec.ts`.

## Out of scope / open questions
- The old number is overwritten, not kept (never store a second NAM). Privacy officer: is a desk replacement
  acceptable without a clinician? (flag; owner said yes for now.)
- No change to the clinical `PUT …/health-number`.
