# Medical forms in Quebec clinics and hospitals — research record

Date: 2026-11-30. Research agent (Sonnet), fact-checked the same day (see "Fact-check (2026-11-30)"). No code touched.

## How to read this

Tier labels on every claim:

- **[opened]** = the page or PDF was opened and read (URL given).
- **[snippet]** = seen only in a search-result snippet.
- **[estimate]** = reasoning, not a fact from a source.

"Not found" means searched and not found. It does not mean "does not exist".

Fetch notes: `msss.gouv.qc.ca/professionnels/...` HTML answers 403 to WebFetch and 404 to curl, so the MSSS "formulaires normalisés" catalogue page itself was NOT opened. MSSS PDFs under `publications.msss.gouv.qc.ca/msss/fichiers/` download fine with curl + `pdftotext`. Hospital/CISSS PDFs download fine.

Scope reminder: this is the owner's view that forms are the most important part. Existing research in this folder (front-desk, health card, grants) does not cover forms.

---

## 1. Which forms exist

### 1.1 Hospitals (public network, RSSS)

| Form | What it is | Status |
|---|---|---|
| AH-110 (DT9059) "Formulaire de consentement" | One MSSS standard form, 2 pages. The cover index lists 7 entries (general consent, surgery, sterilising surgery, anaesthesia, particular exams/treatments 5A/5B, refusal 6A/6B, leaving without discharge). The body of this copy has 8 numbered sections (it adds section 6, consent to a blood sample after accidental exposure). Each section has a signature line for the patient or authorised person and a witness line. A counter-signature by the responsible physician/dentist appears on sections 2 (surgery), 3 (sterilising surgery) and 4 (anaesthesia) only. Footer: "AH-110 DT9059 (rév. 2025-01) — DOSSIER DE L'USAGER". | [opened] https://dcicristalnet.atlassian.net/wiki/download/attachments/189595704/AH-110+DT9059+FORMULAIRE+DE+CONSENTEMENT.pdf?version=1 (a copy hosted by a third party; the revision date on the copy is 2025-01. Not the MSSS original, so check the live MSSS version). |
| AH-216 (DT9060) | "Autorisation de communiquer des renseignements contenus au dossier". | [snippet] Search results show CISSS PDFs (e.g. `ah-216dt-04-10.pdf`, a 2004-10 version). Not opened. Current revision not confirmed. |
| AH-223 | Incident/accident report (the AH-223-1 is a separate form). | [snippet] CISSS Gaspésie guide `AH-223-1_Guide-2021-02`; one result is a 2014-02 version. Not opened. |
| AH-253 (DT9076) | Progress notes ("Notes d'évolution"). | [snippet] Search results show a 2004-10 version. Not opened. |
| AH-896 | Said to be an example form for advance requests for medical aid in dying. | [snippet] Not re-found in the fact-check. Unverified. |
| Pre-operative patient questionnaire | NOT an AH form in the two examples found. Each institution has its own code. CHU de Québec: "Preoperative patient questionnaire", code DT1607, 5 pages. The copy opened is the English version (the file has a French name/surname header line; whether a separate French version exists was not checked). Covers allergies, past surgery, medical history, family doctor, pharmacy; nurse section with BMI, BP, pulse, saturation; then yes/no questions by system (anaesthesia, respiratory, cardiac, neurological, and more), with a "specify" column. The cover lists a fax number per site. The answers are yes/no only, with no "not sure" box. | [opened] https://www.chudequebec.ca/getattachment/f8a35c36-9714-4474-8b1f-321108f76d7c/823_01_087_Preoperative_patient_questionnaire_adulte.pdf.aspx |
| Pre-operative needs questionnaire (CISSS Montérégie-Est) | Code RE1287, 6 pages, version 2025-09-19. Patient part: name, e-mail, DOB, family doctor, clinic, pharmacy, surgeon, planned surgery, allergies, height/weight/neck size. Then yes / no / "pas sûr" (not sure) tables by system (heart, lungs, ...), with a comments column. The form says it may also be sent by e-mail to an address that the clinic writes in a blank on the form. | [opened] https://www.santemonteregie.qc.ca/sites/default/files/2025/09/questionnaire-d-evaluation-des-besoins-preoperatoires.pdf |
| CHUM pre-op clinic | Patient fact sheet: visit is a health check before surgery, the surgeon decides which tests; plan at least half a day; results valid about 6 months. | [opened] https://www.chumontreal.qc.ca/sites/default/files/2019-07/124-3-examens-avant-une-operation-clinique-preoperatoire.pdf (read as text; this is a patient information sheet, not a form). |
| RAMQ pre-op evaluation clinic documents | RAMQ has a billing annex "Ann6 Clinique évaluation préopératoire" and a "Formulaire_preop_2024-10-09". | [snippet] ramq.gouv.qc.ca is 403 here. Not opened. |

Key point: the **pre-op questionnaire is institution-defined** in the two hospital examples [opened]. The code styles differ (DT1607 vs RE1287). So there is no single provincial pre-op questionnaire we could copy. Both hospitals ask closed questions by body system (CHU de Québec: yes/no; Montérégie-Est: yes/no/not sure), which is close to our FHIR Questionnaire subset.

CHUM / MUHC (CUSM) pre-admission questionnaires: not found. CUSM specifically returned nothing.

### 1.2 Private clinics (cabinets, GMF, surgery centres)

Searched and what was found:

| Form | Who defines it | Status |
|---|---|---|
| CNESST "Attestation médicale" | CNESST. Treating physician completes. The Tribunal administratif du travail index lists LATMP art. 199 as "Attestation médicale" and art. 202 as "Rapport à la Commission". A BAnQ guide (older) says art. 202 gives 10 days after a CNESST request. | [snippet] search results only (topo.tat.gouv.qc.ca, BAnQ, CISSS guides). The form number "1936" and its 2021-06 version from the first pass were NOT re-found and are removed. Current form not confirmed. |
| SAAQ "Rapport sur l'état de santé — Permis de conduire" | SAAQ. Physician or nurse practitioner (IPS) completes; the driver has it completed at their own cost. | [snippet] search results (SAAQ pages). The SAAQ forms page itself answered with a bot-check page, so it was NOT opened. Exact current form number not confirmed. |
| RAMQ forms for professionals (e.g. 3804) | RAMQ. | [snippet] ramq.gouv.qc.ca is 403. |
| Insurer disability forms (e.g. "Rapport médical invalidité" of a school service centre) | Each insurer/employer. | [snippet] cssdgs.gouv.qc.ca PDF. |
| Sick notes, referral forms, consent to e-mail/SMS, new-patient registration, medical history, clinic consent to care | The clinic itself, or its EMR vendor (Omnimed publishes a list of clinical tools). | [snippet] Omnimed "Liste des outils cliniques, janvier 2022" PDF appeared. Not opened. Not found: any single official list of what a Quebec private clinic must have patients fill in. |

[estimate] For a private surgery clinic, the usual patient-filled set is: registration, medical history, medication/allergy list, consent to care, communication consent, pre-op questionnaire. Third-party forms (CNESST, SAAQ, insurers) are filled by staff or physician, not by the patient.

---

## 2. Who may define or change a form

### 2.1 Standardised forms (MSSS, public network)

[opened] MSSS, "Processus d'approbation des formulaires du dossier de l'usager" (17-950-01W, 2017): https://publications.msss.gouv.qc.ca/msss/fichiers/2017/17-950-01W.pdf and "Vision de la normalisation du dossier de l'usager" (17-950-02W, 2017): https://publications.msss.gouv.qc.ca/msss/fichiers/2017/17-950-02W.pdf

- A committee, the **CNFDU** (Comité de normalisation des formulaires du dossier de l'usager), recommends. The MSSS directorate **DBBM** approves. The committee has one seat each for the Collège des médecins, FMSQ, FMOQ, the health-information managers' association (AGISQ) and the OIIQ, plus four MSSS seats (DGSSMU, DRMM, DGTI, communications) [opened, 17-950-01W s. 7.4.1].
- Anyone may propose a new or changed form: an establishment, a professional order, a partner such as INSPQ, an MSSS directorate, another ministry.
- The applicant must secure **copyright** (a copyright assignment to the MSSS) and, for a consent form, check the **legality** of the text with its legal department. A French/English version is evaluated.
- The MSSS's own graphic unit lays out the form to its graphic standard. Static and dynamic versions are posted on the MSSS site. Revision may be requested **at most once per year**.
- Policy direction: one stated CNFDU objective is to make most standard forms **mandatory**; the 2014 circular 2014-022 "supports this orientation". Another stated objective is to abolish establishment-made ("maison") forms in favour of standard ones. The 2017 text complains that in-house forms multiplied. [opened, 17-950-02W s. 2 and 2.2]. The text calls these objectives, not a rule that binds anyone. Whether the circular is still in force and how strictly it is applied in 2026: **not found**.

### 2.2 Digitising a standardised form — the rule that hits a vendor

[opened] 17-950-01W section 6.5:

- If the applicant is an **establishment**: it files a request with the MSSS Service de la propriété intellectuelle (SPI). SPI checks with DBBM, informs the MSSS IT directorate (DGTI), and the SPI gives an authorisation or a refusal.
- If the applicant is a **supplier, software publisher or other partner**: the request goes to the **CSPQ** (Centre de services partagés du Québec), which relays to SPI. "Des frais pourront être exigés du demandeur." The N.B. says a non-establishment must **pay the authorisation fee**.
- 17-950-02W section 3.4 [opened]: IT system suppliers must respect the **content and layout** of standard forms, the clinical process described, the **copyright** attached, and the laws. The text says computerising a standard form "passes necessarily through" its standardisation.

What this means: a vendor cannot freely re-create AH-110 in a form builder and sell it to hospitals. It needs MSSS/CSPQ authorisation and may pay a fee. The amount of the fee: **not found**. Whether this 2017 process is still the one used after the creation of Santé Québec (2024): **not found**.

### 2.3 Private clinics

- The 2017 documents are addressed to the RSSS (public network) [opened: "s'adresse spécifiquement aux intervenants du réseau"]. They do not say a private clinic must use AH forms. [estimate] A private clinic is free to design its own registration, history and questionnaire forms, subject to law (LRSSS, consent rules, Collège des médecins record-keeping rules) and to the content set by the third party for CNESST, SAAQ, RAMQ and insurer forms, which must be used as issued.
- Clinical content of a clinic questionnaire needs a clinician's validation. Our own hard rule: clinical content is placeholder until a clinician signs it.
- Whether a private clinic may reuse the text of an AH form (for example AH-110 wording for a surgical consent) without MSSS permission: **not found**. The reproduction notice on the MSSS PDFs allows personal, study or research use with the source named, and forbids other reproduction without prior authorisation [opened, same two PDFs, copyright block]. [estimate] So do not copy AH wording into a commercial product without written authorisation.

---

## 3. How forms are digitised today (Quebec and Canada)

| Tool | What it does for forms | Quebec evidence | Tier |
|---|---|---|---|
| **Ocean (CognisantMD)** | Tablet/kiosk check-in, self-serve web forms by link or website embed, "Ocean Form Builder", forms queued by appointment type or demographics, EMR schedule updated on check-in [snippet for these features]. Library page [opened]: headline "Over 5000 forms", three types (clinical patient, administrative, eRequest), "can be translated into any language" (product-specific language support: ask a rep), "deep integrations with the leading electronic medical records in Canada". | The library page does not mention Quebec or French forms. It says only "leading EMRs in Canada". Not found: Quebec EMR list for Ocean. | [opened] https://www.oceanmd.com/ocean-forms-library/ ; [snippet] oceanmd.com Check-in Kiosks & Tablets, Self-Serve Forms pages. Vendor marketing, not independent. |
| **Omnimed (Quebec EMR)** | Search-result text of a help page says electronic forms can be sent to patients. The same page says the patient portal does not yet let patients create an account and log in (undated, may be old). A separate Omnimed page lists the portal as "coming". Omnimed publishes a "Liste des outils cliniques" PDF (a Feb 2023 version appeared in the fact-check search; the Jan 2022 version in the first pass was not re-found). Whether Omnimed sends forms before the visit and the patient fills them online: **not confirmed**. | Quebec-based EMR [snippet]. | [snippet] omnimed.com/en/aide search results. The help URLs (`.../aide/formulaires-patient-liste-des-formulaires-patients-disponibles`, `.../aide/activate-patient-portal-appointment-requests-online-appointments-and-patient-forms`) answered 404 on fetch again, so NOT opened. |
| **Telus Pomelo (EMR add-on, French page)** | Page says: send customised forms in advance to collect data and pre-triage patients; use the right form according to the patient's answers; collected data "s'ajoutent au DME"; contactless self-registration from a mobile device, started from a QR code at reception. | Page is in French but does not mention Quebec. | [opened] https://www.telus.com/fr/health/health-professionals/clinics/emr-add-ons/pomelo |
| **Phreesia** | US patient-intake vendor. | No evidence of Quebec or Canadian deployment found in two searches. | [snippet] (search results only: Capterra, GetApp, Wikipedia). Treat as "not found in Quebec". |
| **Paper + scan** | Hospitals: the AH-110 and the pre-op questionnaires are PDFs to print, sign by hand, and file in the record; the CHU de Québec questionnaire lists fax numbers per site; the Montérégie one is returned to the doctor or by e-mail. | Real and current in 2025. | [opened] CHU de Québec DT1607 PDF and CISSS Montérégie-Est RE1287 PDF (URLs in section 1). Fax/paper in clinics: see `front-desk-pain-points.md` section 8. |
| **DSN (Epic) pilot hospitals** | Epic and Santé Québec roll out two pilots on 9 May (2026):  CIUSSS du Nord-de-l'Île-de-Montréal and CIUSSS de la Mauricie-et-du-Centre-du-Québec. The article says the premier gave the green light after asking for privacy guarantees (it does not mention a board vote). Cost reported up from $265.4 M to at least $402 M; Santé Québec disputes a possible final cost above $600 M. Province-wide extension undecided: Santé Québec says "the provincial expansion strategy is currently being developed". | Patient portal / MyChart / questionnaires in the DSN: **not found** in any opened source. | [opened] https://www.canhealth.com/2026/05/06/quebec-may-not-standardize-on-epic-province-wide/ ; [snippet] quebec.ca news releases (4 titles). Consistent with the existing journal note that DSN is two hospital pilots. |

What this shows:

- Digital forms in Quebec private clinics sit **inside the EMR vendor's world** (Omnimed, Telus). Answers going into the record is the selling point. [estimate]
- Hospitals still use paper/PDF forms with fax. The big public project (DSN) is two pilots and its future is politically open. [opened, canhealth]
- Not found: any independent figure on how many Quebec clinics use digital intake. Not found: Ocean's actual Quebec footprint.
- [estimate] Gap for us: a standalone, French-first, patient-facing form tool that works with a clinic's existing EMR by PDF/FHIR export, not by integration.

---

## 4. Standards and outcome measures

### 4.1 FHIR Questionnaire, SDC, LOINC

| Item | Fact | Tier / URL |
|---|---|---|
| FHIR core | Current published release is R5 (5.0.0). `Questionnaire` is Trial Use, maturity level 5 on that page. `enableWhen` has an operator (exists, =, !=, >, <, >=, <=); `enableBehavior` is all/any. The page text read only mentions `enableWhenExpression` as an extension to consider for other matching logic; it does not define it there. The item type list was truncated in the text read (it showed group, display, boolean, decimal, integer, date, dateTime and "+"), so the rest of the type list is not confirmed here. | [opened, first 100 000 of 312 000 characters only] https://hl7.org/fhir/questionnaire.html |
| SDC (Structured Data Capture) | IG version 4.0.0, STU 4, trial use, maturity 4, generated 2026-03-24, **based on FHIR R4 (4.0.1)**. Covers workflow, finding questionnaires, advanced rendering, conditional logic/validation/calculation, populate, extract, modular forms, adaptive forms. | [opened] https://hl7.org/fhir/uv/sdc/en/ |
| SDC populate / extract | `$populate` builds a pre-filled QuestionnaireResponse. `$extract` turns a response into Observation/other resources via Observation-based, Definition-based or StructureMap extraction. The SDC home page lists "automatic population" and "data extraction" as areas. | [snippet] for the three extraction methods: the pages `populate.html` and `extraction.html` returned only a JavaScript shell or the page header when fetched, so they were NOT read. [opened] only for the home-page area list: https://hl7.org/fhir/uv/sdc/en/ |
| Canada | Infoway publishes "CA Core+" FHIR profiles and PS-CA (patient summary, IPS-based) and lists pan-Canadian LOINC (pCLOCD) in its terminology server. Quebec/Santé Québec FHIR adoption: **not found**. Whether Questionnaire is part of CA Core+: **not found**. | [snippet] simplifier.net/jurisdictions/ca, accelero.infoway-inforoute.ca |
| LOINC | Royalty-free use of the codes and table under the LOINC licence. Inclusion of a survey instrument in LOINC does **not** give permission to administer it: the instrument owner's licence still applies. | [snippet] (loinc.org/license answers 403 to fetch again; the second sentence comes from a 2020 Regenstrief licence-review slide deck and an Infoway pCLOCD terms page seen in search results, not opened). |

Note: R5 core vs R4-based SDC. Our existing subset should state the FHIR version it targets. [estimate] R4 is the safer base for interoperability since SDC 4.0.0 depends on it.

### 4.2 PROMs after surgery

| Item | Fact | Tier / URL |
|---|---|---|
| CIHI hip/knee PROMs standard | Instruments: **EQ-5D-5L, Oxford Hip Score, Oxford Knee Score**. Two collection points: pre-surgery and 1 year after. Adopted as standards by Ontario (2018), Nova Scotia (2019), Manitoba and BC (2020), Alberta (2023), Saskatchewan (2024). Quebec is **not listed**. | [opened] https://www.cihi.ca/en/patient-reported-outcome-measures-proms/hip-and-knee-arthroplasty-proms |
| CIHI licence | CIHI holds licences for those three instruments and may sub-license to Canadian hospitals/providers for routine care only, "not for research or commercial purposes". Registration at proms@cihi.ca. | [opened] same page |
| EQ-5D-5L | Search results say: no licence fee for non-commercial use; a fee for commercial use (for-profit companies), calculated by the EuroQol office from a registration form; a 2022 policy introduced a new fee structure for the digital format. Fee amount: **not found**. | [snippet] search results (EuroQol registration text, a Springer 2025 article, Wikipedia). Not opened. |
| Oxford Hip/Knee Score | Licence terms and fees: **not found**. | |
| PROMIS, QoR-15 | Not found in the CIHI material. Licence terms not checked. | |

[estimate] A vendor that sells software to clinics and embeds EQ-5D or an Oxford score is probably "commercial use". Do not ship these instruments without a licence. Safer starting set: free or open instruments, with the clinic or its clinician choosing and holding the licence for any licensed instrument (to be checked with each owner).

---

## 5. Selling to a Quebec hospital vs a private clinic

### 5.1 Hospital (Santé Québec establishments)

| Step / barrier | What the sources say | Tier / URL |
|---|---|---|
| Open tender threshold | The public tender threshold is **139 000 $** from January 2026 (after 133 800 $ from January 2024). Notices are published on **SEAO**. Santé Québec and its establishments are covered; Santé Québec is a public body under art. 4(4) LCOP. The Treasury Board table ("indicative only, no official value") lists "santé et services sociaux" contracts among the exemptions of the trade agreements (ALEC, ACCQO, AECG), and says it includes Santé Québec and its establishments; the 139 000 $ tender threshold is stated separately by the AMP. That the threshold stays until 2027-12-31 was seen only in a search snippet about municipal bodies. | [opened] AMP order 2026-04: https://www.amp.quebec/sites/default/files/2026-07/ordonnance-2026-04-csbe.pdf ("139 000 $ en janvier 2026"); AMP order 2026-03: https://www.amp.quebec/sites/default/files/2026-05/ordonnance_2026-03_sante_quebec_chum.pdf (Santé Québec = organisme public, art. 4(4) LCOP); https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sous-secretariat-marches-publics/contrats-gouvernementaux/tab_synthese_internet_RSSS.pdf (Version 19, 2026-01-01). [snippet] for the 2027-12-31 date. |
| Below the threshold | Contracts under the threshold can be awarded by invitation or directly (gré à gré). The AMP order 2026-04 says the CSBE awarded more than 80 professional-service contracts since 2022 without public or invitation tender. Santé Québec has a framework acquisition policy with separate sections for contracts under and over the threshold (the Nov 2024 date was not re-found). | [opened] AMP order 2026-04 (above) for the first two sentences; [snippet] for the Santé Québec policy (Outaouais copy, not opened). |
| Splitting contracts | The AMP ordered the Commissaire à la santé et au bien-être (not Santé Québec) to terminate a contract (order 2026-04). It found repeated direct awards at amounts "tout près des seuils" and concluded the CSBE had created a situation of "fractionnement" of contracts. A separate AMP finding about the SAAQ cutting an amendment's value to about 10 % of a framework contract was seen only as a snippet. | [opened] order 2026-04 (URL above); [snippet] SAAQ case. |
| Direct award above threshold | Santé Québec's CHUM published a notice of intention on SEAO (10 March 2026) and invited interested firms to show interest; the AMP ordered the CHUM not to go ahead with that direct award (order 2026-03). The order says public tender is the norm and direct award the exception. | [opened] order 2026-03 (URL above). |
| Supplier registry | Not found. No sign-up registry for suppliers was found. Buying is by tender notice or by invitation. | |
| **Certification (TGV)** | Certification by the Santé Québec Bureau de certification is **mandatory** when the product "does ANY of": (a) collects/keeps/uses/changes/communicates/destroys RSSS health information; or (b) is linked or will be linked to a common-interest information asset; or (c) is deployed in more than one establishment with web access. The three conditions are joined by "ou". Vendor pays; costs non-refundable; no amounts published. Steps: 1-6 weeks preparation with the Bureau, then ~30 business days of external audit, then monitoring. Valid 5 years, renewable yearly after review of a self-declaration form. The page text says certification stays valid "tant qu'il n'y a pas eu de changements" to the application or to the information systems (so it lapses after changes, by implication). The page names the TGV, the self-declaration form and a verification-planning PDF; a list of other documents (confidentiality undertaking, Revenu Québec attestation, probity attestation) was NOT on the page and is removed. | [opened] https://www.quebec.ca/sante/professionnels/certification-produits-services-technologiques/a-propos |
| Innovation entry: Bureau de l'innovation (BI) | Path: (1) short referral form by e-mail, BI checks technological maturity (TRL), added value, Health Canada approval, lobby registry and business registry registration, RSSS eligibility. About 10 business days. Less mature solutions are redirected to incubators/accelerators. (2) formal support request; analysis of relevance, market, technical, capacity, investment, profitability; INESSS may be consulted. (3) real-world testing ("tests en milieu réel de soins") or "conditional implementation strategy toward a potential acquisition". The page does not say who decides, who pays, or that a pilot leads to a purchase. No tender is mentioned. | [opened] https://www.quebec.ca/sante/professionnels/bureau-innovation-sante-services-sociaux/cheminement-projet-innovation |
| BI company criteria (older calls) | These criteria are for the "Vitrine d'innovations en santé" calls (home support, maisons des aînés). Legally constituted under Quebec or Canadian law and in the REQ; head office and most jobs/activities in Quebec; developed the technology and holds all or part of the IP; registered in **Carrefour Lobby Québec** (the page says all organisations that want to work with the BI must register); technology "sur le point d'être commercialisée" (a description of the projects targeted, not a formal test). All three calls on that page were **closed** (home-support deadline 2023-04-10; page last updated 2024-12-10). The fund "Propulsion santé" accepts applications from network establishments only, not companies. | [opened] https://www.quebec.ca/sante/professionnels/bureau-innovation-sante-services-sociaux/proposer-innovation |
| Forms: standard-form digitisation | Needs MSSS authorisation through the CSPQ, fee possible (section 2.2). | [opened] 17-950-01W |
| Hospital reality for this product | Hospitals use their own pre-op questionnaires (DT1607, RE1287) and the AH forms on paper/PDF. A tool that replaces them touches the DSN decision, EMR integration and the certification. | [estimate] |

[estimate] Honest reading for a pre-revenue, owner-only company: a hospital sale is **not a near-term channel**. Reasons: certification mandatory for anything that handles health information (cost unpublished, external audit), no partner clinic, no employees, BI calls closed, and procurement above 139 000 $ goes through public tender. A hospital contract below the threshold exists in principle but the splitting rules and Santé Québec policy limit tricks. A Montreal hospital department could still try a below-threshold pilot, but certification would still be asked [estimate, to confirm with the Bureau: certification@sante.quebec].

Correction to an earlier journal line: the 2026-11-27 note said certification applies when the product handles RSSS information AND links to a shared asset or is multi-establishment. The page read today lists three alternatives joined by "ou", so handling RSSS information alone triggers it. Whether a product bought by one private clinic is in scope is still unclear (the 2013 rule note says private clinics only for DSQ-linked assets; not re-verified now).

### 5.2 Private clinic

| Point | Fact | Tier / URL |
|---|---|---|
| No tender | A private clinic buys like any business. Not a public body, so no SEAO. | [estimate] |
| EMR is the centre of the clinic | The MSSS page for the PQADMÉS programme (EMR adoption in specialty care) lists these EMR solutions eligible for the programme's funding: Cliniciel, INFO-DATA (Ofys), MEDFAR (MYLE Santé), MediSolution (MobileMed), OMNIMED, Tecksoft (EyeVu), TELUS (Medesync). Page last updated 26 November 2026. The page text read does not say "recommended" or "certified". For GMFs the goal is one EMR per GMF [snippet, Collège des médecins document]. | [opened] https://www.quebec.ca/sante/professionnels/programme-quebecois-adhesion-dossiers-medicaux-electroniques-en-specialite/liste-fournisseurs-dme |
| What an add-on must do | Clinics expect forms to end up in their EMR. Telus Pomelo and Ocean sell this ("feeds the medical record"). Omnimed sends forms before the visit. | [opened] Pomelo page; [snippet] Omnimed. |
| Pricing and buyer | Not found for any of these vendors. | |

Existing journal facts still apply: no government integration to plan on, DSQ access closed to a software vendor, fax stays.

---

## 6. Product implications: builder, PDF, signatures, what must not be altered

### 6.1 Legal facts about consent forms and signatures

| Fact | Tier / URL |
|---|---|
| Collège des médecins + Barreau guide "Le médecin et le consentement aux soins" (document de référence 09/2018, front page says "being revised, Sept 2023"; a 2023 update exists per search snippet, not opened). Care **not required** by the state of health needs **written** consent (C.c.Q. art. 24). Care **required** by health needs has no required form (art. 11), consent can be withdrawn by any means, even verbally. The "Règlement sur l'organisation et l'administration des établissements" (art. 52.1 for surgery and anaesthesia; art. 53 al. 22 for photographs, films and recordings) extends written consent to those acts in establishments. Art. 24 al. 1 C.c.Q. also covers alienation of a body part and research that may harm integrity. | [opened] https://cms.cmq.org/files/documents/Guides/p-1-2018-09-11-fr-medecin-consentement-aux-soins-1.pdf (section 2.3.4; the default text extraction of this 79-page PDF is incomplete, use plain `pdftotext` without `-layout`) |
| "The signed form must not be confused with consent itself. The form may be necessary but is never sufficient." The doctor should note in the record what was explained, risks discussed, questions asked, and put a copy of the documentation used in the record. | [opened] same, section 2.3.4 |
| Quebec law (LCCJTI, C-1.1, art. 39): the link between a person and a document may be established by the person's signature, which may be affixed by any process that meets C.c.Q. art. 2827; a signature on a technology-based document can be set up against the person if the document's integrity is ensured and the link between signature and document was established at signing and has since been maintained. | [opened] https://www.legisquebec.gouv.qc.ca/en/document/cs/C-1.1 (English text, via curl with a browser user agent) |
| End-of-life: written consent by a form prescribed by the minister for continuous palliative sedation (Loi concernant les soins de fin de vie art. 24) and for the request for medical aid in dying (art. 26 al. 2). | [opened] CMQ guide, section 2.3.4. |
| The MSSS form notice AH-110 N.B.: check that signers are authorised (curator, holder of parental authority) and state in what capacity they sign. | [opened] AH-110 copy. |
| The CMQ itself requires a **hand signature** on its own third-party-communication consent form ("Signature (à la main, obligatoire)"). That is the CMQ's own administrative form, not a rule for clinics. | [opened] https://cms.cmq.org/files/documents/Proteger-public/form-consent-comm-renseign-perso-fr.pdf |
| Whether an e-signature on a surgical consent form is accepted by Quebec hospitals, and on which product: **not found**. | |

### 6.2 What follows for the product

Design rules we can state now (each says its basis):

1. **Two kinds of form, kept apart.** (a) Clinic-owned forms (registration, history, pre-op questionnaire, e-mail/SMS consent): the clinic defines them; we provide a builder. (b) Third-party or official forms (AH-xxx, CNESST, SAAQ, RAMQ, insurer): the issuer defines them; we must **not** let a user edit the wording, fields or order. We hold a locked template with its code and revision date. Basis: sections 2.2 and 6.1. [estimate for the product choice]
2. **The "are you sure?" behaviour the owner asked for.** When a clinic form is built to look like, or is given the code of, an official form but does not match it, the builder says it does not seem to match the official template and shows the differences. The clinic can still go ahead: it must tick an explicit confirmation, a reason is stored, the form is stamped "clinic version, not the official form", and the action is audited. We never silently print a modified form as if it were the official one. Basis: AH forms are copyrighted and standardised, vendors must respect content and form (17-950-02W s. 3.4, opened). Whether a private clinic is bound at all: **not found**, so the override must exist.
3. **Official-form revision tracking.** Store form code (e.g. AH-110 DT9059), revision (e.g. rév. 2025-01), source URL and date checked. A warning appears when a newer revision exists. Basis: the AH-110 copy found shows "rév. 2025-01" [opened]; the 2017 MSSS text says a standard form may be revised at most once a year.
4. **PDF output that matches the official layout.** Do not redraw an official form. Fill the official PDF's fields (overlay on the original PDF, AcroForm if present) and keep the original unaltered. The MSSS publishes static and dynamic versions [opened 17-950-01W s. 6.4], but reuse for a vendor product needs MSSS/CSPQ authorisation (s. 6.5, fee possible, amount not found). Until a written authorisation exists, for AH forms we can only generate a clinic-owned equivalent labelled as such, or print a blank official PDF the clinic downloaded itself. [estimate]
5. **Signatures.** Store: the signed PDF (or a hash of it and the exact text version shown), signer identity as stated by staff, capacity (patient, parent/tutor, curator, mandatary), witness, counter-signing physician, timestamp, device type. Keep the link between signature and document intact (LCCJTI art. 39 reading). The AH-110 layout has a patient line and a witness line per section, plus a counter-signing physician/dentist on the surgery, sterilising-surgery and anaesthesia sections, so the model needs up to three signers per consent. For 14-17 year olds the patient signs their own consent for care (see existing journal: minors 14+). The signature proves agreement, not informed consent: provide a field for the clinician's note of what was explained, as the CMQ guide recommends. [opened + estimate]
6. **Consent to care vs consent to communicate.** Surgery and anaesthesia consents need a written form in establishments (regulation art. 52.1, via the CMQ guide). A clinic-level written consent to e-mail/SMS is our own product rule already (contact consent). Keep them separate objects.
7. **PROMs.** Use clinic-owned or free instruments in the builder by default. For EQ-5D-5L and Oxford scores, require the clinic to supply its licence reference; CIHI's sub-licence does not cover commercial vendors. [opened CIHI + snippet EQ-5D]
8. **Standards.** Store questionnaires as FHIR Questionnaire / QuestionnaireResponse (state R4 or R5 explicitly; SDC 4.0.0 is on R4), keep `linkId` stable, support enableWhen, and carry LOINC codes only where the clinic has chosen an instrument that has them. Use SDC `$extract`-style Observation output as the later export path. [opened]
9. **Form library.** Ship a small, French-first starter library with a visible "placeholder, not clinically validated" flag, since clinical content is placeholder until a clinician signs. Look at the two hospital pre-op questionnaires only as structure examples (yes/no/not sure by system); do not copy their text, which is the institution's. [opened + our hard rule]
10. **Versioning.** Every form version is immutable once a patient has answered it. A change makes a new version. The patient's answer is kept with the version it was answered on.

### 6.3 What must not be altered (checklist for the builder)

- Official-form wording, field set and order, the form code and revision line, the footer "DOSSIER DE L'USAGER".
- The signer roles that the form defines (e.g. witness and counter-signatory in AH-110).
- Anything on an end-of-life form (ministerial prescribed form).
- Third-party forms for CNESST, SAAQ, RAMQ and insurers (the CNESST/SAAQ form numbers and current versions were not confirmed, see Fact-check).
- Any PROM instrument's items and scoring.

---

## Fact-check (2026-11-30)

Method: every [opened] claim was re-opened (PDFs with curl + pdftotext, pages with WebFetch, C-1.1 with curl) and compared with the text. Ten important [snippet] claims were searched again. Scratch folder: `ffc-forms-0930`.

### What I changed

| # | Section | Was | Now |
|---|---|---|---|
| 1 | 1.1 AH-110 | "7 parts", counter-signature on the form in general | Cover index lists 7 entries but the body has 8 numbered sections (adds blood sample after accidental exposure). Counter-signature only on surgery, sterilising surgery, anaesthesia. |
| 2 | 1.1 CHU de Québec DT1607 | "FR + EN", "history by system" implied yes/no/not sure | The opened copy is English. Yes/no by system, with no "not sure". The "not sure" column exists only in the Montérégie-Est form. The key-point sentence was corrected. |
| 3 | 1.1 Montérégie RE1287 | E-mail return address implied present | The e-mail address is a blank the clinic fills in. |
| 4 | 1.1 AH-216/223/253/896 | Codes and descriptions from snippets | Kept as [snippet] with revision warnings (2004-10 and 2014-02 versions seen). AH-896 not re-found: marked unverified. |
| 5 | 2.1 CNFDU | Members "a hospital archives office"; policy "wants mandatory (circular 2014-022)" | Members listed as in s. 7.4.1 (CMQ, FMSQ, FMOQ, AGISQ, OIIQ, 4 MSSS). Mandatory use is a stated objective that the circular supports, not a rule. |
| 6 | 2.1 | Retention note from an archives guide | Deleted: no source URL. |
| 7 | 3 Omnimed | "Help Center says admin centre can send forms before an appointment" | Downgraded: only search text; the pages still 404. Portal login absence is undated. The "Jan 2022" tools PDF was not re-found (a Feb 2023 one appeared). |
| 8 | 3 Telus Pomelo, Ocean | Paraphrases | Replaced by what the pages say. Ocean features other than the library page stay [snippet]. |
| 9 | 3 DSN | "Board approved rollout" | The article does not mention a board. It says the premier gave the green light after asking for privacy guarantees. Added the $600 M dispute. |
| 10 | 4.1 FHIR page | `enableWhenExpression` and the full item-type list as read on the page | The page text read only mentions `enableWhenExpression` as an extension and truncates the type list. Claims removed. |
| 11 | 4.1 SDC $populate/$extract | [snippet] with URLs | Pages are JavaScript shells here. Kept [snippet], URLs no longer presented as read. |
| 12 | 4.1 LOINC, EQ-5D | Details beyond the snippets | Re-worded to what search results actually said. Still [snippet]. |
| 13 | 5.1 Tender threshold | 139 000 $ source mixed with "trade-agreement exempt" wording and "[snippet from AMP rulings]" | Now [opened]: AMP orders 2026-03 and 2026-04 give 139 000 $ (Jan 2026) and say Santé Québec is a public body (LCOP art. 4(4)). The Treasury Board table lists health and social services among trade-agreement exemptions. The 2027-12-31 date stays [snippet]. |
| 14 | 5.1 Splitting | "AMP ordered a direct-award contract cancelled for splitting" implied for Santé Québec | The opened order 2026-04 concerns the Commissaire à la santé et au bien-être, not Santé Québec. The CHUM order 2026-03 is a different matter (AMP ordered the CHUM not to proceed with a direct award). |
| 15 | 5.1 Certification | Document list (confidentiality undertaking, Revenu Québec attestation, probity attestation); "invalid once the product changes" | Not on the page: removed. The page says the certification stays valid while no changes occur. "Annual renewal after a self-declaration" kept. The three "ou" triggers, costs, 1-6 weeks, 30 business days and 5 years were confirmed word by word. |
| 16 | 5.1 BI criteria | Presented as general criteria | They belong to the Vitrine calls on that page; "technology near market" is a description, not a test; page last updated 2024-12-10. |
| 17 | 5.2 PQADMÉS | "MSSS recommends listed certified EMR vendors" | The page lists programme-eligible solutions. The words "recommends" and "certified" are not on it. The "What this means" bullet was changed too. |
| 18 | 6.1 CMQ guide | "RLRSSS-type" regulation label; art. 24 as only "care not required" | Regulation named correctly (art. 52.1 and art. 53 al. 22); art. 24 al. 1 also covers body-part alienation and research. End-of-life forms tied to LSFV art. 24 and 26 al. 2. Note: pdftotext -layout cut the section out; plain pdftotext shows it. |
| 19 | 6.1 e-signature | [snippet] | Now [opened]: C-1.1 art. 39 text read in English on legisquebec. |
| 20 | 6.2 point 5 | "three signers per consent" | Up to three, only for surgery, sterilising surgery and anaesthesia. |
| 21 | 6.2 point 3 | "the 2018 copy is still circulating" | Deleted: no source. |
| 22 | 1.2 CNESST, SAAQ | Form number 1936 (2021-06), "patient pays the doctor" | Number removed (not re-found). SAAQ driver report: driver pays (snippet). LATMP art. 199 and 202 roles added (snippet). |

### Confirmed word by word [opened]

AH-110 footer "rév. 2025-01" and N.B. on signers; CHU DT1607 (5 pages, BMI/BP/pulse/saturation, faxes per site); Montérégie RE1287 (6 pages, 2025/09/19, fields listed); CHUM sheet (half a day, surgeon decides tests, results valid about 6 months); 17-950-01W s. 6.5 (CSPQ route, "Des frais pourront être exigés", N.B. applicant pays authorisation fee) and revision once per year; 17-950-02W s. 3.4 and copyright block; CMQ guide (art. 24, art. 11, "never sufficient", revision notice Sept 2023); CMQ form "à la main, obligatoire"; certification triggers, costs, steps; BI path steps; PQADMÉS list of 7 vendors; CIHI PROMs page (instruments, provinces, licence); SDC 4.0.0 on R4 4.0.1; FHIR R5 page (maturity 5, Trial Use, operators, all/any).

### Stays unverified (no primary source opened)

- RAMQ pre-op documents (ramq.gouv.qc.ca is 403).
- CNESST and SAAQ current forms and form numbers; LATMP art. 202 ten-day rule (older guide only).
- Omnimed forms-before-visit and portal status; Ocean's Quebec footprint; Phreesia in Quebec (still no trace in a second search).
- SDC `$populate` and `$extract` page text; CA Core+ and Santé Québec FHIR use; LOINC licence page (403); EQ-5D licence text and fees; Oxford score licence.
- Santé Québec acquisition policy text; the 2027-12-31 threshold date; SAAQ amendment-splitting case.
- Whether circular 2014-022 is still in force; whether the 2017 MSSS form process still applies after Santé Québec's creation; the CSPQ fee amount.
- Whether a private clinic may reuse AH wording; whether hospitals accept e-signatures on surgical consents.

## What this means for us

- Forms in hospitals are split in two: MSSS-standard AH forms (AH-110 consent, rév. 2025-01 on the copy found) and **institution-defined** pre-op questionnaires (CHU de Québec DT1607, CISSS Montérégie-Est RE1287). We cannot assume one provincial pre-op form exists.
- Digitising an AH form as a vendor needs MSSS permission through the CSPQ and a possible fee (amount not found). Do not reproduce AH forms in the product until we have it in writing.
- Build a clear split between locked official templates and editable clinic forms, and make the builder warn with "this does not match the official form, are you sure?" with an audited override, as the owner asked.
- Hospitals are not a near-term market for a pre-revenue owner-only company: certification is mandatory if the product handles health information (any one of three triggers), the vendor pays, and public tender applies above 139 000 $. The Bureau de l'innovation path exists but all calls on the page read were closed.
- Private clinics are the real channel. They buy like any business, but forms must land in their EMR (Omnimed, Telus Medesync, Cliniciel, etc. are on the MSSS PQADMÉS list of programme-eligible EMRs), so plan PDF + FHIR export, not deep integration.
- A written consent form is required in law for care not required by health (C.c.Q. art. 24) and, in establishments, for surgery, anaesthesia and photographs. The signed form is never proof of informed consent; add a clinician note field.
- Electronic signatures are valid in Quebec if the document's integrity and link to the signer are kept. Whether hospitals accept them on surgical consent: not found.
- PROMs: EQ-5D-5L and Oxford scores are licensed; CIHI's sub-licence is for hospitals' routine care, not vendors. Start with free instruments or make the clinic hold the licence.
- The earlier journal note on certification said "AND"; the Bureau page lists three alternative triggers. Ask the Bureau in writing before deciding anything.
- Competitors on forms: Ocean (Canada-wide, form builder, 5 000+ forms, Quebec footprint unknown), Omnimed and Telus (EMR-native), Telus Pomelo. Phreesia: no Quebec trace found. Our gap is French-first, patient-facing, plus aftercare, working beside any EMR.

## Open questions for the owner

1. Do you want a first partner clinic to be a surgery clinic that uses its own pre-op questionnaire? That would give us a real form to build and a clinician to validate it.
2. Is it acceptable that we do NOT reproduce AH forms until the MSSS/CSPQ answers? Should we write to them (and to certification@sante.quebec) now?
3. Who is the clinician or privacy officer who will validate the starter forms and the consent wording?
4. Should electronic signature be in the first release, or only "print, sign on paper, scan"?
5. Which EMR does the first clinic use? That sets the export format.
6. Which PROMs does the clinic want? Do they already hold licences?
7. Do you accept the "are you sure / override with reason" rule exactly as written in 6.2 point 2?
