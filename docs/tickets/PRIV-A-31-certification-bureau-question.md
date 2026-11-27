# PRIV-A-31 — Ask the Bureau de certification in writing whether certification applies

| Field | Value |
|---|---|
| Source | EFVP action A-31 (`docs/compliance/README.md` vendor actions, `efvp-produit.md` §7.6, §10) |
| Severity / gate | Medium / Prod |
| Status | todo |
| Type | vendor (non-code) |
| Size | S (< ½ day of drafting; waiting time is the Bureau's) |
| Depends on | none |
| Batch | B3 (owner sends it) |

## Why
EFVP §7.6: no art. 92 regulation exists, the 2013 particular rule (kept by art. 263) binds a private physician's
office only for assets linked to the former LPCRS (DSQ), and the product has no DSQ link — so certification looks
**not required, not confirmed**. The quebec.ca criterion "deployed in more than one establishment" is ambiguous for
private clinics. A written answer removes the doubt; and if certification is ever done, an EFVP made in that process
would replace each clinic's (art. 106 al. 4).

## Current state
- No correspondence on file. Contact named in the EFVP and the API journal: `certification@sante.quebec`
  (re-check the address on quebec.ca before sending).

## Change (deliverables)
1. `docs/compliance/correspondance/bureau-certification-question.md` (FR, ready to send): one-paragraph product
   description (stand-alone tool for private clinics, LRSSS Annex II; no DSQ/RAMQ link, no shared information asset;
   one instance per clinic, A-50; data in Quebec by default); three questions: (1) Is certification of this product
   required, under which text? (2) Does "déployé dans plus d'un établissement" cover several independent private
   clinics? (3) If optional: process, criteria version (the TGV grid), fees, timeline, and whether an EFVP made in the
   process would serve the clinics under art. 106 al. 4. No legal position is taken in the letter.
2. The reply filed next to it (date, sender, full text), then EFVP §7.6 updated (§12.4 version log).

## What the owner must do
- Send from the company's address, under their own name; record the sending date; follow up after 30 days.

## Acceptance tests
1. The question file exists; the letter contains no patient or clinic data and no product secret.
2. After the reply: EFVP §7.6 states the answer with its date; the README "Open legal points" bullet is updated.

## Files likely touched
`docs/compliance/correspondance/*` (new), `docs/compliance/efvp-produit.md` §7.6, `docs/compliance/README.md`.
**1B overlap: no.**

## Out of scope / open questions
- Paying for certification: not budgeted until the answer (API journal [grants]).
