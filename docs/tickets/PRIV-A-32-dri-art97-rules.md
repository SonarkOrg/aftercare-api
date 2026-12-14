# PRIV-A-32 — Find the DRI particular rules (art. 97) that apply to Annex II clinics

| Field | Value |
|---|---|
| Source | EFVP action A-32 (`docs/compliance/README.md` vendor actions, `efvp-produit.md` §5.1 "Règles particulières", §10) |
| Severity / gate | Medium / Prod |
| Status | done (research, 2026-12-14; lead re-opened the certification rule PDF and confirmed the LPCRS scope clause). Owner: send docs/compliance/correspondance/dri-question.md and file the reply. |
| Type | vendor (non-code: research) |
| Size | S/M (research; owner sends a query if the sources stay unclear) |
| Depends on | none; feeds PRIV-A-14 (art. 77 2° b refers to the art. 97 rules) and the clinic's r.2 art. 17 evaluation |
| Batch | B2 (an agent can do the research); a written query, if needed, is B3 |

## Why
LRSSS art. 97 lets the network's chief information officer (*dirigeant réseau de l'information*, DRI) set
particular rules that bind *organismes*, including Annex II private clinics, with or without certification; art. 77
2° b requires the contract's protection measures to comply with them; r.2 art. 16-17 evaluates products against them
every two years. EFVP §5.1: the rules currently applicable to Annex II clinics **have not been identified**.

## Current state
- Not researched. The 2013 particular rule on certification (kept by art. 263) is known (EFVP §7.6); others are not.
- Useful fetch notes in the API journal: legisquebec and cdn-contenu.quebec.ca PDFs work with curl + browser UA;
  quebec.ca `/sante/...` pages work in WebFetch; the TGV criteria grid is at cdn-contenu.quebec.ca.

## Change (deliverables)
1. `docs/research/dri-art97-rules.md` (EN, with the research doc's three tiers: verified from a primary source /
   likely but unverified / do not assume): list every published DRI particular rule (title, date, legal basis, who it
   binds — Annex II or not, with the quoted sentence), the requirement summary, and a mapping to product controls
   (existing, ticketed A-xx, or missing).
2. If no primary source settles whether a rule binds Annex II clinics: a ready-to-send FR query in
   `docs/compliance/correspondance/dri-question.md` (to the MSSS / Santé Québec contact found during research), no
   legal position taken.
3. EFVP §5.1 row updated with the result (and §12.2 point 11 if a rule applies).

## What the owner must do
- Only if item 2 is needed: send the query and file the reply.

## Acceptance tests
1. The research file exists; every rule entry has a source URL, an access date and a tier label.
2. Each rule marked "applies" maps to a control or an A-xx ticket id; none is left "unknown" without a query in item 2.
3. EFVP §5.1 no longer says "n'ont pas été identifiées" (or links the pending query).

## Files likely touched
`docs/research/dri-art97-rules.md` (new), `docs/compliance/correspondance/dri-question.md` (new, if needed),
`docs/compliance/efvp-produit.md` §5.1. **1B overlap: no.**

## Out of scope / open questions
- Whether a rule binds the clinic is a legal reading: the file reports what the texts say; the privacy officer (or a
  lawyer) concludes.
