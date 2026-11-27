# PRIV-A-14 — Art. 77 contract annex, confidentiality undertakings and their register

| Field | Value |
|---|---|
| Source | EFVP action A-14 (`docs/compliance/README.md` vendor actions, `efvp-produit.md` §7.4, §10); risks R-13, R-14, R-44 |
| Severity / gate | Critical / Prod |
| Status | todo |
| Type | vendor (non-code) |
| Size | M (drafting from the quoted text; lawyer review is the owner's) |
| Depends on | PRIV-A-13 (subcontractor list), PRIV-A-12 (export on request and destruction attestation), PRIV-A-28 (no-dev/no-AI rule), PRIV-A-30 (breach-notice procedure) |
| Batch | B3 |

## Why
LRSSS art. 77 al. 2: the contract with a non-organisme must contain the listed clauses **"sous peine de nullité"**; no
contract is a listed non-compliance (R-14). Breaching a condition of the agreement is an offence (art. 159 par. 5,
art. 160 par. 5). The vendor must also send each person's confidentiality undertaking **before any communication**
(3° a) and pass on its subcontractors' notices.

## Current state
- No contract, annex, undertaking form or register exists. EFVP §7.4 already quotes 1°, 2° a-c, 3° a-f and the last
  paragraph verbatim (text à jour au 15 octobre 2026).
- Today one person (the founder) would have access; no undertaking has been sent (no clinic yet).

## Change (deliverables, FR)
1. `docs/compliance/contrat/annexe-art77.md`: the clauses **quoted word for word** from EFVP §7.4 (1°, 2° a-c,
   3° a-f, last paragraph), each followed by "how the vendor meets it" pointing to product facts (A-12 export at any
   time for 3° e, destruction attestation for 3° f, breach notice path for 3° c, audit right for 3° d, authorised
   products list for 3° b); the subcontractor list (from A-13); the clause that clinic data is never used for
   development, tests, demos or in any third-party or AI tool (A-28); access only through the bastion (A-28).
2. `docs/compliance/contrat/engagement-confidentialite.md`: the individual undertaking form (name, role, scope, date,
   signature), to be signed by every person who may access the information, including subcontractors' staff where
   they pass it through the vendor (last paragraph).
3. `docs/compliance/contrat/registre-engagements.md`: register of undertakings sent to each clinic (person, date
   signed, date sent, clinic, scope) — the first row is the founder's.
4. `docs/compliance/contrat/avis-sous-traitant.md`: notice template to the clinic when the vendor adds a subcontractor.

## What the owner must do
- Have a Quebec lawyer review the annex before the first clinic (budget item; outcome recorded in the file header).
- Sign the undertaking and send it to the clinic **before** any data is loaded; keep the register up to date.
- Attach the annex to the service contract; never edit the quoted clauses.

## Acceptance tests
1. A script (`scripts/check-art77-quotes.sh` or a JUnit doc test) compares each quoted clause in `annexe-art77.md`
   with the text in `efvp-produit.md` §7.4 character for character (whitespace-normalised); any difference fails.
2. The register has a row for every person in the vendor's access list (`vendor-access.md`, A-28) — checked by hand
   at each release (release checklist line).
3. The annex lists the same subcontractors as EFVP §7.5 and A-13's folder (grep comparison).

## Files likely touched
`docs/compliance/contrat/*` (new), `docs/compliance/efvp-annexe-clinique.md` §4 (link). **1B overlap: no.**

## Out of scope / open questions
- Legal sufficiency of the annex: lawyer and clinic; the vendor makes no legal conclusion.
- Pricing, liability caps, SLA of the main service contract: owner.
