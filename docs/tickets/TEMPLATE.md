# PRIV-A-xx — <short imperative title>

| Field | Value |
|---|---|
| Source | EFVP action A-xx (`docs/compliance/README.md`, `efvp-produit.md` §10); risks R-xx |
| Severity / gate | Critical · High · Medium · Low / Prod · 1B · 2 · 3 |
| Status | todo · in-progress · done (commit sha) · blocked (by what) |
| Type | code · config · ops-doc · vendor (non-code) |
| Size | S (< ½ day) · M (1-2 days) · L (> 2 days) |
| Depends on | other tickets, owner/privacy-officer decisions |
| Batch | suggested implementation batch (see README) |

## Why
Law article(s) and the concrete harm, in two to four sentences.

## Current state (verified in code)
What the code does today, with `file:line` references read at the committed HEAD.

## Change
Exact behaviour to build: endpoints, migration (next free V-number at build time), DTO fields, settings, UI text
(fr-CA + en-CA). Decisions already made by the lead (journal) are stated, not re-opened.

## Acceptance tests
Numbered, each one automatable (JUnit / Karma / Playwright / psql / log grep). Include the negative cases.

## Files likely touched
`M/…`, `R/…`, `T/…`, `W/…` — and any overlap with phase 1B files (§11.7 ownership).

## Out of scope / open questions
What this ticket does not do; questions for the owner or privacy officer (flag, don't decide).
