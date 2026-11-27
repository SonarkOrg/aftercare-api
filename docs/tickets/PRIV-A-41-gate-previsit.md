# PRIV-A-41 — Go-live gate for pre-visit (spec 1C) before `previsit_enabled`

| Field | Value |
|---|---|
| Source | EFVP action A-41 (`docs/compliance/README.md`, `efvp-produit.md` §10, §9.4); risks R-70, R-72, R-74 |
| Severity / gate | High / 1B (EFVP 1B = spec r3 **1C**, migration V9) |
| Status | todo |
| Type | code (gate tests + `PREVISIT` privacy gate) |
| Size | M (1-2 days, after 1C exists) |
| Depends on | Spec r3 phase 1C built; PRIV-A-21 (proxy fail-fast); PRIV-A-40 (`privacy_gates`); PRIV-A-54 (notice text shared with phase 0); privacy officer for item 6 |
| Batch | B2 (items 1-5, 7); item 6 B3 (privacy-officer decision) |

## Why
LRSSS art. 14 (notice at collection), art. 6 (consent free and informed, distinct from the notice), art. 105. The
pre-visit steps on `/q/{code}` let whoever holds the link and knows the birth date change language, channel and
consent (R-70); a step shown without validated notice text is a non-compliance (R-72); a waiting room behind one
proxy address locks itself out (R-74).

## Current state (verified in code)
- Phase 1C is not built at HEAD (`02d00e9`). Spec r3 §12 plans: `X-Previsit-Session` (D19, 30-minute session token),
  `clinic_settings.previsit_enabled` default false, `privacy_notice_version`/`_fr`/`_en`, consent writes
  `patients.notice_version`/`notice_ack_at`, per-IP limit 120/min, and "`SecurityConfig.corsConfigurationSource`: add
  `X-Access-Code` and `X-Previsit-Session`".
- Today `M/config/SecurityConfig.java:137` allows only `Authorization`, `Content-Type`.
- `RateLimitStartupCheck` only warns on missing trusted proxies (`M/config/security/RateLimitStartupCheck.java:20-29`).
- No birth-date comparison code exists yet (nothing to check for constant time).
- API journal [tickets]: 1C's `privacy_notice_*` overlaps PRIV-A-54 (phase-0 notice) — whichever ships first owns the
  columns.

## Change
Gate tests in `T/gates/PrevisitGateTests` (+ Karma specs named `*.gate.spec.ts`) and one switch:
1. `PREVISIT` privacy gate (PRIV-A-40 table; re-create the CHECK in 1C's or the next migration): `PUT
   /api/settings/previsit` with `previsitEnabled: true` answers `409 PRIVACY_GATE_CLOSED`, message `The privacy
   officer has not recorded the decisions for this feature`, while the gate is off. Turning the gate on needs a
   `decisionRef` (the clinic's EFVP covering the SMS and e-mail providers, spec §2 row 1C).
2. The 1C identity step compares the birth date with one helper, `PrevisitIdentity.birthDateMatches(LocalDate stored,
   String given)`: parse strictly to `LocalDate` (invalid → false after the same work), compare
   `MessageDigest.isEqual` of the two ISO-8601 byte arrays (always 10 bytes); a null stored date compares against a
   fixed dummy so timing does not reveal "no birth date on file".

## Acceptance tests (each automated)
1. **Trusted proxies** — PRIV-A-21's `RateLimitStartupCheckTests` green (deployed + empty → startup refused).
2. **CORS** — MockMvc preflight `OPTIONS /api/public/previsit` with `Origin: http://localhost:4200` and
   `Access-Control-Request-Headers: x-previsit-session,x-access-code` → 200 and both names in
   `Access-Control-Allow-Headers`; with `x-zz-other` → 403 (not allowed).
3. **Constant time** — unit: `birthDateMatches` true/false cases, null stored date, malformed input; a
   `T/support/SourceScanTests` rule: the 1C identity service calls `PrevisitIdentity.birthDateMatches` and contains no
   `getDateOfBirth().equals(` / `isEqual(` on dates; HTTP timing check (tagged `timing`, 200 calls each): p95 of a wrong
   date minus p95 of a right date < 20 ms.
4. **Notice hidden until text and version exist** — with `previsit_enabled = true`: `privacy_notice_version` null →
   `GET /api/public/q/{code}` → `previsit.steps` contains neither `NOTICE` nor `CONSENT`; version + fr only → still
   hidden for an EN link; version + fr + en → both steps present.
5. **Consent separate from the notice** — Karma: the notice acknowledgement and the consent are separate screens; the
   consent radio group has no preselected value and both answers have the same size and style; acknowledging the
   notice sends no consent field (request body asserted); the consent request carries the notice version.
6. **Notice to the patient when consent is withdrawn through a link** — blocked on the privacy officer (sending outside
   the consent gate, spec P12). Safe default for the build: **no automatic message**; the withdrawal is audited
   (`CONTACT_PREFERENCES_UPDATED`, link actor) and the Arrivals row shows a notice « Consentement retiré par le lien »
   / "Consent withdrawn through the link" (check 1C's desk chips; add it if absent). Test: withdrawal via link → no
   outbox row, audit row present, chip present.
7. **Gate switch** — gate off: `PUT /api/settings/previsit` `previsitEnabled: true` → 409 `PRIVACY_GATE_CLOSED`; gate on
   with reference → 200; one `PRIVACY_GATE_CHANGED` row.

## Files likely touched
`T/gates/PrevisitGateTests.java` (new), `T/support/SourceScanTests.java`, 1C identity service (create
`M/Services/PrevisitIdentity.java`), `M/Services/PrivacyGates.java` (gate value), `M/config/SecurityConfig.java`
(CORS, owned by 1C), settings controller for previsit (1C), migration (CHECK), web 1C pre-visit components (`*.gate.spec.ts`).
**1B overlap: no** (all files are 1C's; build with or right after 1C).

## Out of scope / open questions
- **Privacy officer**: item 6 (message to the patient, which channel, outside the consent gate?); notice and consent
  wording (annex §6); P4 (14-17 get no contact/consent steps, spec r3).
- The notice text store is shared with PRIV-A-54; do not create two.
