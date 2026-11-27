# PRIV-A-43 — Go-live gate for sharing and representatives (spec phase 3) before `delegation_enabled`

| Field | Value |
|---|---|
| Source | EFVP action A-43 (`docs/compliance/README.md`, `efvp-produit.md` §10, §9.6, annexe D); risks R-90 to R-96 |
| Severity / gate | Critical / 3 |
| Status | todo |
| Type | code (gate tests + `DELEGATION` gate) |
| Size | S/M (after phase 3 exists) |
| Depends on | Spec r3 phase 3 built (V11); PRIV-A-42 passed; PRIV-A-40 (`privacy_gates`); privacy officer §22.2 decisions |
| Batch | B3 |

## Why
LRSSS art. 21 (no personal access under 14), art. 23 (parent or tutor of an under-14), art. 24 (14-17: parent only
after consulting the minor; some information excluded), art. 26 (tutor/mandatary), art. 6 al. 4 (a 14+ minor
consents alone). A parent who keeps access after the 14th birthday can see confidential care (contraception, mental
health) — R-91; a forged representation or a coerced grant exposes the whole file (R-90, R-92).

## Current state (verified in code)
- Phase 3 is not built at HEAD (`02d00e9`). Spec r3 §22.1: nightly job ends `PARENT_UNDER_14` at the 14th birthday;
  §22.2 lists 9 privacy-officer decisions; `delegation_minor_enabled` default off.
- Test clock pattern exists (`MutableClock`, journal p1a: business-day boundaries use 04:00Z / 05:00Z across DST).
- Dates of birth are `LocalDate` in `patients.date_of_birth`; the business zone is `aftercare.timezone:
  America/Toronto` (`R/application.yml:82`).

## Change
1. `DELEGATION` gate (PRIV-A-40 table, CHECK re-created in V11 or next): turning it on needs 9 references, one per
   §22.2 item (`{ "decisions": { "22.2-1": "…", … "22.2-9": "…" } }`); `delegation_enabled = true` → `409
   PRIVACY_GATE_CLOSED` while off.
2. One age helper `PortalRules.reachedAge(LocalDate dob, int years, Instant now, ZoneId zone)` used by **both** the
   request-time check (every delegate request re-evaluates `PARENT_UNDER_14` before returning data) and the nightly
   job. The birthday instant is local midnight in America/Toronto. 29 February births reach the age on 28 February in
   non-leap years (earlier end = more protective for the minor; to confirm, see open questions).

## Acceptance tests (each automated)
1. **§22.2 recorded** — 8 of 9 references → 400 naming the missing key; 9 → 200; `delegation_enabled` before → 409,
   after → 200.
2. **Request time, before the job** — child born 2012-11-28, `PARENT_UNDER_14` grant active, job **not** run: clock
   2026-11-28T04:59:59Z (23:59:59 Toronto, EST) → delegate read 200; 2026-11-28T05:00:00Z → 404 (same body as a
   foreign patient), audit row `reason=age-14`.
3. **Job** — run at 2026-11-28T08:00Z → grant ended with reason `AGE_14`, `ended_at` set, audit row; a second run
   changes nothing.
4. **DST** — child born 2012-03-08 (DST starts 2026-03-08): access ends at 2026-03-08T05:00:00Z (local midnight EST).
5. **Leap day** — child born 2012-02-29: access ends at 2026-02-28T05:00:00Z.
6. **No grant for a 14+** — creating `PARENT_UNDER_14` for a patient aged 14 → 409; DOB null → 400.
7. **Other bases untouched** — `ART_24_OPINION` and `TUTOR` grants survive the job and the request-time check.
8. **Minor delegation off** — a 14-17 patient trying to grant (`PATIENT_GRANTED`) while `delegation_minor_enabled =
   false` → 409; a 14-17 patient never appears as a delegate candidate.
9. `gate-check.sh delegation` (PRIV-A-42 script) runs these classes and the portal gate first.

## Files likely touched
Phase 3 files (`M/Services/portal/PortalRules`, delegation service and job), `M/Services/PrivacyGates.java`, migration
CHECK, `T/gates/DelegationGateTests.java`, `scripts/gate-check.sh`.
**1B overlap: no.**

## Out of scope / open questions
- **Privacy officer** (spec §22.2): 14-17 granting; art. 24 opinion recording; evidence of representation; keeping a
  minor's confidential care out of a parent's view; desk-assisted grant as consent record; journal for tutors;
  deceased regime; note release; invitation wording.
- **Privacy officer / lawyer**: the 29 February rule (default here: 28 February) and whether the end instant is local
  midnight.
