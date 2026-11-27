# PRIV-A-30 — The vendor's own privacy governance (P-39.1): officer, policy, incident procedure

| Field | Value |
|---|---|
| Source | EFVP action A-30 (`docs/compliance/README.md` vendor actions, `efvp-produit.md` §10, §5.1 "Loi applicable"); risks R-14, R-47 |
| Severity / gate | High / Prod |
| Status | todo |
| Type | vendor (non-code) |
| Size | S/M (owner time) |
| Depends on | none; feeds PRIV-A-14 (3° c notice path) |
| Batch | B3 |

## Why
The clinic applies the LRSSS; the vendor, a private enterprise, applies the Act respecting the protection of personal
information in the private sector (P-39.1) to its **own** personal information (clients, prospects, staff accounts,
website) — EFVP §5.1. A vendor with no named person in charge and no incident procedure cannot meet the art. 77 3° c
obligation to warn the clinic "sans retard" (R-14), and incidents may go unreported (R-47).

## Current state
- No vendor privacy officer is named; no policy or incident register exists in the repos; the company has no
  employees (API journal [owner-facts]).

## Change (deliverables)
Articles to read before drafting (verify the current text on legisquebec, à jour date noted in each file): P-39.1
art. 3.1 (person in charge, published title and contact), 3.2 (governance policies, published), 3.5-3.8 (incidents,
notices, register), 8.2 (policy when collecting by technological means). The documents state facts and procedures;
they make no legal conclusion.
1. `docs/compliance/fournisseur/responsable.md`: who is in charge (by default the person with the highest authority,
   i.e. the founder), delegation in writing if any, published contact.
2. `docs/compliance/fournisseur/politique-gouvernance.md` (FR, publishable): what the vendor collects about clients and
   website visitors, retention, roles, complaints, training; a short public privacy notice for the website.
3. `docs/compliance/fournisseur/procedure-incident.md`: steps when the vendor or a subcontractor detects an incident
   touching clinic data: contain, record, **notify each affected clinic's privacy officer without delay** (contact from
   the clinic annex §8), support the clinic's own assessment and notices (EFVP §11.2); the vendor never notifies
   patients or the CAI on the clinic's behalf unless the clinic asks.
4. `docs/compliance/fournisseur/registre-incidents.md` (template; real entries kept outside the repo).

## What the owner must do
- Accept or delegate the role; publish the title and contact (website).
- Adopt and publish the policy; keep the incident register; run a tabletop drill once before the first clinic.

## Acceptance tests
1. The four files exist with non-empty sections; each cites the article numbers and the à jour date of the text read.
2. The incident procedure names the clinic-notification step and a time target, and PRIV-A-14's annex links to it.
3. Release checklist line: website shows the person in charge and the policy (manual check, dated).

## Files likely touched
`docs/compliance/fournisseur/*` (new). **1B overlap: no.**

## Out of scope / open questions
- Whether the vendor's own processing needs its own privacy impact assessment (P-39.1 art. 3.3) for its tools:
  owner, possibly with a lawyer.
- Staff HR data in Auth0 belongs to the clinic as employer (EFVP §7.2), not to this file.
