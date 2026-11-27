# PRIV-A-51 — Do not load the message thread when the patient page opens; count unread with a count-only call

| Field | Value |
|---|---|
| Source | EFVP action A-51 (`docs/compliance/README.md`, `efvp-produit.md` §10, §8.2, FX-10); risks R-03, R-29 |
| Severity / gate | Medium / Prod |
| Status | implemented and lead-verified 2026-11-27 (review fixes applied, full gate green), awaiting commit |
| Type | code |
| Size | S (< ½ day) API + S web; M with the tests |
| Depends on | none (PRIV-A-44 later scopes the count to the link's context; build the endpoint so that change is one repository call) |
| Batch | B1 |

## Why
LRSSS art. 105 (security proportionate to sensitivity). Mail security gateways and chat preview bots open the links
they see, often running JavaScript; because the page fetches the thread on load only to show an unread badge, every such
scanner — a third party absent from the subcontractor list and the art. 78 analysis — receives up to 50 clinical messages
(FX-10, R-29).

## Current state (verified in code)
- `W/app/components/patient-questionnaire/patient-questionnaire.component.ts:89-102` `load()`: after the questionnaire
  session loads, `this.messages.thread(this.code).subscribe(...)` (`:101`) fetches the thread (default `limit=50`) only to
  set `unread`.
- The thread itself is shown by `app-patient-messages`, created only when the Messages tab is selected
  (`patient-questionnaire.component.html:50-51`, `*ngIf="tabsVisible && tab === 'messages'"`); it polls every 30 s while
  visible (`patient-messages.component.ts:65-69`). `?tab=messages` in the URL selects the tab on load
  (`patient-questionnaire.component.ts:73-75`); no notification template currently adds it.
- API: `GET /api/public/q/{code}/messages` (`M/controller/PublicMessageController.java:23-27`) →
  `PublicMessageService.thread` (`M/Services/PublicMessageService.java:56-64`), which returns items **and**
  `unreadCount` (`messages.countUnreadByPatient`, `M/Repositories/PatientMessageRepository.java:22-23`). No count-only
  endpoint exists.
- `/api/public/**` is outside the staff JWT chain and rate-limited per IP and per code
  (`M/config/security/PublicRateLimitFilter.java:46-72`), so a new path under `/api/public/q/{code}/` inherits the limits
  with no `AccessPolicy` row (public routes are not in `AccessPolicy.RULES`).

## Change
1. **API**: `GET /api/public/q/{code}/messages/unread-count` → `200 { "unreadCount": 3 }`, `Cache-Control: no-store`.
   Resolves the link with `AccessLinkService.usableThreadLink(code)` (same 404 body for every unusable case); returns
   **only** the integer (no clinic name, no items, no `hasMore`). Repository: the existing `countUnreadByPatient`
   (PRIV-A-44 swaps it for the context-scoped count). Not audited per call (no content; PRIV-A-02 audits thread reads).
   The public filter's `CODE_PREFIX` logic already keys the per-code bucket from the path segment (`:74-81`); add a test
   that it does.
2. **Web**
   - `PublicMessageService.unreadCount(code): Observable<{ unreadCount: number }>`.
   - `patient-questionnaire.component.ts` `load()`: replace the `thread(...)` call with `unreadCount(...)`; when the
     initial tab is `messages`, call nothing (the messages component loads the thread on user-visible display).
   - A deep link `?tab=messages` no longer auto-opens the thread for a page that is not visible: when
     `document.visibilityState !== 'visible'` at init, start on the questionnaire tab and switch to messages on the first
     `visibilitychange` to visible (scanners render hidden; a person sees the tab they were sent to).
   - No new strings.

## Acceptance tests
1. JUnit `PublicMessageControllerTests`: `GET …/messages/unread-count` with a seeded usable link → 200, body has exactly
   one key `unreadCount` (assert the raw JSON), header `Cache-Control: no-store`.
2. Same call with a malformed, unknown, revoked or expired code → 404 with a body byte-identical to the thread endpoint's
   404.
3. Rate limit: 31 calls in a minute with one code → the 31st is 429 (`per-code` bucket from `R/application.yml`
   `per-code: { capacity: 30 }`).
4. The count equals the staff messages with `readByPatientAt IS NULL` for that patient (after A-44: for that link's
   context).
5. Karma (`patient-questionnaire.component.spec.ts`): on load with tab questionnaire, `HttpTestingController` sees
   `GET …/messages/unread-count` and **no** `GET …/messages`; the badge shows the count; selecting the Messages tab issues
   the first `GET …/messages`.
6. Karma: with `?tab=messages` and `visibilityState` mocked to `hidden`, no `GET …/messages` until a `visibilitychange`
   to `visible` is dispatched.
7. Karma: an error on the count call leaves the tab visible with no badge (current behaviour kept).

## Files likely touched
`M/controller/PublicMessageController.java`, `M/Services/PublicMessageService.java`, new
`M/Models/Dto/PublicUnreadCountDTO.java` (or reuse a one-field record), `T/controller/PublicMessageControllerTests.java`,
`T/config/PublicRateLimitTests.java`; `W/app/Services/PublicMessage.service.ts` + spec,
`W/app/components/patient-questionnaire/patient-questionnaire.component.ts` + spec, `W/app/models/message.model.ts`.

Overlap with 1B (§11.7): **no** (none of these files is in a 1B package). Coordinate with PRIV-A-22 and PRIV-A-44, which
also edit `PublicMessageService.java`.

## Out of scope / open questions
- What the thread contains (scope by link): PRIV-A-44.
- An interstitial « Ouvrir mes messages » button before any patient content at all (questionnaire included): not in this
  action; the art. 14 notice step of A-54 will sit before the questionnaire anyway.
