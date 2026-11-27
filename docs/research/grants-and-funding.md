# Grants and funding brief for the owner

Written 2026-11-27. Sources: federal and Quebec research passes plus a fact-check pass (2026-11-27). Where the
fact-check disagrees with the research, the fact-check is used. Raw downloads were in the scratchpad (not durable).

**What this assumes about the company** (from the owner, 2026-11-26): a Montreal corporation, incorporated
about 2 years ago, with no employees, no revenue, no clinic contacted yet, and the owner as the only person.
If any of that is wrong, re-read section 6 first, because several verdicts change.

**How to read the labels**
- **[confirmed]**: someone read the official page or PDF on 2026-11-27.
- **[unverified]**: comes from search snippets, aggregators or inference, or the official page could not be
  opened. Confirm it by phone or on the portal before relying on it.
- **Effort** figures are our own estimates of the owner's time. Nobody has measured them.
- **Odds** are our honest judgement. They are not a published success rate.

**Bottom line**
- There is no large free grant waiting for a one-person company with no revenue.
- Over the next 12 months, the realistic money is:
  - refundable R&D tax credits (SR&ED + CRIC), which only work if the owner takes a T4 salary;
  - subsidised student interns (Mitacs, SWPP);
  - one Quebec innovation contribution (Programme Innovation), which needs an incubator, a full-time
    founder and private matching money;
  - loans, if the owner accepts debt.
- Three things unlock most of what is left: getting into an incubator, having a pilot clinic, and having a
  first payroll.
- **No programme found pays for the privacy impact assessment (EFVP).** It does not need to be bought (see
  section 4).
- A new Parti québécois government took office on 2026-10-21 [confirmed], and the economy ministry was
  renamed. Programme Innovation and ESSOR end on 2027-03-31 [confirmed]. Re-check every Quebec programme
  after the spring 2027 budget.

---

## 1. "Apply first" shortlist (6)

The list is ordered by deadline, then by value for effort.

### 1.1 Centech Accélération (ÉTS), or District 3 Validation as the fallback
| | |
|---|---|
| Amount | No cash. Free, and no equity is mentioned [confirmed]. |
| Pays for | 12 weeks of mentoring, workshops and investor introductions. **Its real value: being "supported by an incubator or accelerator" is a condition for the 50 % rate of Programme Innovation (1.5)** [confirmed, PI framework]. |
| Eligibility | Sectors are deeptech, medtech and edtech. **Hidden criterion:** the project must show a "significant technological advance and/or patentable innovation" [confirmed]. The page does not cover solo founders or incorporation [confirmed: not stated]. |
| Odds | Low to medium. A front-desk SaaS may be screened out on the technology criterion. |
| Effort | About 1 day. |
| Deadline | **2026-12-01 at 9:00** [confirmed]. Interviews 2026-12-15/16; cohort 2027-02-10 to 2027-04-29. |
| First step | Fill in the online form. Frame it around the real technical work: row-bound field encryption with AAD (and a future keyed blind index), FHIR Questionnaire rules stored as data, the atomic outbox claim and job leases. Do not overclaim AI or patents. |
| Link | https://centech.co/en/acceleration-program/ |

**Fallback: District 3 (Concordia) Validation**
- Terms [confirmed]: free, no equity, founders keep their IP, open to Quebec residents, decision in 2-3 weeks.
- A solo founder fits **Validation**: 12 weeks, about 25 h/week, in person [confirmed]. **Launch & Grow needs at
  least 2 co-founders** [confirmed].
- There is no separate healthcare stream. Health is one sector among four [confirmed].
- Odds: medium to high. Effort: about half a day.
- Intake is rolling. Link: https://www.district3.co/programs
- The other incubators that Quebec funded on 2026-06-17 [confirmed list] are CEIM, La base entrepreneuriale HEC,
  Dobson (McGill) and "Catalyseur tech santé". Their terms are unverified.

### 1.2 NRC IRAP: talk to an Industrial Technology Advisor (ITA)
| | |
|---|---|
| Amount | Advice is free. Project money is a contribution towards **salaries of payroll employees**. Third-party sources give a median award of about $75k; the cost-share rate is not published [unverified: nrc.canada.ca returns 403]. |
| Pays for | Advice, and referrals to clinics, incubators and other programmes now. Part of technical salaries later. |
| Eligibility | Incorporated, for-profit, operating in Canada, 500 FTE or fewer [unverified]. **Work started before approval is not funded** [unverified]. |
| Odds | High for getting an advisor. Low for project money until there is a payroll. |
| Effort | About 1 hour for the call, plus a follow-up meeting. |
| Deadline | Continuous [unverified]. Regional budgets can run out. |
| First step | Call **1-877-994-4727**. Ask for: (a) an ITA, (b) introductions to clinics or incubators, (c) what a first project would need, so the payroll and the project start in the right order. |
| Link | https://nrc.canada.ca/en/support-technology-innovation/financial-support-technology-innovation (403 from here) |

### 1.3 SR&ED (federal) + CRIC (Quebec): refundable R&D credits
| | |
|---|---|
| Amount | **SR&ED:** 35 % refundable for a CCPC on up to $6M of spending [unverified as law: EY/KPMG snippets say Bill C-15 got Royal Assent 2026-03-26]. **CRIC:** 30 % on eligible spending above an exclusion threshold, up to $1M, then 20 % [confirmed, quebec.ca, updated 2026-07-07]. The threshold is the higher of **$50k** or the sum of basic personal amounts per employee [confirmed]. |
| Pays for | **Salary** for work that resolves a real technological uncertainty, plus Quebec subcontracts (counted at 50 % for CRIC) [confirmed]. **Dividends do not count.** Routine CRUD, UI, i18n and compliance paperwork do not count [unverified, CRA guidance; an accountant decides]. |
| Owner's own salary | An owner with 10 % or more of the shares is a "specified employee". Their SR&ED salary is capped at **5 × YMPE**, and bonuses or profit-based pay are excluded [confirmed, CRA salary policy §6.1.1]. The earlier "75 % / 2.5 × YMPE" figure was wrong. |
| Worked example | The owner is paid $80k T4 salary, all for qualifying work. CRIC ≈ 30 % × ($80k − $50k) ≈ **$9k** [confirmed arithmetic on confirmed rules]. The SR&ED base is reduced by government assistance, including CRIC, so the federal amount comes **after** the Quebec credit. Ask the accountant for the net figure rather than adding 35 % + 30 %. |
| Odds | Medium, and only for genuinely uncertain work. Year-one amounts will be small. |
| Effort | 15 min/week of dated notes now (section 2), then forms T661 + RD-1029.8 (+ RD-1029.8.CR) at year-end with an accountant: about 1-3 days of the owner's time. Many SR&ED consultants charge a 15-30 % contingency fee [unverified]. A fixed-fee accountant is usually cheaper at this size. |
| Deadline | Filed with the corporate return. SR&ED must be filed within 18 months of the tax year-end. CRIC applies to tax years starting after 2025-03-25 [confirmed]. Optional CRA **pre-claim approval** before the work starts [confirmed, CRA page updated 2026-10-14]. |
| First step | Book one hour with an accountant who files SR&ED. Ask: should the owner switch to salary this year, which tax year it starts, and should we ask for pre-claim approval. Start the log in section 2 today. |
| Links | https://www.canada.ca/en/revenue-agency/services/scientific-research-experimental-development-tax-incentive-program.html · https://www.quebec.ca/entreprises-et-travailleurs-autonomes/gerer-finances/fiscalite/aide-fiscale-projets-r-d-innovation/credit-impot-recherche-innovation-commercialisation |

### 1.4 Mitacs Business Strategy Internship (BSI) or Accelerate
| | |
|---|---|
| Amount | **BSI:** the company pays $5,000 for a $10k award, or at least $7,500 for $15k (up to $5k of which can go to project costs), plus GST/QST [confirmed]. **Accelerate:** $7,500 for a $15k research internship with a professor supervising [unverified, university page]. |
| Pays for | A graduate student for 4-6 months. **Best uses here:** (a) the clinic stopwatch / time-and-motion study that proves the "removes secretary tasks" claim (no other programme pays for this evidence); (b) usability tests with secretaries and nurses; (c) a law or health-informatics student who helps draft the EFVP kit under academic supervision. |
| Eligibility | Canadian for-profit corporations, with **no size, revenue or employee rule** [confirmed]. The company's share must be private money, not government aid [confirmed]. The intern cannot own or work for the company [confirmed]. Accelerate needs a professor; a study involving patients or staff needs a research ethics board (CER) review [unverified]. |
| Odds | High once a student and supervisor are found. |
| Effort | 2-4 weeks to find the student and supervisor (UdeM, McGill, Concordia, ÉTS), then about 1 day for the application. |
| Deadline | **Anytime.** The start must be at least 6 weeks after submission [confirmed]. |
| First step | Contact a Mitacs business development advisor for Quebec through the site. Ask which programme fits a time-and-motion study in a partner clinic. |
| Link | https://www.mitacs.ca/en/programs/business-strategy-internship |

### 1.5 Programme Innovation, volet 1 (MEIE / Investissement Québec)
| | |
|---|---|
| Amount | Non-repayable. A single company gets 30 %, or **50 % for an "entreprise innovante à fort potentiel de croissance"**, capped at **$100k per project** on continuous intake [confirmed, normative framework PDF]. |
| Pays for | Innovation project costs, with a required private contribution [confirmed]. The framework also has a real-world demonstration stage (50 %, up to $350k) and specialised coaching (75 %, up to $75k) [confirmed by the Quebec research pass, not re-checked by the fact-check]. |
| Eligibility for 50 % | **All** of the following [confirmed]: under 50 % owned by other companies; owns its IP; **at least one founder full-time (35 h+/week)**; **supported by an incubator or accelerator when the application is filed**; most of its money spent on development. |
| Stacking | Total public aid is capped at 50 % (75 % for a fort-potentiel company), and **all government aid counts at 100 %**, tax credits included [confirmed]. Stacking with CRIC/SR&ED on the same salaries can reduce one or the other. Ask the accountant. |
| Odds | Medium if the conditions are met. Zero without an incubator and a full-time founder. |
| Effort | High: about 3-5 days for the project plan, budget and financing proof. |
| Deadline | Framework ends **2027-03-31** [confirmed]. Whether continuous intake is open now is **unverified**: the IQ page returns 404. The 2026 primo-adoptants call dates have passed. |
| First step | Email **Innovation.MTL@invest-quebec.com**. Ask whether volet 1 continuous intake is open, and whether a pre-revenue company with no employees qualifies. Do this now; apply only after an incubator accepts the company. |
| Link | https://cdn-contenu.quebec.ca/cdn-contenu/adm/min/economie/publications-adm/cadres-normatifs-programmes/CN_PI_2024-2027.pdf |

### 1.6 PME MTL Fonds Jeunes entreprises + Fonds PME MTL loan
| | |
|---|---|
| Amount | Up to **$25k non-repayable**, **only together with a Fonds PME MTL loan** [confirmed]. |
| Pays for | Equipment, marketing and working capital [unverified detail; the grant itself is confirmed]. |
| Eligibility | Registered in the REQ, under 5 years old, head office in Montreal, a business plan that shows profitability, and the **owner working full-time (35 h+/week)** [confirmed]. The page sets no revenue or employee rule [confirmed], but the loan needs a credible plan. |
| Odds | Medium if the owner is full-time and accepts debt. Low otherwise. |
| Effort | A business plan with 2-3 year projections: several days. The PME MTL advisor helps for free [unverified]. |
| Deadline | Rolling, decided by the local investment committee [confirmed]. |
| First step | Book a free meeting with the PME MTL office for the company's borough. Bring the incorporation papers and a 2-page summary. |
| Link | https://pmemtl.com/en/services/fonds-jeunes-entreprises |

**Only if they fit the owner's situation (both are loans, [confirmed]):**
- **Futurpreneur + BDC.**
  - Up to $75k: $25k at RBC prime + 3% (capped at 9% when prime is above 6%), plus $50k from BDC at its
    floating base rate + 1.65%.
  - Mentorship comes only with the loan.
  - Founder must be **18-39** and a citizen or permanent resident. The business must be pre-startup or have
    had under 1 year of significant sales.
  - Link: https://futurpreneur.ca/en/?p=197
- **Desjardins Créavenir.**
  - Up to $16k of credit at prime + 0.5 % over 5 years, plus a **$3k grant ($5k for innovative projects)**.
  - Founder 18-39, business 3 years old or less, main business account at Desjardins. You file through the
    local economic development organisation.
  - Link: https://www.desjardins.com/a-propos/responsabilite-sociale-cooperation/produits-services-financiers-responsables/finance-solidaire/creavenir/

**Deadline decision this week: Canada Summer Jobs 2027.** It closes **2026-12-03 at 23:59 PT** [confirmed]. See
section 5 for why it is probably not worth it.

---

## 2. Tax credits to set up now: records to keep from day one

SR&ED and CRIC are judged after the fact, on records **made at the time of the work**. If you reconstruct
them at year-end, the claim is weak. All of this is cheap to do now.

1. **Pay the owner a salary, not only dividends**, for the R&D time.
   - Dividends never count [confirmed].
   - Bonuses or profit-based pay are excluded for a 10 %+ shareholder, and their SR&ED salary is capped at
     5 × YMPE [confirmed].
   - This needs a CRA payroll (RP) account and Revenu Québec source deductions. The accountant decides the
     amount and the tax year it starts.
2. **Keep a weekly timesheet**: hours per project, split between "qualifying R&D" and "routine work" (UI,
   CRUD, i18n, docs, sales, compliance). Without the split, CRA tends to disallow the whole block [unverified,
   common CRA review practice].
3. **Keep a dated technical log per uncertainty.** For each one, record:
   - the technological uncertainty, meaning what standard practice could not tell you;
   - the hypothesis;
   - what was tried;
   - the results, including the failures;
   - the conclusion.

   Candidates from this codebase (an accountant or CRA decides if they qualify):
   - row-bound AES-GCM encryption with AAD, and avoiding decryption oracles;
   - a keyed blind index for NAM lookup without exposing the NAM;
   - decoding RAMQ card barcodes when the format is not published;
   - an atomic outbox claim and job lease across instances;
   - a FHIR Questionnaire rules engine stored as data.

   Ordinary feature work does not qualify.
4. **Keep git as evidence.** Keep commit history, specs in `docs/specs/` and test results. Never rewrite
   history on the pushed branch. Commit messages that name the experiment help.
5. **Keep every receipt**: cloud hosting, test devices (for example a USB 2D barcode imager), software
   licences, and contracts with any Quebec subcontractor (CRIC counts 50 % of a Quebec subcontract
   [confirmed]).
6. **Keep a register of government aid received** (Mitacs, Programme Innovation, SWPP and so on), with dates
   and what costs it covered. Aid reduces the credit base and counts toward the Programme Innovation stacking
   cap [confirmed for PI].
7. **Consider CRA pre-claim approval** before a large R&D block [confirmed that it exists; terms unverified].
8. **Keep separate company books** (company bank account, bookkeeping software). Most lenders and Créavenir
   need them anyway.

---

## 3. Programmes that need a partner clinic or a pilot

| Programme | What it needs | Status | Label |
|---|---|---|---|
| Programme Innovation, real-world demonstration stage | A real site: 50 %, up to $350k | Framework ends 2027-03-31 | [confirmed by Quebec pass; not re-checked] |
| MEDTEQ+ Vitrine d'innovations en santé | 6-month real-world evaluation in the health network; last call was 50 %, up to $350k | **No open call** | [confirmed] |
| MEDTEQ+ AVISÉ | $500k-$700k, TRL 7-9, a full-time founder, a RÉIS team | **Closed** | [confirmed] |
| RÉIS (6 CIUSSS/CHUM) | The doorway to real-world testing in the public network; renewed with $1M on 2026-04-10 | Active; membership cost unpublished | [confirmed] |
| Montreal open-innovation grant | A partner organisation with more than 50 employees, and the company needs 2 FTE; 50 % up to $50k | **Suspended** (2026-07-31) | [confirmed] |
| Bureau de l'innovation (MSSS) / Santé Québec calls | Calls go through network establishments; the innovator must be registered in Carrefour Lobby Québec | All closed; a 2023 call targeted clerical workload | [confirmed]; 2026 call [unverified] |
| PROMPT Innovation collaborative | A **university, CCTT or public research centre** (not a clinic), at least 20 % private money; up to $1.5M | Continuous; French only | [confirmed] |
| Canada Health Infoway Vendor Innovation Program | A product near market; 2026/27 focus is AI | Closed 2026-11-16; watch 2027/28 | [confirmed] |
| CAN Health Network | A mid-to-late-stage product embedded at a health-system "Edge" site | Ongoing; Quebec private clinics are not Edges | [unverified fit] |
| Mitacs Accelerate (study in a clinic) | A professor, plus a clinic willing to be observed | Anytime | [confirmed BSI; Accelerate unverified] |

**How a pilot unlocks money.** One clinic that agrees to a free or paid 3-6 month pilot gives you:
1. **Evidence.** Stopwatch data on secretary tasks is what every application asks for. No Quebec time-and-motion
   data exists (see `front-desk-pain-points.md`).
2. **A letter of support**, which Programme Innovation, MEDTEQ+ and Infoway reviewers expect [unverified,
   typical practice].
3. **Revenue**, if the pilot is paid. Revenue opens the BDC startup loan (needs 12 months + revenue
   [confirmed]) and makes the PME MTL loan easier.
4. **A real site** for the Programme Innovation demonstration stage and for a future MEDTEQ+ call.
5. **A privacy officer** who completes and signs the clinic's EFVP with our pre-filled kit (section 4).

The pilot clinic is the legal custodian. A pilot agreement must cover data hosting, a confidentiality
agreement, who the privacy officer is, and that no real PHI is used before the EFVP is signed. That is the
privacy officer's call; we flag it and do not decide it.

---

## 4. What can pay for privacy and security compliance

**Honest answer: nothing found pays for a privacy impact assessment (EFVP) or a Law 25 audit for a company
like this today** [confirmed across all three passes]. The good news is that it **does not have to be bought**.

- LRSSS art. 106 requires no CAI filing, no approval and no outside assessor [confirmed, R-22.1].
- The clinic (the custodian) must do the EFVP. A vendor kit never replaces it; art. 106 al. 4 substitutes
  only an EFVP made in a certification process [confirmed].
- The CAI guide v3.1 and its report template are free, but they cover the public-sector and private-sector
  Acts, not the LRSSS. For a clinic they are guidance by analogy. The LRSSS-specific text is MSSS guide
  24-522-03W s. 9.3.5 [confirmed].
- The free Santé Québec TGV certification grid (about 120 privacy and security criteria) is a usable design
  target. Certification itself looks optional for a tool with no DSQ/RAMQ link [unverified; confirm in
  writing with certification@sante.quebec before paying for anything].

**Ways to make the EFVP "super robust" at lowest cost:**
1. Write a real, risk-based EFVP kit in-house from our privacy inventory, the CAI template and the TGV grid.
   The pilot clinic's privacy officer completes and signs it. Cost: our time only.
2. **Mitacs BSI or Accelerate** (1.4): a law or health-informatics graduate student reviews the kit under a
   professor. This is the closest thing to "subsidised outside review". The company pays $5k-$7.5k for
   $10k-$15k [confirmed amounts]. Whether privacy work counts as "business strategy" is **unverified**; ask
   Mitacs.
3. **Programme Innovation specialised coaching** (75 %, up to $75k) [from the framework, not re-checked].
   Whether a privacy or security consultant counts as "specialised coaching" is **unverified**; ask IQ.
4. **CRIC pre-commercialisation** can include tests and validations needed for an initial certification, but
   **only when linked to qualifying R&D done in Quebec** [confirmed]. A penetration test before certification
   might fit [unverified]. The EFVP itself does not.
5. **PICQ certification stream** (up to 50 % of ISO 27001 / SOC 2 / privacy certification): **paused, renewal
   unconfirmed**, and aimed at cybersecurity companies [unverified]. Watch it only.
6. **BDC LIFT** offers $25k-$5M loans that include cybersecurity, but it is a loan and its criteria are not
   published [confirmed launch; criteria unverified].
7. SR&ED and IRAP do **not** pay for compliance consultants [unverified for IRAP; SR&ED excludes compliance
   work].

Do not budget for MSSS/Santé Québec certification yet. Its fees are unpublished, non-refundable and paid by
the vendor [confirmed].

---

## 5. Not worth the time now, and why

| Programme | Why not | Label |
|---|---|---|
| Canada Summer Jobs 2027 | Closes 2026-12-03. Needs **2 years "in operation" by 2026-12-31** (the page does not say whether incorporation counts). Needs a CRA RP payroll account and ≤50 FT staff. Pays only **50 % of minimum wage**, so the company pays the rest plus payroll charges and supervision time. Apply only if the owner can confirm both the operation date and the budget this week. | [confirmed] |
| CanExport SMEs | Needs 3 FTE and $300k revenue; export-only; 2026-27 intake closed | [confirmed] |
| CDAP | Ended | [confirmed by research] |
| BDC startup loan | Needs 12 months of operation and revenue | [confirmed] |
| CDAEIA (Quebec e-business/AI credit) | Needs at least 6 eligible employees all year (start-up is not an exception), 75 % of revenue from IT, and significant AI | [confirmed] |
| ESSOR 1A | Feasibility studies for investment projects only; NAICS 54 deprioritised since 2026-03-13 and NAICS 62 excluded | [confirmed] |
| Fonds Impulsion (IQ) | Equity investment by referral, not a grant | [confirmed] |
| Montreal open-innovation grant | Suspended; needs 2 FTE | [confirmed] |
| MEDTEQ+ Vitrine / AVISÉ, FSISSS / Propulsion santé / BISSS | Closed; watch for new calls once a pilot exists | [confirmed] |
| Infoway Vendor Innovation Program | Closed 2026-11-16; AI focus | [confirmed] |
| Innovative Solutions Canada | No health challenge open | [confirmed] |
| DEC AI initiative | Repayable, and the product is AI-free. Never add AI just to win funding. | [confirmed] |
| DEC CERI | Usually for established SMEs with commercialisation projects | [unverified] |
| NovaScience, PICQ | Closed or paused | [confirmed / unverified] |
| PROMPT Innovation collaborative | Needs an academic partner and a large budget with 20 % private money; revisit after a Mitacs/university relationship | [confirmed] |
| Défi OSEntreprendre | Aimed at the start-up year; the company's age may disqualify it; small prizes | [unverified] |
| CQDM, Axelys, Anges Québec, Fondaction | Biopharma, university tech transfer, or equity, not grants | [unverified] |
| Any paid "grant-finder" or contingency grant writer | The shortlist above is the whole realistic list; a 15-30 % fee is not worth it at this size | our opinion |
| Identity-based loan funds (WELF, BELF, Indigenous) | Only if the owner belongs to the group; loans | [unverified] |

---

## 6. What the owner must tell us so eligibility can be confirmed

- [ ] **Exact incorporation date**, federal or Quebec, and the REQ (NEQ) number. This decides CSJ (2 years by
      2026-12-31), PME MTL (under 5 years) and Créavenir (3 years or less).
- [ ] **Was the company "operating"** (expenses, a bank account, filed returns) or dormant? CSJ asks about
      operation, not incorporation.
- [ ] **Is it a CCPC**? Who owns the shares and in what %? Is any share held by another company? (Affects
      SR&ED at 35 %, the "specified employee" cap and the Programme Innovation "< 50 % owned by companies" rule.)
- [ ] **Head office address**: Montreal island, and which borough (decides the PME MTL office).
- [ ] **Tax year-end**, and whether T2/CO-17 returns have been filed for each year.
- [ ] **CRA payroll (RP) account**: yes/no. **How the owner is paid today**: salary, dividends or nothing.
- [ ] **Employees or contractors**, now and planned; any Quebec subcontractor.
- [ ] **Revenue**: confirm $0. Any government aid already received.
- [ ] **Owner's hours per week** on the company (35 h+ is the full-time test for PME MTL, Programme Innovation
      50 % and AVISÉ).
- [ ] **Owner's age band** (18-39 or not) and citizen / permanent-resident status, for Futurpreneur and
      Créavenir.
- [ ] **Who owns the code and IP**: the company, or the owner personally? It must be the company for
      Programme Innovation.
- [ ] **Any clinic contact** willing to talk, even informally, and any university contact (for Mitacs/PROMPT).
- [ ] **Willingness to borrow**, and up to what amount.
- [ ] **Main bank**: is it Desjardins? (Créavenir.)
- [ ] Whether the owner belongs to a group served by a targeted fund (women, Black, Indigenous entrepreneurs).
      Optional to tell us.

---

## 7. 90-day funding plan (2026-11-27 to 2027-02-25)

**This week (by 2026-12-03)**
- [ ] 2026-11-28: answer the section 6 checklist (1 h).
- [ ] By **2026-12-01 at 9:00**: submit Centech Accélération (about 1 day). Decide today whether it is worth it
      given the technology criterion.
- [ ] Call IRAP at 1-877-994-4727 and ask for an ITA (1 h).
- [ ] Decide on CSJ 2027 by **2026-12-03** (default: skip; see section 5).
- [ ] Start the SR&ED/CRIC log and timesheet (section 2). Ongoing, 15 min/week.

**December 2026**
- [ ] One hour with an SR&ED-literate accountant: switch to salary, payroll account, tax year, pre-claim
      approval, how SR&ED/CRIC stack with Programme Innovation.
- [ ] Email Innovation.MTL@invest-quebec.com about volet 1 intake and eligibility.
- [ ] Apply to **District 3 Validation** (or CEIM / HEC / Dobson) without waiting for Centech, since a decision
      takes 2-3 weeks. If both accept, pick one.
- [ ] Centech interviews 2026-12-15/16, if shortlisted.
- [ ] Contact Mitacs: describe the clinic time-and-motion study; ask about BSI vs Accelerate.
- [ ] Book the PME MTL meeting only if the owner will work full-time and accept a loan.

**January 2027**
- [ ] Use IRAP and incubator introductions to approach 3-5 clinics for a pilot. The pitch is "we measure and
      remove secretary tasks; your privacy officer signs the EFVP with our kit".
- [ ] Find the Mitacs student and supervisor, then submit. The start must be at least 6 weeks after submission.
- [ ] Open the CRA RP payroll account if the accountant agrees. This also prepares SWPP / WIL Digital and IRAP.
- [ ] Write a 10-page business plan once; it feeds PME MTL, Futurpreneur and Programme Innovation.

**February 2027**
- [ ] If an incubator accepted the company and the owner is full-time: prepare the **Programme Innovation volet 1**
      file and file it well before **2027-03-31**, after IQ confirms intake is open.
- [ ] Check SWPP / ICTC WIL Digital for a summer co-op student. The deadline is unverified (a 2027-02-15 date
      appears in snippets). Approval is needed **before** the offer to the student.
- [ ] Centech cohort starts 2027-02-10, if accepted.
- [ ] Re-check every Quebec programme once the new government announces its budget (spring 2027).

**Realistic 12-month outcome** (our estimate, not a promise):
- **Probably:**
  - an incubator place;
  - an IRAP advisor;
  - one Mitacs intern, costing the company $5k-$7.5k;
  - a CRIC/SR&ED claim worth roughly $10k-$40k in cash, depending on salary paid and what qualifies.
- **Possibly**, if the owner is full-time, has an incubator and has matching money:
  - Programme Innovation, up to $100k at 50 %;
  - PME MTL, $25k plus a loan.
- Not realistic before a pilot clinic and a payroll: large IRAP projects, MEDTEQ+ or Infoway money.
