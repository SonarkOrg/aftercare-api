# PRIV-A-13 — Art. 78 assessment pack for each subcontractor

| Field | Value |
|---|---|
| Source | EFVP action A-13 (`docs/compliance/README.md` vendor actions, `efvp-produit.md` §7.3, §7.5, §10); risks R-13, R-16, R-56 |
| Severity / gate | Critical / Prod |
| Status | todo |
| Type | vendor (non-code) |
| Size | M (owner time: requests to providers, filing the answers) |
| Depends on | PRIV-A-08 (hosting provider and region chosen), PRIV-A-55 (body-retention settings), PRIV-A-50 (Auth0 tenant model) |
| Batch | B3 |

## Why
LRSSS art. 78 (with the art. 45 criteria) requires, before entrusting information to someone who will handle it
outside Quebec, an assessment showing adequate protection, and the art. 77 contract must reflect its results;
transfer without it is a listed non-compliance (R-13). The README's "Twilio processes data in the United States" is
the product's statement, not the subcontractor's (EFVP §7.1, §7.5): the facts must come from each subcontractor.

## Current state
- No subcontractor is chosen except by default in code (Twilio API base URL `https://api.twilio.com`,
  `R/application.yml:101`; Auth0 issuer `R/application.yml:50`; SMTP host empty). EFVP §7.5 lists what each one
  receives and does not receive (verified in code).
- No assessment, contract, processing agreement, region statement or sub-processor list is on file.

## Change (deliverables)
1. **Template** `docs/compliance/sous-traitants/MODELE-analyse-art78.md` (FR), pre-filled by the team from EFVP §7.5:
   identification; what it receives and does not receive (copy the §7.5 row); processing and storage locations **as
   declared by the subcontractor** (attach the document, date it); its own sub-processors; retention of message bodies
   and logs (link: valid personal link inside); government-access regime of each destination country (cite the
   subcontractor's transparency report or a public source, dated; no conclusion); contractual and technical measures;
   the art. 45 factors laid out as questions (sensitivity, purpose, protection measures, legal regime of the
   destination) with the facts next to each; a final box **« Conclusion de la clinique »** left empty — the vendor
   proposes facts, the clinic concludes.
2. One filled copy per subcontractor in `docs/compliance/sous-traitants/`: hosting (database, backups, DR), SMTP
   relay, SMS provider, Auth0 (note: staff HR data, P-39.1 art. 17 rather than LRSSS art. 78 per EFVP §7.2 — the
   template has a variant line), any log or monitoring service.
3. Attachments folder per subcontractor (contract/terms version, DPA, region statement, sub-processor list) — kept
   outside the repo if they are under NDA; the analysis cites file name and date.
4. Update EFVP §7.5 and the clinic annex §4 when a subcontractor changes (EFVP §12.2 point 2-3).

## What the owner must do
- Choose providers (Quebec region by default to avoid most art. 78 work, EFVP §7.2); request **in writing** the
  region statement, DPA, sub-processor list and retention settings; switch body retention to the minimum (A-55).
- Keep the answers; sign and date each analysis as "prepared by the vendor".
- Optional: have a lawyer read the first one.

## Acceptance tests
1. Template exists; each listed subcontractor has a filled file with every section non-empty except the clinic's
   conclusion (grep for each heading; a heading followed by `TODO` fails the release checklist).
2. Each file names its attachments with a date ≤ 12 months old at go-live.
3. EFVP §7.5 "Lieu" column no longer says "déclaration à obtenir" for a chosen subcontractor.

## Files likely touched
`docs/compliance/sous-traitants/MODELE-analyse-art78.md` and one file per subcontractor (new);
`docs/compliance/efvp-produit.md` §7.5, `efvp-annexe-clinique.md` §4. **1B overlap: no.**

## Out of scope / open questions
- Whether a Canadian region outside Quebec triggers art. 78 is an open interpretation (EFVP §7.2) — the template
  treats it as triggering.
- Whether art. 77 sends must be entered in the art. 265 register: privacy officer (A-25).
- The legal conclusion of "adequate protection" belongs to the clinic, never to this pack.
