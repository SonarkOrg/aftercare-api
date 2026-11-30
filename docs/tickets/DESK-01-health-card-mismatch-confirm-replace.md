# DESK-01 — Card does not match the file: ask "are you sure?" and allow replacing

| Field | Value |
|---|---|
| Source | Owner decision 2026-11-30 ("it should ask are you sure and say it doesn't seem to match, but we can still enforce"); 1B review finding (HEALTH_NUMBER_MISMATCH) |
| Severity / gate | Medium / 1A(EFVP) desk |
| Status | implemented, awaiting lead verification (wave 3a) |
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

## Wave 3a build notes

### What was built
- Backend: `PUT /api/patients/{id}/health-card` accepts `confirmReplace` (5th component of `HealthCardRequest`). A differing number without it still answers 409 HEALTH_NUMBER_MISMATCH, audited in the controller. With it, the number is replaced after the `guard.holders` check (409 HEALTH_NUMBER_IN_USE if another file holds it) and one HEALTH_NUMBER_SET audit row is written with detail `replaced; source=desk; confirmed` (new constant `CONFIRMED_REPLACE_DETAIL`). Neither the response nor the audit detail holds a NAM or hash. The desk undo is also refused (409 invalid-state) after a confirmed replace.
- Web: the card banner (`front-desk/card-banner`) shows the mismatch question in warning tone (glyph ●) with Replace and Cancel buttons. Replace sends one PUT with `confirmReplace:true`. Enter never replaces and sends no health-card call. Escape and Cancel clear the banner and return focus to the box. The IN_USE, 429 and NAM_COLLECTION_OFF follow-ups are handled. The page state is now `{ row, patient }`. fr and en keys `fd.card.mismatch`, `fd.card.replace`, `fd.card.cancel` and `error.code.HEALTH_NUMBER_MISMATCH` were updated.
- Tests and checks: backend 1442 run, 0 failures, 0 errors, 5 skipped (HealthCardReplaceTests 6/0/0, HealthCardTests 13/0/0, PrivacyGateTests 8/0/0). Web Karma 1465 of 1465 SUCCESS. Initial bundle 648.45 kB (budget 650). `i18n:check` 0 findings. Acceptance 1-6 pass. Acceptance 7 (live run) was not re-checked by the verifier; the builder's Playwright artifacts are in /var/tmp/w3b/pw/ and the verifier opened mob-2-question.png.

### Cut from scope
- Offering `sharedCardReason` together with `confirmReplace`: the neutral default is HEALTH_NUMBER_IN_USE with no override. Whether a replace may carry a reason is a product/privacy question, not decided here.
- A desk-visible "who replaced the number and when" line on the patient file, or a clinician notification after a desk replacement: not in the ticket. The HEALTH_NUMBER_SET audit row is the only trace, and the old number is not kept by design.
- Keeping or removing the third mismatch action "Noter l'arrivée sans la carte (Enter)": kept as is, because an existing spec depends on it. The owner can drop it later.
- A server-side check that `confirmReplace` is only used with a number that fits the birth date: unchanged behaviour (CARD_BIRTH_DATE_MISMATCH stays a warning), no new rule invented.

### Deviations from the ticket
- The banner markup is in `front-desk/card-banner/card-banner.component.(html|ts)`, not `arrivals.component`, which only wires its outputs.
- The mismatch case keeps a third action (Note arrival without card); Enter never replaces. The ticket's "Annuler" is Escape/dropPending.
- The banner tone and glyph changed from error ▲ to warning ●.
- The ticket's line references were off. The mismatch branch is `HealthCardService` lines 110-120, and the existing infant parent-card replace uses `REPLACED_DETAIL`, so the new detail string needed its own constant.
- The holders check was added to the confirmed branch, because the mismatch branch only called it for infants.
- Undo is blocked after a confirmed replace (not mentioned in the ticket), otherwise replace plus undo would clear the file's number.
- `HealthCardRequest` is built positionally in `HealthCardTests`, so one call site got a trailing null.
- The replace needs the patient, so the page's `mismatch` state became `{ row, patient }`. The Replace button sends nothing if `pendingCard` has vanished (2-minute TTL or dropPending).
- Both `fd.card.mismatch` and `error.code.HEALTH_NUMBER_MISMATCH` were edited, since they are separate keys.
- Acceptance 4 needed no code change (`NAM_COLLECTION_OFF` is already enforced in `putCard`); a test was added.
- The ticket's live step 7 cannot reach the question as worded: the card lookup skips files that already hold a number. Reword it as: load the page, scan an unused number, store a different number on the file through the API, then type the name and press Enter.
- Replace uses the app-wide `btn--primary` style, not `var(--accent-grad)`. The lead decides.

### Open questions
- Privacy officer: is a RECEPTION replacement of a clinician-entered number acceptable, and should it need a second person or a reason, as A-45 does? Built as the owner decided (allowed). The old number is destroyed and the audit row carries no old or new value.
- The existing test `HealthCardTests.receptionCanNeverRevealOrReplaceAClinicalNumber` covers only the clinical endpoints and the undo. Its name now contradicts the desk replace and should be revisited.
- Should the third mismatch action be dropped?
- At 390 px the Cancel and Note-without buttons are below the fold (all three buttons measure 44 px high). Not fixed.
- The focus after a replace with no arrival row is not asserted by any spec.
