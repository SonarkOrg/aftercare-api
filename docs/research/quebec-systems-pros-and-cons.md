# Systems used in Quebec: pros and cons (research record)

Date: 2026-11-30. Goal: know what clinics and hospitals in Quebec already use, what is good and bad about each, so we can try to do better. No code touched.

## 1. How to read this

Every fact line ends with a label and a URL. The label says how sure we are.

- [confirmed] = an independent checker re-opened the source and it matches. If the checker corrected the claim, this file uses the corrected text.
- [opened, not re-checked] = the researcher opened the page and read it. The checker did not look at this exact claim.
- [snippet] = search-result text only. The page was not opened.
- [unverified, snippet only] = the checker tried to open it and could not. Kept only because it matters. Do not use it alone for a decision.
- [estimate] = our own reasoning, not a sourced fact.

Who says it is written in the line: vendor, user review, press, government, independent. A vendor claim is never written as a fact. "X says ..." means the vendor said it.

Method: five research passes by group (Omnimed, TELUS, MEDFAR, other EMRs, booking and government, hospitals, add-ons and private tools). A second checker then re-opened the sources. Where the checker disagreed, the checker wins. Claims the checker marked "not supported" are dropped. Claims the checker could not open are dropped unless they matter.

Limits:
- Almost no independent user reviews were reachable. Capterra, G2, GetApp and Software Advice answered 403 for every fetch. Trustpilot pages for GOrendezvous and Medimap have zero reviews. "No weakness found in a real source" is not praise. It means the sources did not reach one.
- Most feature facts come from vendor marketing pages.
- Prices are given only when seen. Most are not published.
- Numbers for clinic counts are vendor figures unless stated.
- 40 systems are covered. Four checker verdicts were "not supported" and those claims are dropped. Twenty-one claims the checker could not open were also dropped (list in section 7).

---

## 2. Summary table

| System | Who uses it | What it does at the desk or for the patient | Biggest strength | Biggest weakness | Price |
|---|---|---|---|---|---|
| Omnimed (EMR + kiosk) | Quebec clinics and GMF; vendor says 250 institutions | EMR, fax, kiosk that reads the RAMQ card and puts the patient in the waiting room | Kiosk is built for the Quebec card and has a staff exception list (vendor) | No patient portal or questionnaires on its product page; booking goes to partners | Kiosk 4499 $ + 25 $/month; EMR licence not found |
| Medesync (TELUS) | Quebec clinics | EMR with card barcode scan, calendar, pre-visit questionnaires, kiosks as add-on | Many Quebec connections claimed (RAMQ B2B, DSQ, RVSQ) by TELUS | Patient tools are listed as separate add-ons; only 2 weak snippet reviews | Not published |
| KinLogix (TELUS) | Quebec clinics, once the biggest cloud EMR | EMR | Was 36 % of Quebec EMR market in 2012 (TELUS release) | TELUS no longer names it on its clinic page; status unclear | Not found |
| PS Suite (TELUS) | Ontario, Alberta, New Brunswick | EMR | TELUS says it keeps investing | No sign it is sold in Quebec | Not found |
| Pomelo (TELUS) | Clinics on TELUS and other EMRs | Online booking, reminders, messaging, intake forms | Writes back to the EMR in real time (vendor) | Bought out of insolvency in 2021; no Quebec statement on its page | Quote only |
| TELUS EMR Mobile | TELUS EMR users | Phone access to the EMR | Free for TELUS EMR users (vendor) | No app-store review found | Free |
| MEDFAR MYLE | Quebec GMF and clinics; vendor claims 15,000+ professionals | EMR, kiosk, portal with booking, SMS/e-mail reminders, new MYLE Health app | Full stack from one vendor (vendor) | Form and questionnaire builder requested by users since 2022 (vendor idea board) | Not published |
| Chronometriq / Health Myself (Pomelo Health, old) | Quebec and Ontario clinics until 2021 | Booking, reminders, virtual waiting room | 500+ clinics integrated (press 2020) | Insolvent in October 2021 | Not found |
| Ofys | Quebec clinics | EMR, arrival kiosk, patient and symptom questionnaires, Sofy portal | Features listed on one page (vendor) | No depth, price, hosting or review found | Not found |
| Cliniciel | Quebec clinics | Web EMR, online booking, follow-up | Customisable forms (vendor) | Fewer government-tested connections than four peers | Not published |
| MobileMed | Quebec clinics | EMR | Certified (government table) | Vendor page given by the ministry says nothing about it | Not found |
| EyeVu (Tecksoft) | Eye-care clinics, 700 in Canada (vendor) | Specialised eye EMR, automated confirmations | Device connections (vendor) | No dedicated patient portal on its page | Not published |
| Dossier Santé Biron | Unknown | Specialised EMR | Newest certification in the table (2025-12-11) | Nothing else found | Not found |
| Purkinje Dossier / LeoMed | Hospitals | Hospital records, cloud care beyond hospital | Quebec-based (vendor) | Not on the clinic EMR lists | Not found |
| RVSQ | Patients with RAMQ card, clinics | Free government booking with reminders | Free to patients (government) | Needs a RAMQ card; cancel on the same channel used to book | Free to patients |
| Clic Santé | Public vaccination, tests, private clinics | Booking portal | Handled 365,000 bookings in one day (Google blog) | About 70 % of services are in private clinics (La Presse via Noovo) | Not found; 77 M$ government investment (Noovo) |
| Bonjour-santé | Patients; clinics through Hub | Search and booking | Optional membership with extra services (vendor) | Class action authorised in 2021 over fees for insured services | Optional membership, price not found |
| PetalMD | Quebec clinics | Online booking | Press says it configured the RVSQ portal (single source) | No review found | Not found |
| GAP | Patients on the family-doctor waiting list | Phone and web entry to first-line care | Answers a real need (government review summary, snippet) | Opposition says 30 % of requests end with no slot in one region | Free to patients |
| Navig / Votre Santé | GMF receptionists; Santé Québec portal | Triage questions at the desk | 13 to 18 % of requests redirected (vendor) | Receptionists at one GMF say calls take longer | 20.6 M$ over four years (press) |
| Carnet santé Québec | Patients 14+ with RAMQ card | Results, medication list, access log, trusted person | Shows who looked at your file (government) | 30-day delay on lab and imaging data | Free |
| DSN (Epic) | Two hospital networks, since 2026-05-09 | Hospital record | Instant history (Epic post, vendor) | Login problems at launch; large cost | 100 M$ per year running cost (press) |
| Cristal-Net | Hospitals and CISSS | Hospital record | Co-developed by a Quebec hospital | No recent complaint or price found | Not found |
| Oacis (TELUS) | CHUM, Jewish General, Lakeshore | Hospital record | One central store, one login (vendor) | Each hospital runs its own version (unverified snippet) | Not found |
| DSQ and Visualiseur | Clinicians and patients | Shared provincial record | Province-wide labs and imaging | Holds only part of the local file | Not found |
| eClinibase (LGI) | Quebec health establishments | Patient index, appointments, kiosks | Vendor says 80 % of establishments use it | Only vendor sources | Not found |
| Opal (MUHC) | MUHC patients | Results, notes, questionnaires, virtual check-in | Free app from a research institute | Few ratings; login complaints | Free to patients |
| SeamlessMD | Montreal Heart Institute (snippet) | Pre- and post-surgery check-ins | Closest to our follow-up idea | Quebec use not confirmed as current | Not found |
| LeoMed telecare | CHUM trial | Outpatient surgery follow-up | Randomised trial of about 1,000 patients | Results not found | Not found |
| Aetonix | HEC project | Ambulatory surgery education app | Not confirmed | Page not opened | Not found |
| Jane | Allied-health clinics across Canada | Booking, intake, portal | Prices published | No French or hosting statement found | From 59 USD/month |
| GOrendezvous | Quebec private and allied-health practices | Booking and reminders | French and English, Canadian SMS included | Hosting place not stated | From 59 $/month |
| Cliniconex | Mostly Ontario | Voice, text, e-mail reminders | Reply C to confirm (vendor) | No French or Quebec statement | Not found |
| OceanMD | Clinics via EMR integration | Kiosk, forms, e-referral | Kiosk updates the EMR schedule (vendor) | No Quebec use found | Quote only |
| Clinicmaster | Allied-health clinics, Montreal vendor | Practice management and portal | Says it follows Quebec Law 25 (vendor) | Reviewers say limited customisation | Not published |
| Medimap | Patients of walk-in clinics | Wait-time listing | Public wait times | Wait times depend on clinics updating them (vendor admits) | Not found |
| Tap Medical | Quebec HUB booking vendor | Patient engagement | One of three HUB vendors (vendor) | Page has no features beyond engagement | Not found |
| Phreesia | No Quebec clinic found | Check-in and intake | Vendor says 85 % self check-in | No Canadian deployment found | Not found |
| TELUS Mikata kiosk | Medesync clinics | Kiosk add-on | Waiting-room management (vendor) | No price, French or Quebec statement | Not found |
| Maple | Private-pay patients in Quebec | Virtual care | Outside RAMQ | Not a clinic desk tool | 95 $/month or 210 $/visit |

---

## 3. Systems by group

### 3.1 Omnimed

#### Omnimed (EMR and kiosk)

**What it is**
- Omnimed says it was founded in 1984 as Caduceus by a family doctor, Dr. Jean Boilard. [confirmed] https://omnimed.com/en/entreprise
- Omnimed says it has 250 active institutions and about 2.6 million active patient records in the last year. These are vendor figures, not market share. [confirmed] https://omnimed.com/en/entreprise
- Omnimed says its EMR is 100 % web and can send faxes from the EMR. [confirmed] https://omnimed.com/produit?hsLang=en
- Omnimed says it is the only Quebec vendor with a "1 patient, 1 record" model. This is a self-claim. [confirmed] https://www.omnimed.com/en-ca/fr/infopatient

**Strengths**
- Omnimed's brochure says the kiosk reads the RAMQ card with an optical reader and recognises the patient. [confirmed] https://www.omnimed.com/hubfs/Mat%C3%A9riel%20design/omnimed_brochure_commande%20borne%202025.pdf
- The brochure says staff can flag in advance patients who must go to reception, and the kiosk supports several waiting rooms by activity or provider. [confirmed] https://www.omnimed.com/hubfs/Mat%C3%A9riel%20design/omnimed_brochure_commande%20borne%202025.pdf
- The brochure says the patient can check contact details at check-in. The brochure also says staff see kiosk registrations and errors live. The checker confirmed the contact-details part only. [confirmed for contact details, opened not re-checked for the live staff view] https://www.omnimed.com/hubfs/Mat%C3%A9riel%20design/omnimed_brochure_commande%20borne%202025.pdf
- The brochure says the kiosk is built and assembled in Quebec, delivered pre-configured in 30 to 60 days, with no maintenance or update work for the clinic. [confirmed] https://www.omnimed.com/hubfs/Mat%C3%A9riel%20design/omnimed_brochure_commande%20borne%202025.pdf
- Omnimed says all actions in patient records are documented and traceable, and that patients can get results follow-up by secure e-mail or SMS. [confirmed] https://www.omnimed.com/en-ca/fr/infopatient
- The status page showed all systems working on 2026-11-30 and listed no past incident. It tracks lab results, online appointments, SMS and e-mail, fax, SAFIR, CNESST, RAMQ and PrescribeIT. [confirmed] https://status.omnimed.com/?lang=en
- The Quebec ministry PQADMÉS vendor page names OMNIMED among vendors it recommends (see section 3.4). Omnimed's own page states a specialist subsidy of up to 2,200 $ per year for the licence. [confirmed] https://www.omnimed.com/en/pqadmés-0

**Weaknesses and complaints**
- Omnimed's product page lists secure e-mail to the patient and booking partners (Bonjour Santé, Pomelo, CTRL, PetalMD, Omnidesk, RVSQ, Tap) but shows no patient portal and no questionnaires. The idea that booking is handed to partners is the researcher's reading. [confirmed for the page content] https://omnimed.com/produit?hsLang=en
- The brochure says the kiosk is "connected to the Omnimed EMR". Whether it can work with another EMR is not stated. This is a question to ask Omnimed, not a sourced weakness. [confirmed, corrected] https://www.omnimed.com/hubfs/Mat%C3%A9riel%20design/omnimed_brochure_commande%20borne%202025.pdf
- The brochure says the wireless internet needed for the kiosk is not in the package. [confirmed] https://www.omnimed.com/hubfs/Mat%C3%A9riel%20design/omnimed_brochure_commande%20borne%202025.pdf
- Omnimed's services policy (dated 2023-03-10) says: an unpaid client gets no service, invoices are payable in full with no instalments. [confirmed] https://www.omnimed.com/hubfs/OMNIMED%20-%20Politique%20des%20services%20facturables-2.pdf
- The same policy says that when a physician leaves for another EMR vendor, extraction is quoted by scope and capped at 500 $ per user for two extractions, tests, validation and support. Group discounts are 25 % for 2 to 10 users, 40 % for 11 to 25, 50 % above 25. A full-client departure is billed per connection site under the contract. The checker calls this a modest, capped cost, not a lock-in wall. [confirmed, corrected] https://www.omnimed.com/hubfs/OMNIMED%20-%20Politique%20des%20services%20facturables-2.pdf
- No independent user review of Omnimed was found. Capterra and G2 hits for "OmniMD" are a different US product. This is not evidence of no problems. [opened, not re-checked] https://omnimed.com/entreprise

**Price**
- Kiosk: 4499 $ + taxes for the hardware, 25 $ + taxes per month for the software, 275 $ + taxes for transport. The monthly fee is added to the clinic's Omnimed licence invoice. [confirmed] https://www.omnimed.com/hubfs/Mat%C3%A9riel%20design/omnimed_brochure_commande%20borne%202025.pdf
- Omnimed bills services at 150 $ per hour, minimum 30 minutes, in 15-minute blocks (policy dated 2023). A flat 65 $ travel fee applies within 25 km of Laval, Sherbrooke, Montréal or Québec. [confirmed] https://www.omnimed.com/hubfs/OMNIMED%20-%20Politique%20des%20services%20facturables-2.pdf

**Integrations and certification**
- The ministry PQADMÉS vendor list includes OMNIMED with no product name. [confirmed] https://www.quebec.ca/sante/professionnels/programme-quebecois-adhesion-dossiers-medicaux-electroniques-en-specialite/liste-fournisseurs-dme
- The Santé Québec certification table (Nov 2026) shows OMNIMED (Omnimed.com Inc.) version 10.29.x certified 2023-12-21, with the most interoperability marks of the six general EMRs. [confirmed] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf
- A snippet of an Omnimed help page says clinics using Bonjour-santé tools can sync patient index and appointments from Omnimed. The page was 404 when opened. [unverified, snippet only] https://omnimed.com/en/aide/omnimed-and-bonjour-santé-working-together-to-facilitate-access-to-health-care

**Not found**
- Independent reviews, outage history, privacy incidents or CAI decisions, per-physician licence price, hosting location, market share, FMOQ or FMSQ statements, a patient portal, pre-visit questionnaires and automated reminders as Omnimed features, and the help pages on kiosk statuses and partners (404).

### 3.2 TELUS Health

#### Medesync

**What it is**
- The ministry migration document lists seven certified Quebec EMRs: KinLogix, Médesync, MobileMed, MYLE, Ofys, Omnimed, Toubib. Medesync and KinLogix are both supplied by Telus Santé. [confirmed] https://publications.msss.gouv.qc.ca/msss/fichiers/2024/24-715-33W.pdf
- TELUS says Medesync is 100 % web, hosted in Quebec, with 99.98 % up-time (calculated from total minutes available per month, so a vendor-defined figure) and data at a tier 3 centre. [confirmed] https://go.telushealth.com/hubfs/CHR%20assets/THS1739%20Medesync%20Brochure%202023%20EN%20V12%20(WEB).pdf
- The TELUS web page says Medesync is connected to RAMQ B2B for family-doctor registration and to the Quebec vaccination registry. It does not mention Quebec hosting, RVSQ, DSQ or labs. [confirmed] https://www.telus.com/en/health/health-professionals/clinics/medesync

**Strengths**
- TELUS says Medesync scans insurance-card barcodes at a kiosk or at reception, has a single-screen multi-clinician calendar, waitlist transfers, and pre-visit questionnaires on line or on tablets. [confirmed] https://www.telus.com/en/health/health-professionals/clinics/medesync
- The brochure says automated appointment confirmations go by e-mail, phone or text from the calendar. [opened, not re-checked] https://go.telushealth.com/hubfs/CHR%20assets/THS1739%20Medesync%20Brochure%202023%20EN%20V12%20(WEB).pdf
- TELUS says the brochure lists connections to APSS, CNESST, DSQ, RVSQ, SI-PMI, regional depots and private labs and radiology. Vendor claim only. [confirmed] https://go.telushealth.com/hubfs/CHR%20assets/THS1739%20Medesync%20Brochure%202023%20EN%20V12%20(WEB).pdf
- TELUS says TELUS EMR Mobile is a free app for TELUS EMR users, with records, calendar, photos, messaging and lab results. [confirmed] https://go.telushealth.com/hubfs/CHR%20assets/THS1739%20Medesync%20Brochure%202023%20EN%20V12%20(WEB).pdf

**Weaknesses and complaints**
- The brochure lists Pomelo, Virtual Visit, MedDialog, eRenewal, triage forms and patient check-in kiosks under "Add-on services". The brochure does not say they cost extra. The researcher's claim that this means "no single follow-up flow" was dropped by the checker. [confirmed that they are listed as add-ons] https://go.telushealth.com/hubfs/CHR%20assets/THS1739%20Medesync%20Brochure%202023%20EN%20V12%20(WEB).pdf
- A snippet of a Capterra page shows a 2.5 out of 5 score from 2 reviews, one saying login stopped working. Two reviews cannot be used to decide anything. [unverified, snippet only] https://www.capterra.ca/software/123407/medesync
- An earlier record of this repo quotes a Capterra reviewer saying the link between Medesync and the online booking software is not easy and technical support is hard to get (2 reviews only, low confidence). [snippet] https://www.capterra.fr/software/123407/medesync

**Price**
- No price is published. The Medesync page has no pricing text. [confirmed] https://www.telus.com/en/health/health-professionals/clinics/medesync
- TELUS says specialists can get a PQADMÉS incentive: 2,600 $ for change management plus up to 2,200 $ per year for 5 years to cover Medesync licence fees. Conditions: certified EMR licence, office practice at least 2 days a month, RAMQ services, good standing with the CMQ, and taking part in government EMR projects. The 2,200 $ is a cap on reimbursement, not the licence price. [confirmed, corrected] https://go.telushealth.com/en-ca/medesync-emr-pqadmes-specialist

**Integrations and certification**
- The Nov 2026 Santé Québec table shows Medesync (TELUS Solutions en santé Inc.) 9.24.x certified 2023-08-17, with 8 interoperability marks. [confirmed] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf
- The ministry migration procedure says moving from one EMR to another needs a request form sent to both vendors and the certification office, and the physician or clinic must say which data to move. [confirmed] https://publications.msss.gouv.qc.ca/msss/fichiers/2024/24-715-33W.pdf

**Not found**
- Price per physician, independent Quebec complaints (La Presse, Le Devoir, FMOQ, FMSQ), outage or privacy incident, end-of-life notice, Trustpilot or app-store text, readable review pages.

#### KinLogix

**What it is**
- TELUS bought KinLogix in October 2012. The press release then said KinLogix held 36 % of the Quebec EMR market, with 200+ clinics and 5,700+ professionals. These are 2012 figures, now outdated. [confirmed] https://www.newswire.ca/fr/news-releases/telus-acquiert-kinlogix-chef-de-file-des-dossiers-medicaux-electroniques-infonuagiques-au-quebec-510898511.html
- KinLogix is on the 2024 ministry migration list, supplier Telus Santé. [confirmed] https://publications.msss.gouv.qc.ca/msss/fichiers/2024/24-715-33W.pdf

**Strengths**
- No strength found in a real source beyond the 2012 market share above.

**Weaknesses and complaints**
- TELUS's French clinic page lists DCS, Med Access and PS Suite for physicians. KinLogix is not mentioned; Medesync appears only as an image filename. This is not an end-of-life notice, and the English Medesync page and the PQADMÉS page are still live. Weak evidence of status. [confirmed, corrected] https://www.telus.com/fr/health/health-professionals/clinics/
- The six general EMRs read in the Nov 2026 Santé Québec table do not include KinLogix. We read the list, we did not search for an absence note. [opened, not re-checked] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf

**Price**
- Not found.

**Integrations and certification**
- TELUS offers conversion help ("before, during and after the conversion") with no stated end-of-life. [confirmed] https://www.telus.com/fr/health/health-professionals/clinics/

**Not found**
- Any end-of-life or migration plan, current price or user count, physician reviews, incident or privacy decision.

#### PS Suite

**What it is**
- TELUS's French page lists provincial certifications for Ontario, Alberta and New Brunswick only. Quebec and RAMQ are not mentioned, and PS Suite is not on the ministry list of seven certified Quebec EMRs. Absence on a page is not proof it is not sold in Quebec. [confirmed] https://www.telus.com/fr/health/health-professionals/clinics/ps-suite
- TELUS says it keeps investing in PS Suite and offers data migration to TELUS Health. [confirmed] https://www.telus.com/fr/health/health-professionals/clinics/ps-suite

**Strengths, weaknesses, price**
- No strength found in a real source. No weakness found in a real source. Price not found.

**Not found**
- Any Quebec clinic using it, RAMQ billing in PS Suite, reviews in Quebec.

#### Pomelo (TELUS Health)

**What it is**
- TELUS says Pomelo adds online booking, reminders by SMS, voice or e-mail that patients can confirm or cancel, private encrypted two-way messaging, and custom forms sent before the visit. It says Pomelo creates or updates files in the EMR in real time. The page has no Quebec mention and no price. [confirmed] https://www.telus.com/en/health/health-professionals/clinics/emr-add-ons/pomelo
- The Medesync brochure lists group broadcast messages, patient updates of demographic data, post-appointment follow-up notifications and mobile check-in. [opened, not re-checked] https://go.telushealth.com/hubfs/CHR%20assets/THS1739%20Medesync%20Brochure%202023%20EN%20V12%20(WEB).pdf

**Strengths**
- TELUS says forms and data reach the EMR. That is the main selling point for clinics. [confirmed] https://www.telus.com/en/health/health-professionals/clinics/emr-add-ons/pomelo

**Weaknesses and complaints**
- No weakness found in a real source. A Capterra snippet with mixed comments about reminders could not be opened and is dropped.

**Price**
- Quote only. Visitors are sent to sales. [confirmed] https://www.telus.com/en/health/health-professionals/clinics/emr-add-ons/pomelo

**Integrations and certification**
- Pomelo is an add-on to TELUS EMRs and, per third-party listings, others. [snippet] https://www.telus.com/en/health/health-professionals/clinics/emr-add-ons/pomelo

**Not found**
- Price, French patient interface in Quebec, RVSQ integration, incident or privacy complaint.

#### TELUS EMR Mobile and TELUS incidents

- TELUS says EMR Mobile is free for TELUS EMR users and gives remote access to records, calendar, photos, messaging, lab results, notes and prescribing. [confirmed] https://go.telushealth.com/hubfs/CHR%20assets/THS1739%20Medesync%20Brochure%202023%20EN%20V12%20(WEB).pdf
- Press (Canadian Healthcare Technology, 2018-12-05) says a TELUS Med Access coding issue stopped some physicians seeing clinical reports in several provinces. Quebec was not named and it is eight years old. [confirmed] https://www.canhealth.com/2018/12/05/glitch-prevented-docs-from-seeing-test-results/
- No App Store or Play Store rating or review text was found. [snippet] https://apps.apple.com/us/app/id1609299828
- Not found: any Quebec-specific TELUS EMR outage, privacy incident, CAI decision or Vérificateur général report, and complaints in La Presse, Le Devoir, Radio-Canada, FMOQ or FMSQ.

#### TELUS Mikata kiosk add-on

- TELUS says the kiosk add-on covers information collection at kiosks, waiting-room management, digital forms and AI-driven workflow. The page has no price and no French or Quebec statement. [opened, not re-checked] https://telus.com/health/health-professionals/clinics/emr-add-ons/check-in-kiosks
- No weakness found in a real source. Not found: price, French interface, Quebec clinics using it.

### 3.3 MEDFAR and Chronometriq

#### MEDFAR MYLE

**What it is**
- MEDFAR says it was founded in 2010 and in July 2020 called itself the third-largest Canadian EMR player, with 6,000+ physicians and 20,000+ users after buying Plexia. Vendor claim. [confirmed] https://www.medfarsolutions.com/en/?p=1576
- Press (Canadian Healthcare Technology, April 2023) reports 300+ employees in Canada, the US, India and Armenia, over 15,000 professionals, and 20 million patient visits a year. A March 2025 release says 25 million appointments a year. These come from MEDFAR. [confirmed] https://www.canhealth.com/2023/04/19/emr-developer-medfar-obtains-30m-investment/
- Ownership: MEDFAR is privately held, with CEO Elias Farah. Outside investors are minority: Investissement Québec put in 30 M$ (Series C, 2023), with CIBC Innovation Banking and BDC Capital named. A Walter Capital Partners group put in close to 25 M$ in February 2021. No majority owner was found on the pages read. [confirmed] https://www.canhealth.com/2023/04/19/emr-developer-medfar-obtains-30m-investment/
- Press says Walter Capital led a minority growth investment of close to 25 M$ in Feb 2021. [confirmed] https://www.privsource.com/acquisitions/deal/krSV9j
- MEDFAR buys companies: Plexia (July 2020) and CareWay (AI documentation, announced 2025-03-05). COMTRON was not verified. [confirmed for Plexia and CareWay] https://www.newswire.ca/news-releases/medfar-acquires-careway-pioneering-the-most-intelligent-emr-in-canada-836364557.html
- MEDFAR says it was the first to certify a fully web-based EMR in Canada (vendor claim as quoted by press). [confirmed, corrected] https://www.canhealth.com/2020/07/08/emr-provider-medfar-acquires-plexia/

**Strengths**
- MEDFAR says the MYLE kiosk is a physical in-clinic kiosk where patients self-register on arrival. [confirmed, corrected] https://www.medfarsolutions.com/en/?p=1354
- MEDFAR says the portal offers online booking and data sharing between care team and patient (messages, results, forms, care plans). [confirmed] https://www.medfarsolutions.com/en/?p=1354
- MEDFAR says it automates appointment confirmation and reminders by SMS and e-mail to raise attendance. The staff-time saving is not verified. [confirmed] https://www.medfarsolutions.com/en/?p=1354
- MEDFAR says MYLE connects to all lab and imaging providers and has an integration layer called MYLE Connect. It does not mention RVSQ, DSQ, fax or hosting on that page. [confirmed] https://www.medfarsolutions.com/en_ca/myle/
- MEDFAR announced a MYLE Health mobile app, first for MEDFAR-served Quebec clinics, with pilots only at announcement and registration that needs no intervention from clinic administrative staff. No date on the page, so do not assume it ships. [confirmed] https://www.medfarsolutions.com/en-us/?p=4890
- The status page showed no incident and all 10 components working when opened. A search summary mentioned a resolved incident "MYLE - Unable to Open Forms" with no date. [opened, not re-checked] https://status.medfarsolutions.com

**Weaknesses and complaints**
- A customer on MYLE's own idea board asked on 2022-02-23 for a pre-visit questionnaire builder with customising ("same as COVID-19, but questionnaire builder + customize"). Status "In Review", 98 votes, 11 comments. This shows a user request in 2022, not proof that questionnaires are limited today. [confirmed, corrected] https://myle1.ideas.aha.io/ideas/PROD-I-95
- No other weakness found in a real source. Review text on Capterra and Software Advice could not be opened.

**Price**
- Not published. The only figures seen came from pages that could not be opened. [unverified, snippet only] https://www.softwareadvice.com/medical/myle-profile/

**Integrations and certification**
- The Nov 2026 Santé Québec table shows MYLE (MEDFAR Solutions cliniques) 3.4.x certified 2023-11-29, and MYLE-HUB in the booking family. It carries 8 interoperability marks. [confirmed] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf
- The same table lists CoeurWay (MEDFAR), certified 2025-02-20. Its scope was not researched. [opened, not re-checked] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf

**Not found**
- Any news, FMOQ, FMSQ, CAI, Vérificateur général or Collège des médecins text criticising MYLE or MEDFAR; privacy incidents; real use of kiosk, portal and booking in Quebec clinics; RVSQ, DSQ and fax integration; hosting place and languages; any 2024 to 2026 change of control.

#### Chronometriq / Health Myself (Pomelo Health, before TELUS)

**What it is**
- Press (BetaKit, 2020-07-03) says Chronometriq offered online appointment booking, automated reminders and a virtual waiting room, and had integrated with over 500 clinics. It bought Health Myself (founded 2013) and planned to keep that company's client contracts. [confirmed, corrected] https://betakit.com/health-appointment-booking-platform-chronometriq-acquires-health-myself/
- A 2017 vendor release (Montreal, 2017-10-24) says clinics using a TELUS Health EMR can offer online booking, "more than 6,000 clinics" are reachable, and 1.2 million users use one of its seven products. The 6,000 is a ceiling of reachable clinics, not customers. [confirmed, corrected] https://newswire.ca/news-releases/chronometriq-expands-to-enable-online-appointment-bookings-for-more-than-6000-clinics-across-canada-652833663.html

**Strengths**
- No strength found beyond the vendor and press claims above.

**Weaknesses and complaints**
- ChronoMétriq Inc. and Health Myself Innovations Inc., trading as Pomelo Health, filed a Notice of Intention to make a proposal on 2021-10-26. [confirmed] https://www.osler.com/en/expertise/deals-cases/telus-health-solutions-inc
- The Quebec Superior Court approved a sale process with a closing in under a month. TELUS Health Solutions was advised by Osler. [confirmed] https://www.osler.com/en/expertise/deals-cases/telus-health-solutions-inc

**Price**
- Not found.

**Integrations and certification**
- The checker added that the assets were sold to TELUS Health Solutions Inc., court approval 2021-11-25, effective 2021-11-29, with TELUS taking some contracts and offering work to 42 employees. The basis is a snippet of a trustee report and the Osler page. [confirmed by checker, snippet basis] https://www.richter.ca/wp-content/uploads/2021/10/05-chronometriq_trustee_report_to_first-meeting-of-creditors_20220104.pdf

**Not found**
- The reasons for the insolvency (trustee PDFs blocked), any questionnaire or post-visit follow-up product, price, reviews, hosting, certification.

### 3.4 Other certified EMRs in Quebec

#### The lists themselves

- The quebec.ca PQADMÉS vendor page (updated 2026-11-26) names exactly seven vendors: Cliniciel, Logiciels INFO-DATA (Ofys), MEDFAR (MYLE Santé), MediSolution (MobileMed), OMNIMED, Tecksoft (EyeVu), TELUS Solutions en santé (Medesync). The page says "the Ministry recommends the software of the following certified partners". [confirmed] https://www.quebec.ca/sante/professionnels/programme-quebecois-adhesion-dossiers-medicaux-electroniques-en-specialite/liste-fournisseurs-dme
- The Santé Québec table (Nov 2026) lists six general EMRs with versions and dates: MYLE 3.4.x (2023-11-29), OFYS 5.10.x (2023-10-13), OMNIMED 10.29.x (2023-12-21), Medesync 9.24.x (2023-08-17), MobileMed 4.2.x (2023-02-08), Cliniciel 3.25.x (2022-08-24). [confirmed] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf
- The same table lists Dossier Santé Biron and EyeVu as specialised EMRs. EyeVu is also on the PQADMÉS page. Only Dossier Santé Biron is table-only. [confirmed, corrected] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf
- Other clinical entries: Pivot DMÉ (2026-11-23), Quanum (2026-01-16), Marcus (2026-08-26), Clinicmaster (2025-01-31), CoeurWay (2025-02-20), Harris Arc. (2023-05-03). Scope not researched. [confirmed] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf
- Booking tools are certified in a separate family "Prise de rendez-vous": Accès Rendez-Vous (TELUS), Bonjour Santé-Hub (Tootelo), Clic Santé (Trimoz), MYLE-HUB (MEDFAR), Plateforme Omnicanal/SMS (Folio Median), Orchestrateur de rendez-vous (Petalmd), Voxira.ai (SECAI), Votre Santé (Santé Québec), Foragr.ai. [confirmed] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf
- The table has marks for DSQ-Médicament, DSQ-Laboratoire, DSQ-Imagerie, PrescripTIon, RVSQ, APSS, HUB-RDV and SI PMI. Counting marks in text: MYLE, OFYS, Medesync and MobileMed 8 each, Cliniciel 6, Dossier Santé Biron 1. The marks show tested connections, not product quality. [confirmed] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf
- The ministry says benefits of an EMR are often already reported after 9 to 12 months, and the delay depends on quality and length of the rollout. This is government promotion of EMR adoption, not a switching-cost finding. [confirmed, corrected] https://www.quebec.ca/sante/professionnels/programme-quebecois-adhesion-dossiers-medicaux-electroniques-en-specialite/but-pqadmes-benefices-dossier-medical-electronique

#### Ofys

**What it is**
- Ofys is made by Logiciels INFO-DATA (Lévis). It is certified 5.10.x, 2023-10-13. Info-Data also sells the Sofy patient portal and Med-Office billing. [confirmed] https://newswire.ca/fr/news-releases/inforoute-sante-du-canada-et-logiciels-info-data-inc-collaborent-pour-integrer-prescription-au-dossier-medical-electronique-ofys-881316106.html
- Ofys says it has been a certified EMR since 2011. [confirmed] https://ofys.ca/fr/index.html

**Strengths**
- Ofys says it has an arrival kiosk fully integrated with its EMR. [confirmed] https://ofys.ca/fr/index.html
- Its page shows headings for a new-patient questionnaire, a symptom questionnaire (under "Ofys Pro") and electronic appointment confirmation, with no detail on how they work. [confirmed, corrected] https://ofys.ca/fr/index.html
- Ofys says it has video consultation, fax, e-signature, a Sofy hub to search appointments, and a "Migra" tool to move from other EMRs. [confirmed] https://ofys.ca/fr/index.html
- Canada Health Infoway announced in October 2024 that PrescripTIon would be built into Ofys, with deployment expected in 2025 and "more than a thousand prescribers". [confirmed] https://newswire.ca/fr/news-releases/inforoute-sante-du-canada-et-logiciels-info-data-inc-collaborent-pour-integrer-prescription-au-dossier-medical-electronique-ofys-881316106.html

**Weaknesses and complaints**
- No weakness found in a real source. The vendor page mentions no price or hosting, which is an absence, not a weakness. [confirmed] https://ofys.ca/fr/index.html

**Price, integrations, not found**
- Price not found. 8 certification marks. Not found: user reviews, hosting, outages, whether the kiosk reads the RAMQ card.

#### Cliniciel

- Certified 3.25.x on 2022-08-24, the oldest date among the six general EMRs. [confirmed] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf
- Cliniciel says it is a web EMR and patient follow-up tool, from online booking to billing, with customisable interfaces and forms to remove paper files. [confirmed] https://www.cliniciel.com/
- The table shows 6 interoperability marks, against 8 for four peers. The missing columns were not identified. [confirmed] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf
- The home page gives no price and does not mention reminders, portal, kiosk, hosting or integrations. [confirmed] https://www.cliniciel.com/
- Not found: reviews, incidents, owner changes, clinic count.

#### MobileMed

- Certified 4.2.x on 2023-02-08 (Medisolutions 2009 Inc.). [confirmed] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf
- The vendor link on the ministry page (www2.softinfo.ca) describes other Softinfo products and nothing about MobileMed. [confirmed] https://www2.softinfo.ca/fr/
- Strengths: none found in a real source. Not found: features, price, hosting, reviews, front-desk functions.

#### EyeVu (Tecksoft)

- Certified as a specialised EMR, cloud 12.0.x, 2025-02-20. [confirmed] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf
- Tecksoft says 700 clinics in Canada use EyeVu (not a Quebec figure) and that confirmations go by text, e-mail, phone or conversational agent. It says data can be hosted in Canada for Canadian cloud environments, with options depending on the organisation, so Quebec hosting is not promised by default. [confirmed] https://www.tecksoft.com/
- The page describes no patient portal beyond "selected patient communications" and lists no price. This is absence on a marketing page. [confirmed] https://www.tecksoft.com/
- Not found: independent reviews, price, incidents.

#### Dossier Santé Biron (DSB)

- Certified as a specialised EMR, version 20250415.1.x, 2025-12-11, with one interoperability mark. [confirmed] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf
- Everything else: not found.

#### Purkinje Dossier and LeoMed

- Purkinje says Dossier is on-premises clinical-record software, LeoMed is cloud software for care beyond hospital walls, and it bought LeoMed in April 2026. It shows CHUM, CR CHUQ and six Santé Québec regional entities, and says it works from more than 130 service locations. [confirmed] https://purkinje.com/en
- LeoMed (1.20.x, certified 2024-03-27) is in the table as another clinical product, not an EMR. Purkinje Dossier is not in the table. [confirmed] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf
- Not found: any GMF or private clinic using it, price, reviews, incidents.

#### Market-wide complaints

- No FMOQ or FMSQ survey of EMR satisfaction was found (searches returned only 2006 to 2014 items). Two Médecin du Québec figures (specialists outside institutions without an EMR, and feature use by enthusiasts versus reluctant users) could not be opened and are dropped. [unverified, snippet only] https://lemedecinduquebec.org/media/147279/023-043DME.pdf

### 3.5 Booking and government services

#### RVSQ (Rendez-vous santé Québec)

**What it is**
- The government says RVSQ is a free online booking service for a medical consultation, with family doctors, nurse practitioners and resident physicians. [confirmed] https://www.quebec.ca/rvsq
- The government says it sends reminders by e-mail, automated phone call and SMS. [confirmed] https://www.quebec.ca/rvsq
- Press (Protégez-Vous, 20 June 2024) states in its own narration that the RVSQ portal was configured by PetalMD. It is not attributed to anyone and no second source exists. [confirmed, single source] https://www.protegez-vous.ca/nouvelles/sante-et-alimentation/trois-portes-entree

**Strengths**
- Free to patients. [confirmed] https://www.quebec.ca/rvsq

**Weaknesses and complaints**
- The government says it is not available to travellers or foreign students without a RAMQ card. [confirmed] https://www.quebec.ca/rvsq
- A patient with an expired or invalid card can still book but must fix it with RAMQ before the visit. That a front-desk problem is pushed to arrival is the researcher's reading, not the page's. [confirmed] https://www.quebec.ca/rvsq
- The government says an appointment booked on another platform must be cancelled on that same platform. RVSQ can cancel only what was booked on RVSQ. The "no single place" conclusion is the researcher's inference. [confirmed, corrected] https://www.quebec.ca/sante/trouver-une-ressource/medecin-de-famille-prendre-rendez-vous-en-ligne
- Protégez-Vous reports the view of a medical resident, Xavier Gauvreau (MQRP), that RVSQ, Clic Santé and the GAP were built piece by piece without an overall vision. This is one person's opinion, not an audit finding. [confirmed, corrected] https://www.protegez-vous.ca/nouvelles/sante-et-alimentation/trois-portes-entree
- Bonjour-santé (a competitor) says RVSQ has no optional membership with extra services. This is competitor marketing. [confirmed] https://bonjour-sante.ca/bonjour-sante-and-rvsq
- Bonjour-santé's page says RVSQ reminders are "SMS and e-mails" only, which disagrees with the government page that also lists automated calls. [confirmed] https://bonjour-sante.ca/bonjour-sante-and-rvsq

**Price**
- Free to patients. Clinic terms not found.

**Not found**
- A Vérificateur général finding on RVSQ, user reviews, outages or privacy incidents, clinic count, clinic-side no-show or confirmation workflow. The "RVSQ interoperability before the HUB-RDV arrives" hint came from a document that was not opened and is dropped.

#### Clic Santé (Trimoz Technologies)

**What it is**
- Google's blog (vendor-side) says Clic Santé was built on Google Cloud by Trimoz Technologies, handled 365,000 appointments in one day and about 50,000 a day on average, and claims 100 % availability at the peak. [confirmed] https://blog.google/intl/fr-ca/produits/dans-le-nuage/le-portail-clic-sante-a-traite-jusqua-365000-rendez-vous-par-jour-sans-aucune-interruption-de-service/
- Bonjour-santé (competitor) says Clic Santé is used mainly for vaccines, blood tests, screening and some pharmacy services. [confirmed] https://bonjour-sante.ca/bonjour-sante-versus-clic-sante

**Strengths**
- The peak load figure above (vendor-side). Trimoz says 92 % of available time slots are free of charge. Vendor statement and a different measure from the next item. [confirmed] https://www.noovo.info/nouvelle/clic-sante-et-le-secteur-prive-sommes-nous-surpris-absolument-pas-affirme-la-csn.html

**Weaknesses and complaints**
- Press (Noovo, relaying La Presse, Dec 2024) says about 70 % of services on Clic Santé are in a private clinic. It also says Quebec invested 77 M$ in the platform. In a reporter's test in Drummondville all results were paid private-clinic appointments (anecdote). [confirmed] https://www.noovo.info/nouvelle/clic-sante-et-le-secteur-prive-sommes-nous-surpris-absolument-pas-affirme-la-csn.html
- Trimoz answers that Clic Santé is a neutral platform that does not control availability offered by the health network. This is a vendor defence. [confirmed] https://www.noovo.info/nouvelle/clic-sante-et-le-secteur-prive-sommes-nous-surpris-absolument-pas-affirme-la-csn.html
- Protégez-Vous warns that users may be sent to private clinics or pharmacies and that some services are paid. It also reports users and health actors criticising the growing presence of private firms, especially on Clic Santé. [opened, not re-checked] https://www.protegez-vous.ca/nouvelles/sante-et-alimentation/services-payants
- Bonjour-santé's FAQ says Clic Santé does not offer appointments with doctors in RAMQ-funded clinics. That is competitor marketing and conflicts with the Noovo account. [confirmed] https://bonjour-sante.ca/bonjour-sante-versus-clic-sante

**Price**
- Not found for clinics. The 77 M$ is as reported by Noovo.

**Not found**
- App-store or Trustpilot reviews, outages, privacy incidents, front-desk features, 2026 usage figures, the original La Presse article.

#### Bonjour-santé (Innovation Tootelo)

- Bonjour-santé says search is free and an optional membership gives extra services, and that reminders are personalised SMS, e-mails and automated calls. Vendor claims. [confirmed] https://bonjour-sante.ca/bonjour-sante-and-rvsq
- Bonjour-santé says it finds free appointments in RAMQ-funded public clinics. [confirmed] https://bonjour-sante.ca/bonjour-sante-versus-clic-sante
- Press (Protégez-Vous) says the Quebec Superior Court authorised a class action on 2021-02-15 against Innovation Tootelo, for people who paid for an appointment for an insured act since 2015-09-20. The named plaintiff says she paid 51.75 $ for three urgent visits in 2017. Tootelo says it sells information on available times, not appointments. These are allegations and a defence, not findings. [confirmed] https://www.protegez-vous.ca/nouvelles/argent/action-collective-autorisee-contre-bonjour-sante
- The certification table lists Bonjour Santé-Hub (Tootelo) in the booking family. [confirmed] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf
- Not found: outcome of the class action, clinic pricing, reviews, independent footprint, front-desk features.

#### PetalMD (booking and clinic tools)

- Press says it configured the RVSQ portal (see RVSQ above, single source). [confirmed, single source] https://www.protegez-vous.ca/nouvelles/sante-et-alimentation/trois-portes-entree
- The table lists "Orchestrateur de rendez-vous (Petalmd)" in the booking family. [confirmed] https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf
- Strengths and weaknesses: none found in a real source. Not found: vendor page with features and prices, reviews, incidents, a second source for the RVSQ link.

#### GAP (Guichet d'accès à la première ligne)

- The government (2022-09-23) says the GAP is a door for people on the family-doctor waiting list or taken in charge by a doctor group, reachable by 811 option 3, and that the phone GAP is used for booking. [confirmed] https://www.quebec.ca/nouvelles/actualites/details/guichet-dacces-a-la-premiere-ligne-un-service-numerique-complementaire-maintenant-disponible-pour-repondre-aux-besoins-de-sante-de-la-population-43234
- At launch the digital GAP could not book online, and people with a doctor were told to keep calling their clinic until one single platform exists. This is a 2022 statement and may be outdated. [confirmed] https://www.quebec.ca/nouvelles/actualites/details/guichet-dacces-a-la-premiere-ligne-un-service-numerique-complementaire-maintenant-disponible-pour-repondre-aux-besoins-de-sante-de-la-population-43234
- An opposition press release (Monsef Derraji, 2026-06-16) says that from April 2025 to March 2026 about 30 % of people needing a consultation in Chaudière-Appalaches ended with no appointment available. It is a political source and the data were not independently checked. "No slot" is not the same as "failed request". [confirmed, corrected] https://www.quebec.ca/nouvelles/actualites/details/echecs-du-guichet-acces-premiere-ligne-gap-30-des-demandes-sans-rendez-vous-en-chaudiere-appalaches-monsef-derraji-denonce-labandon-des-patients-71215
- A 2023 ministry summary says the GAP answers a significant need (summary only, not opened). [snippet] https://www.msss.gouv.qc.ca/inc/documents/ministere/salle-de-presse/2023-10-21_premiere-ligne-gap-sommaire.pdf
- Not found: Protecteur du citoyen or Vérificateur général text on the GAP, official national wait figures, user reviews.

#### Navig (triage tool) and Votre Santé

- Press (Noovo, 2026-03-21) says Santé Québec spends 20.6 M$ over four years to buy and deploy Navig, built by Vitr.ai, and that "the idea is that this tool be mandatory in all GMF" (an intention, not a rule). [confirmed] https://www.noovo.info/nouvelles/sante/article/des-questions-de-triage-posees-par-lia-bientot-chez-votre-medecin-de-famille/
- Vitr.ai's director says 13 to 18 % of doctor appointment requests are redirected to another professional. Vendor claim. [confirmed] https://www.noovo.info/nouvelles/sante/article/des-questions-de-triage-posees-par-lia-bientot-chez-votre-medecin-de-famille/
- The director of GMF Kildare, Dr Michael Kalin, says the tool is "neither artificial nor intelligent" and cites a wrong emergency recommendation for headaches. One doctor's opinion. [confirmed] https://www.noovo.info/nouvelles/sante/article/des-questions-de-triage-posees-par-lia-bientot-chez-votre-medecin-de-famille/
- Press reports, in indirect speech, that receptionists at GMF Kildare say each call takes longer because they must consult the tool. No count, no measurement. [confirmed, corrected] https://www.noovo.info/nouvelles/sante/article/des-questions-de-triage-posees-par-lia-bientot-chez-votre-medecin-de-famille/
- Votre Santé is a Santé Québec portal listed in the certification table. A Lanaudière release about regional rollout in spring 2026 came only as a snippet. [snippet] https://ti.msss.gouv.qc.ca/getfile/4a16c2a5-cce1-4016-a9e3-2e9400510ef0/MSSS_POS01_Positionnement-AE-PortailVotreSante.aspx?ext=.
- Not found: the article date, independent measure of call length, what Votre Santé does and whether it replaces RVSQ or Clic Santé.

#### Carnet santé Québec

**What it is**
- The government says a patient can see lab results, imaging reports, medication list, fee-for-service claims, and the list of professionals who accessed the information. A trusted person can be given access. [confirmed] https://www.quebec.ca/sante/vos-informations-de-sante/carnet-sante-quebec/
- It needs a health card and age 14 or over. People under guardianship or curatorship, or with a representative, cannot use it. Children under 14 are in the parents' records. [confirmed] https://www.quebec.ca/sante/vos-informations-de-sante/carnet-sante-quebec/

**Strengths**
- Patients see who accessed their information. That matches our patient-control wording. [confirmed] https://www.quebec.ca/sante/vos-informations-de-sante/carnet-sante-quebec/

**Weaknesses and complaints**
- Press (Protégez-Vous, 2026-03-03) says lab and imaging data become available only after 30 days under the access policy. Michaël Fortier sues the government, saying this breaks the charters. The Superior Court rejected his request for a stay on 3 February (2026 inferred). [confirmed] https://www.protegez-vous.ca/nouvelles/sante-et-alimentation/carnet-de-sante-un-citoyen-poursuit-quebec-pour-avoir-acces-plus-rapidement-a-ses-resultats
- The ministry defends the delay so a person does not learn bad news without support. A 13 November court document proposes removing the delay for lab tests and cutting it to seven days for pathology, cytology and imaging. It is a proposal, not a rule in force. [confirmed] https://www.protegez-vous.ca/nouvelles/sante-et-alimentation/carnet-de-sante-un-citoyen-poursuit-quebec-pour-avoir-acces-plus-rapidement-a-ses-resultats
- Cancer patients say it takes far too long to see results (CTV headline). The lawsuit details came from Protégez-Vous. [opened, not re-checked] https://www.ctvnews.ca/montreal/article/cancer-patients-push-for-end-to-30-day-wait-for-access-to-test-results/
- Press (Canadian Healthcare Technology, 2019-11-06) says registration was cumbersome and time-consuming, hospital files were not included, and some patients waited six months to read imaging reports online. An archivists' association representative gave it a C minus. These are 2019 facts and may be outdated. [confirmed, corrected] https://www.canhealth.com/2019/11/06/quebecs-patient-health-portal-is-still-ailing/

**Price**
- Free.

**Not found**
- Protecteur du citoyen or Vérificateur général findings specific to Carnet santé, current app-store reviews, user numbers, rules for delegated access for 14 to 17 year olds, outcome of Fortier v. Attorney General.

#### Government oversight of access (context, not software)

- Press (Noovo, Nov 2025) quotes the acting Auditor General Alain Fortin: only 20 % of specialist appointments go through the CRDS lists, 71 % of priority C and 77 % of priority D requests are out of time, and physiatry waits average over 600 days in Montreal and Montérégie. This concerns specialist care, not booking tools, and it is relayed by Noovo, not the report. [confirmed, corrected] https://www.noovo.info/nouvelle/difficile-davoir-acces-a-un-medecin-specialiste-deplore-le-verificateur-general.html

### 3.6 Hospital systems and patient apps

#### DSN (Dossier santé numérique, Epic)

- Press (Noovo) says the DSN went live on 2026-05-09 at the CIUSSS du Nord-de-l'Île-de-Montréal and the CIUSSS de la Mauricie-et-du-Centre-du-Québec. [confirmed] https://www.noovo.info/nouvelles/sante/article/le-dossier-sante-numerique-est-deploye-dans-un-ciusss-a-montreal-et-en-mauricie/
- Santé Québec said professionals mainly had connection and account-access problems at launch. [confirmed] https://www.noovo.info/nouvelles/sante/article/le-dossier-sante-numerique-est-deploye-dans-un-ciusss-a-montreal-et-en-mauricie/
- The nurses' union FIQ says teams had to set the DSN aside and return to paper for medication administration in CHSLDs. The page does not say the cause was disconnecting. An allegation reported by media. [confirmed, corrected] https://www.noovo.info/nouvelles/sante/article/le-dossier-sante-numerique-est-deploye-dans-un-ciusss-a-montreal-et-en-mauricie/
- A Sacré-Coeur orthopaedic surgeon (Dr. Dominique Rouleau) warned of a 50 % loss of efficiency for several months and about a year to adapt, citing a US system still 30 % down after six months. [confirmed] https://www.noovo.info/nouvelles/sante/article/dossier-sante-numerique-une-perte-defficacite-de-50-pendant-plusieurs-mois-alerte-une-chirurgienne/
- Santé Québec says the DSN costs 100 M$ a year in routine management on top of about 400 M$ of development, that the 100 M$ is not added to current network spending, and that it expects at least 120 M$ savings. [confirmed] https://www.noovo.info/nouvelles/sante/article/un-dsn-a-100-m-par-annee-des-couts-tout-a-fait-normaux-selon-frechette/
- In 2023 Quebec estimated up to 3 billion dollars, with the network integrated within five years. [confirmed] https://www.canhealth.com/2023/09/06/quebec-selects-epic-for-provincial-records-system/
- The Gazette, via CanHealth, says pilot cost rose from 265.4 M$ to at least 402 M$. Santé Québec says the projects remain within the 402 M$ budget. The government signed the contract, and the Treasury Board must authorise any province-wide funding, so the province-wide rollout is not funded. [confirmed] https://www.canhealth.com/2026/05/06/quebec-may-not-standardize-on-epic-province-wide/
- Santé Québec says data are stored on Epic servers in Montreal and Toronto. A former cybersecurity minister, Gilles Bélanger, criticised the lack of privacy safeguards. [confirmed] https://www.canhealth.com/2026/05/06/quebec-may-not-standardize-on-epic-province-wide/
- An anonymous government source told The Gazette nurses will still write vital signs on paper because pilots lack budget for upload-capable monitors outside intensive care. One anonymous report. [confirmed, corrected] https://www.canhealth.com/2026/01/14/quebecs-ehr-doesnt-automate-vital-signs/
- Epic's own newsroom post (vendor-side) quotes an anesthesiologist on quick history access and a nurse on medication scan safety. No patient portal is mentioned. [confirmed] https://epic.com/epic/post/inside-day-5-of-quebecs-digital-health-record-rollout-at-jean-talon-hospital/
- Not found: confirmation of reported IT-issue counts and overdose allegations, any Epic patient portal plan for Quebec, any clinic front-desk feature, the contract price from a primary document, a Vérificateur général report.

#### Cristal-Net

- Press says it was co-developed in the early 2000s by CHU de Québec-Université Laval and CHU de Grenoble, and the CHU got full rights in October 2015. [confirmed] https://www.canhealth.com/2016/04/01/quebec-hospitals-to-standardize-on-cristal-net-ehr/
- The minister announced in December 2015 a plan to have it in all Quebec hospitals by 2019. Whether the target was met was not found. [confirmed] https://www.canhealth.com/2016/04/01/quebec-hospitals-to-standardize-on-cristal-net-ehr/
- The CISSS de Chaudière-Appalaches guide line about duplicates could not be read and is dropped.
- Strengths beyond the above and recent weaknesses: none found in a real source. Not found: price, patient portal, front-desk features, number of sites.

#### Oacis (TELUS Health)

- TELUS says Oacis puts data from different systems in one central store with one password. Third-party add-ons are supported at the sole discretion of their vendors. [confirmed, corrected] https://www.telus.com/fr/health/organizations/health-authorities-and-hospitals/clinical-solutions/oacis
- The Lakeshore General Hospital says it is about to start using Oacis to replace paper (page modified 2025-07-08). [opened, not re-checked] https://www.ciusss-ouestmtl.gouv.qc.ca/en/mosaik/were-stronger-together/innovation/electronic-medical-records-coming-soon-to-the-lakeshore-general-hospital
- A snippet of a Jewish General Hospital IT FAQ says each hospital runs its own version of Oacis so results are not shared across sites. The page returned 403 to the checker. [unverified, snippet only] https://www.jgh.ca/staff-portal/information-technology/oacis/faq
- CHUM use is only in a snippet. [snippet] https://www.chumontreal.qc.ca/sites/default/files/2025-02/SAAE_Externes_Formations_2025-02-18.pdf
- Not found: reviews, price, patient portal.

#### DSQ and the Visualiseur

- The government says the DSQ holds only part of the local file, and is not accessible to all professionals. [confirmed] https://www.quebec.ca/sante/vos-informations-de-sante/dossier-sante-quebec/a-propos
- The MUHC says authorised professionals use it through their usual tools or the DSQ Visualizer. [opened, not re-checked] https://muhc.ca/node/195
- Since 2021 professionals see a patient's family doctor and advance medical directives in the Visualiseur. [opened, not re-checked] https://newswire.ca/fr/news-releases/nouveautes-au-dossier-sante-quebec-et-au-carnet-sante-quebec-816357645.html
- Press (2019) says the patient portal had 457,736 users and no hospital files. [confirmed, corrected] https://www.canhealth.com/2019/11/06/quebecs-patient-health-portal-is-still-ailing/
- Not found: FMOQ or FMSQ criticism of the Visualiseur, Vérificateur général report on DSQ usage, clinician usage numbers, outages.

#### eClinibase (LGI Solutions)

- LGI says 80 % of healthcare facilities in Quebec use eClinibase and 91 % of clients say it meets their needs. Vendor figures. [confirmed] https://lgisolutions.com/en/healthcare/lgi-eclinibase
- LGI says it has a multi-site patient index, kiosks and waiting-area screens, referrals with wait lists, appointments with automated confirmations, duplicate matching and Teams telemedicine. [confirmed] https://lgisolutions.com/en/healthcare/lgi-eclinibase
- No weakness found in a real source. Not found: reviews, price, hosting, whether the kiosk reads the RAMQ card.

#### Opal (MUHC patient portal)

- The RI-MUHC says Opal is a free app. The App Store listing lists notifications, appointment calendar, lab results with trends, notes, questionnaires, messages and virtual check-in at participating hospitals. [opened, not re-checked] https://apps.apple.com/ca/app/opal-patient-in-the-loop/id1446920350
- The App Store rating was 4.3 out of 5 from 15 ratings. Three reviews: lab results not complete for one cancer patient (2019), a password-manager problem (2024), a keyboard that often does not open on the password field (2019). Anecdotes, not a trend. [confirmed] https://apps.apple.com/ca/app/opal-patient-in-the-loop/id1446920350
- The design paper (2019) says legal review was the slowest and most frustrating part, 65.7 % of 361 waiting-room respondents had a smartphone, and uptake was to be evaluated later. [confirmed, corrected] https://pmc.ncbi.nlm.nih.gov/articles/PMC6388099
- The Montreal Children's Hospital says it launched a bilingual Opal portal. [snippet] https://healthenews.mcgill.ca/the-montreal-childrens-hospital-launches-the-bilingual-opal-patient-portal-app/
- Not found: current user numbers, Google Play reviews, cost, surgery-specific follow-up modules.

#### SeamlessMD (Quebec sites)

- Becker's and MobiHealthNews headlines (both blocked, snippets only) say the Montreal Heart Institute used SeamlessMD for daily pre-op reminders and post-surgery check-ins, and McGill piloted a tablet app for surgery patients. [snippet] https://www.beckershospitalreview.com/patient-experience/montreal-heart-institute-in-canada-taps-seamlessmd-for-patient-engagement-technology/
- A 2021 Ontario press article says SeamlessMD guides patients from pre-op to recovery and sends alerts to providers. [opened, not re-checked] https://www.canhealth.com/2021/02/17/seamlessmd-supports-surgical-patients-at-home/
- Not found: whether the Quebec deployments are still active, reviews, outcomes, price, French support, links to Quebec systems.

#### LeoMed telecare (CHUM)

- A trial registry says CHUM tests the LeoMed app for follow-up of outpatient surgery patients, to catch complications early and cut calls, ER visits and readmissions. It is a single-blind randomised trial of about 1,000 people, an app with AI against a basic version, status completed. [confirmed] https://ctv.veeva.com/study/optimization-of-outpatient-surgery-at-the-chum-using-the-leomed-telecare-platform
- Not found: trial results, routine use at CHUM, price.

#### Aetonix (HEC project)

- A snippet says an HEC Montréal project describes an Aetonix app to support patients before and after ambulatory surgery. The page returned 404. [snippet] https://www.hec.ca/recherche/transformation-numerique/realisations/propagation-hopital.html
- Not found: which hospital, results, price, reviews.

### 3.7 Add-on and private tools

#### Jane

- Jane says its plans are, in USD per month: Balance 59 (one practitioner, 20 appointments a month), Practice 79, Thrive 99. Admin staff with no bookable hours are free. [confirmed] https://jane.app/pricing
- A directory lists Practice at CA$79 plus CA$35 per full-time practitioner, Thrive at CA$99 plus CA$40. [confirmed] https://softwarefinder.com/emr-software/jane-app
- Jane says the Practice plan has unlimited free SMS reminders, with SMS availability varying by region. The page does not say Quebec is covered. [confirmed, corrected] https://jane.app/pricing
- Add-ons: AI Scribe 15 USD per month per practitioner, Insurance Billing 20 USD per month plus 5 per extra full-time practitioner. [confirmed] https://jane.app/pricing
- Weaknesses: the pricing page mentions no French and no hosting place, only PIPEDA and remote data storage (absence on one page). [confirmed] https://jane.app/pricing
- A directory says Jane Payroll serves Canadian clinics outside Quebec, and the directory's FAQ says two-way SMS texting is not yet available. Individual reviewers complain about pricing value for small practices, slow support, learning curve, mobile app and note-taking. A reviewer asked for same-day text reminders and a built-in chat. [confirmed, corrected] https://softwarefinder.com/emr-software/jane-app
- Not found: Canadian data-centre location, French interface, RAMQ billing, any Quebec surgery clinic or GMF using it.

#### GOrendezvous

- GOrendezvous says Essentiel is 59 $/month (+20 $ per extra professional) and Premium 69 $/month (+25 $), both with unlimited e-mail and SMS reminders to Canadian mobiles. Admin users are free and unlimited. Prices exclude taxes. The 14-day trial needs no card. [confirmed] https://w2.gorendezvous.com/pricing
- Premium adds QuickBooks, Zapier, Wibbi and TELUS eClaims. AI notes cost 35 $ or 75 $ per professional per month. [confirmed] https://w2.gorendezvous.com/pricing
- The site says client communications can go in French or English, and the site is in French. [confirmed] https://w2.gorendezvous.com/pricing
- The vendor says it complies with Quebec and Canadian privacy laws and has a Quebec-based team. It also says online booking outside hours is 60 % of bookings and reminders cut missed appointments by 38 %. Vendor figures. [opened, not re-checked] https://www.gorendezvous.com/pro/en
- The pricing page does not state where data is hosted. [confirmed] https://w2.gorendezvous.com/pricing
- A competitor's claim that GOrendezvous has a limited EMR and basic billing was dropped by the checker as competitor marketing.
- Not found: user review complaints (Trustpilot has 0 reviews), hosting from the vendor, Quebec incidents, RVSQ or DSQ integration.

#### Cliniconex

- Cliniconex says it sends voice, text and e-mail reminders from the EMR, patients reply C to confirm or R to reschedule, and the reply is logged. It also lists self-booking, digital forms and post-visit surveys. [confirmed] https://www.cliniconex.com
- The page cites PHIPA and PIPEDA, ISO/IEC 27001 and SOC, with no Quebec law, French or hosting statement. The EMR list (Accuro, OSCAR, PointClickCare and others) comes from a demo form dropdown, not a confirmed integration list. [confirmed] https://www.cliniconex.com
- A snippet says about 4.9 out of 5 from 16 reviews and one reviewer says many patients can only get phone reminders on home phones. [snippet] https://www.capterra.com/p/176083/Cliniconex/reviews/
- Not found: price, French or Quebec use, hosting location, RVSQ or Quebec EMR integration, incidents.

#### OceanMD

- Ocean says its kiosks and tablets update the EMR schedule at check-in, support walk-ins and create new charts, and can block or redirect patients who are late or owe fees. [confirmed] https://www.oceanmd.com/?p=21995487
- The kiosk hardware comes from a third party (BlueBird IT Solutions). A health-card swipe reader is available only in "supported provinces". The page does not list them or mention Quebec, and the reader is not shown to work with the RAMQ card. The page gives no price. [confirmed] https://www.oceanmd.com/?p=21995487
- Ocean says its forms library has over 2,000 forms and questionnaires with scoring, that it works with over 30 clinical systems, and that it was chosen for eReferral in Nova Scotia and British Columbia. Vendor figures. [opened, not re-checked] https://oceanmd.com/company
- A November 2025 snippet says many core functions are bilingual, driven by New Brunswick, with no Quebec mention. [snippet] https://www.oceanmd.com/?p=25803548
- Not found: any Quebec clinic or RAMQ card reader, Canadian hosting statement, reviews, price.

#### Clinicmaster

- Clinicmaster says it is built by Addatech Systems Inc. in Montréal and "fully compliant with HIPAA, PIPEDA, PHIPA and Québec Law 25". This is a vendor claim and not verified. It runs on Microsoft Azure with Canadian and US data centres and says Canadian data stays in Canada. No Quebec region is named. [confirmed, corrected] https://www.clinicmaster.com
- It offers a portal with booking, intake forms and payments, and reminders, recall and secure messaging. No kiosk is mentioned and no Quebec-specific billing integration is listed (CNESST is, RAMQ is not). [confirmed] https://www.clinicmaster.com
- Reviewers (directory) say customisation for unique workflows is limited, updates need adjustments and navigation takes many steps. A June 2024 three-star reviewer reported weak onboarding, bugs and slowdowns under heavy use, though migration was painless. [confirmed] https://softwarefinder.com/emr-software/clinicmaster
- Price is not published (quote after demo). A directory says base plans start at 65 $/month, implementation 500 to 5,000 $ for small clinics, migration 1,000 to 7,000 $. These are third-party benchmarks and contradict "quote after demo". Indicative only. [confirmed, corrected] https://softwarefinder.com/emr-software/clinicmaster
- Not found: RAMQ billing or RVSQ, French support staff, named Quebec customers.

#### Medimap

- Medimap says clinics publish wait times, and that automated booking saves clinics up to 15 hours a week. Its homepage shows two different clinic counts (100K+ and 4,200+). It does not mention French or Quebec. [opened, not re-checked] https://medimap.ca
- Medimap's own blog lists complaints (incorrect wait times, slow app), says it removed the old app, and says it is trying to get clinics to update wait times more often. [confirmed] https://medimap.ca/en/bittersweet-joys-of-working-in-health-tech
- Trustpilot has no reviews. [opened, not re-checked] https://www.trustpilot.com/review/medimap.ca
- Not found: clinic price, French interface, Quebec clinic counts, app-store reviews.

#### Tap Medical

- WELL Health's page says Tap Medical offers digital patient engagement tools across Canada and was selected as one of three vendors for Quebec's HUB online booking system for public primary care. The other two vendors are not named. [confirmed] https://well.company/tap-medical
- The page gives no clinic count, no price and no features beyond engagement. [opened, not re-checked] https://well.company/tap-medical
- Not found: kiosk page, French support, hosting, reviews, which Quebec EMRs it connects to.

#### Phreesia

- A GetApp snippet quotes the vendor: "across our network, 85 % of patients check themselves in" (US-focused). [snippet] https://www.getapp.ca/software/107685/phreesia
- No Quebec or Canadian deployment, French forms, hosting or price found. No weakness found in a real source for Quebec.

#### Maple

- Maple says in Quebec it staffs only private doctors outside RAMQ, 95 $/month membership or 210 $ per visit. The page does not say consultations are available in French. It is not a clinic desk tool. [confirmed] https://www.getmaple.ca/regions/quebec/

#### What job postings name

- A Quebec phlebology and aesthetic clinic posting (2026-07) asks candidates to know Go Rendez-vous. The posting was gone (410) when opened. [snippet] https://www.guichetemplois.gc.ca/rechercheemplois/offredemploi/50070605
- An Indeed posting lists Medesync knowledge as an asset for a medical secretary. [snippet] https://ca.indeed.com/Medesync-jobs
- A Montreal private-clinic posting lists preparing surgery files and writing pre- and post-operative letters. [snippet] https://www.jobillico.com/fr/offre-d-emploi/cliniques-michel-pop-inc/secretaire-medical-e-adjoint-e-administratif-ve-clinique-specialisee/17370104
- Not found: the named software at private surgery clinics.

---

## 4. Patterns: weaknesses that repeat

Counts are systems named in this file. Items marked [estimate] are our reading of repeated gaps, not complaints from a source.

| # | Repeating weakness | Count | Systems |
|---|---|---|---|
| 1 | Patient-facing tools are split across separate products, partners or booking doors, so staff or patients must use more than one place [estimate on the pattern; each fact is sourced above] | 9 | Omnimed (booking by partners), Medesync (add-on list), Pomelo, Mikata kiosk, Ocean (add-on to EMRs), Cliniconex (triggered from an EMR), RVSQ, Clic Santé, GAP (cancel on the same channel; "piece by piece" opinion) |
| 2 | No price published, quote only | 12 | Omnimed EMR licence, Medesync, KinLogix, Pomelo, MYLE, Cliniciel, Ofys, EyeVu, Ocean kiosk, Clinicmaster, Mikata, Tap Medical |
| 3 | No French, Quebec law or Quebec hosting statement on the page, for tools made elsewhere | 8 | Jane, Cliniconex, Ocean, Phreesia, Mikata, Medimap, Maple, Tap Medical (GOrendezvous and Clinicmaster state French or Law 25 but not the hosting place) |
| 4 | Staff or user time added, or login friction, when a tool arrives or in reviews | 5 | DSN (login problems, 50 % efficiency loss warning), Navig (longer calls), Opal (password and keyboard reviews), Clinicmaster (many steps per task), Medesync (one snippet review about login, unverified) |
| 5 | Patient access to results or records is delayed, partial or incomplete | 4 | Carnet santé (30 days; 2019 six months), DSQ (holds only part of the local file), Opal (one review: lab results incomplete), Oacis (each hospital own version, unverified snippet) |
| 6 | Limited form or questionnaire customisation, or builder requested | 2 | MYLE (2022 idea-board request), Clinicmaster (reviewers) |
| 7 | Payment or private-sector concern about booking | 2 | Clic Santé (about 70 % private clinics), Bonjour-santé (class action authorised 2021) |
| 8 | Leaving or switching is a formal process or costs money | 2 | Omnimed (capped exit fee), TELUS EMRs and any EMR (ministry migration procedure) |
| 9 | Almost no independent review text reachable | about 35 | Every system except the few with an App Store page (Opal) or a directory page (Jane, Clinicmaster) |

---

## 5. What we could do better, and what we cannot beat [estimate]

This section is our own reasoning. "What our product already does" comes only from the project instructions and the three earlier research docs. Where unsure it says "to check in code".

| Weakness seen elsewhere | Systems | What our product already does | What is missing on our side |
|---|---|---|---|
| Patient tools split across products and booking doors | Omnimed, Medesync, Pomelo, Ocean, RVSQ, Clic Santé, GAP | Confirm, cancel and rebook by link for appointments booked by any route is planned (FD-1 in the front-desk roadmap). Pre-appointment questionnaires, daily check-ins and arrivals exist (from CLAUDE.md "What exists") | Confirm/cancel by link is a plan, not shipped (to check in code). No booking at all |
| Desk tool lengthens each call or adds steps | Navig, DSN, Clinicmaster | Owner rule: nothing that adds a step. The arrivals screen lets staff arrive a patient by name, Enter and Ctrl+Z | No measured time per task. Our own stopwatch pilot has not happened |
| No French, Quebec law or Quebec hosting statement | Jane, Cliniconex, Ocean, Phreesia, Medimap, Tap, Maple | French (fr-CA) first, English second. Law 25 and LRSSS work with an EFVP kit in `docs/compliance/` | Quebec hosting is a decision default (GCP Montréal, to confirm), not live. Critical EFVP actions must all ship before real patient data. Not all are closed |
| Patient cannot see or control their information | Carnet santé (30-day delay, 14+ only), DSQ (partial), Opal (incomplete labs) | Patient-control wording, access links, audit log of access. Portal and sharing are specified in phases 2 and 3 | Patients have no account today. The portal, download and delegated access are not built. Under-14 and 14 to 17 rules need the privacy officer |
| Results shown late or in part | Carnet santé, DSQ | Follow-up check-ins are the clinic's own content | We hold no lab results. Not a competing feature |
| Form or questionnaire builder limited | MYLE, Clinicmaster | Questions are rules as data (FHIR Questionnaire subset) | Clinical content is placeholder until a clinician signs. A builder UI for clinics: to check in code |
| Reminders and SMS | Medesync, Omnimed, MYLE, GOrendezvous, Jane (SMS by region) | Notification outbox for e-mail and SMS, consent tracked, SMS kept GSM-7 | No real SMTP or Twilio credentials yet (known gap) |
| Kiosk hardware, price and an EMR-only fit | Omnimed kiosk, Ocean, Mikata | Arrivals by name or typed NAM, optional card scan in keyboard mode, no card image stored | No kiosk. No proven card scan on real cards. Reading the RAMQ barcode is unverified |
| Access log and privacy visible to patient | Carnet santé shows who accessed | Access audit exists. Art. 265 communications register is built (A-25) | A patient view of the log is a later phase |
| Opaque pricing | 12 systems | No price yet | We need a price. Public price pages exist at Jane and GOrendezvous (59 to 99 USD or 59 $ to 69 $ per month per practitioner) as anchors |
| Pre- and post-surgery follow-up | SeamlessMD, LeoMed, Aetonix, Cliniciel (says follow-up) | Daily post-op check-ins with alerts, built for small clinics | Hospitals already have competing tools, one trial at CHUM. We have no outcome data and no pilot clinic |

### Where they are ahead of us [estimate]

- EMR integration: every EMR vendor owns the patient record, the agenda and the RAMQ billing. We have no EMR link, so a clinic would enter data twice. MYLE, Medesync, Omnimed and Ofys carry 8 government-tested connections each.
- Booking: RVSQ, Clic Santé, Pomelo, MYLE portal, GOrendezvous and Bonjour-santé all book. We do not.
- Installed base: Omnimed 250 institutions, MEDFAR 15,000+ professionals, Clic Santé 365,000 bookings in a day, eClinibase 80 % of establishments (vendor figures). We have no customer.
- Certification: six general EMRs and several booking tools appear in the Santé Québec table. Whether our tool needs it is an open question for the Bureau.
- Hardware kiosk that reads the RAMQ card (Omnimed, vendor), and card barcode scan in Medesync (TELUS). We have not tested real cards.
- Mobile apps: MYLE Health (pilots), Opal (live at MUHC), TELUS EMR Mobile.
- Money and staff: MEDFAR has 300+ employees and 30 M$ Series C. We are one person.
- Hospital follow-up apps exist already (Opal, SeamlessMD at Montreal Heart Institute per snippets, LeoMed trial).
- Government platforms are free to the patient (RVSQ, Carnet santé).

---

## 6. Conflicts with earlier research

The new, checked input changes or sharpens these earlier statements.

1. Ministry list wording. `competitors-and-acquisition.md` and `medical-forms-clinics-and-hospitals.md` say the PQADMÉS page lists EMRs eligible for funding and does not say "recommended" or "certified". The checked page says "Le Ministère recommande l'utilisation des logiciels des partenaires certifiés suivants". The new reading wins. Source: https://www.quebec.ca/sante/professionnels/programme-quebecois-adhesion-dossiers-medicaux-electroniques-en-specialite/liste-fournisseurs-dme
2. RVSQ and PetalMD. The earlier fact-check deleted "configured by PetalMD" for lack of a source. The checker found one Protégez-Vous sentence (20 June 2024), not attributed to anyone, no second source. It stays single-source press, not a confirmed fact. Source: https://www.protegez-vous.ca/nouvelles/sante-et-alimentation/trois-portes-entree
3. Clic Santé. The earlier fact-check deleted the Trimoz owner name, 365,000 appointments a day and private-clinic share. The new check opened a Google blog (vendor-side) that confirms Trimoz as creator and the 365,000 peak, and a Noovo article that relays La Presse for the 70 % private share. These are back, labelled by who says them. Source: https://blog.google/intl/fr-ca/produits/dans-le-nuage/le-portail-clic-sante-a-traite-jusqua-365000-rendez-vous-par-jour-sans-aucune-interruption-de-service/
4. MYLE kiosk and booking. The earlier file had these as snippet only because the page gave 503. The page now opens and confirms kiosk, portal with booking, and SMS and e-mail reminders (all vendor claims). Source: https://www.medfarsolutions.com/en/?p=1354
5. MYLE ownership. The earlier file said ownership was not described. New press says MEDFAR is privately held with minority outside investors (Investissement Québec, Walter Capital, CIBC Innovation Banking, BDC Capital). Source: https://www.canhealth.com/2023/04/19/emr-developer-medfar-obtains-30m-investment/
6. Omnimed size. The earlier file quotes 7,700 users, 18,900 appointments a day, "sixty employees" and CEO Xavier Boilard from an undated page. The newly opened page gives 250 institutions and about 2.6 million active patient records and says the founder was Dr. Jean Boilard. The figures differ and we do not know which page version is newer. Source: https://omnimed.com/en/entreprise
7. Ocean forms library. `medical-forms-clinics-and-hospitals.md` says "over 5000 forms" from the library page. The company page now says "over 2,000" forms and questionnaires. Both are vendor pages. We cannot say which is right. Source: https://oceanmd.com/company
8. Pomelo ownership. The earlier file had it as a TELUS product from TELUS's own page. New court and trustee material says Pomelo Health (Chronometriq and Health Myself) went through insolvency in 2021 and the assets were sold to TELUS Health Solutions (the purchase itself is a snippet-based fact). Source: https://www.osler.com/en/expertise/deals-cases/telus-health-solutions-inc
9. Navig. `front-desk-pain-points.md` says receptionists "must" use it from 1 April 2026. The Noovo article (2026-03-21) says the idea is to make it mandatory in all GMF. The receptionist complaint is indirect speech from one GMF, not a measurement. Source: https://www.noovo.info/nouvelles/sante/article/des-questions-de-triage-posees-par-lia-bientot-chez-votre-medecin-de-famille/
10. Carnet santé result delay. Our notes say the 2026 policy moves delays to real time for labs and 7 days for imaging, pathology and cytology by 2027-01-01. The checked press says that is a ministry proposal in a court document of 13 November, not a rule in force. Treat it as proposed until shown otherwise. Source: https://www.protegez-vous.ca/nouvelles/sante-et-alimentation/carnet-de-sante-un-citoyen-poursuit-quebec-pour-avoir-acces-plus-rapidement-a-ses-resultats
11. Omnimed forms and portal. The earlier file had "forms before the visit" and "portal login absent" as snippets from help pages that return 404. The product page opened now lists no portal and no questionnaires, and the infopatient page mentions results follow-up and appointment proposals by secure e-mail or SMS. The earlier wording stays unconfirmed. Source: https://omnimed.com/produit?hsLang=en
12. KinLogix status. The earlier file lists KinLogix as a Quebec EMR with 36 % share (2012). The Nov 2026 table lists six general EMRs without KinLogix, and the French TELUS clinic page does not name it. No end-of-life notice was found, so "dormant" is not proven. Source: https://cdn-contenu.quebec.ca/cdn-contenu/adm/org/sante-quebec/Certification_des_produits_et_services_technologiques__PST_/Tableau_des_certifications_obtenues.pdf

---

## 7. Not found, open questions, questions for a real clinic

### Not found anywhere in the input
- Independent reviews of Omnimed, Medesync (beyond two unreadable snippets), Ofys, Cliniciel, MobileMed, EyeVu, eClinibase, Cristal-Net, Oacis, Ocean, Tap Medical, Phreesia in Quebec.
- Number of clinics or physicians per EMR in Quebec. No FMOQ or FMSQ recent satisfaction survey.
- Any outage history, privacy incident, CAI decision or Vérificateur général text on any clinic EMR.
- Hosting place for Omnimed, MYLE, Ofys, Cliniciel, Jane, GOrendezvous, Ocean, Tap.
- Whether any kiosk reads the RAMQ card other than Omnimed's (vendor claim) and Medesync's barcode scan (vendor claim). The Ocean card reader is not shown to work with the RAMQ card.
- Price of any EMR licence. Only Omnimed kiosk, services rates and public prices of Jane, GOrendezvous are known.
- Whether TELUS plans to end KinLogix or Medesync.
- Results of the CHUM LeoMed trial and whether SeamlessMD is still live at the Montreal Heart Institute.

### Claims dropped
- Not supported by the checker (4): Medesync "paid add-ons rather than one follow-up flow", Chronometriq "booking limited to TELUS EMR clinics", the PQADMÉS payment amounts as read from the vendor-list page, and Colib's claims about GOrendezvous (competitor marketing).
- Could not be opened and dropped (21): Omnimed MSSS 2023 list snippet (replaced by the Nov 2026 table), KinLogix "En révision", PS Suite API incident of 2026-02-06, Pomelo Capterra reviewer, TELUS EMR Mobile "13,000 users", MYLE kiosk integration snippet, MYLE certification snippet (replaced by the table), MYLE price, "not affordable" review, "customisable forms" review, "mostly positive" Capterra score, RVSQ HUB-RDV hint, Richter vesting order, Cristal-Net duplicate guide, Cristal-Net Montérégie DSQ access, Collège des médecins 2023 figure, Médecin du Québec feature-use figure, Bonjour Santé-Hub snippet (replaced by the table), PetalMD Omnimed partnership snippet, PetalMD Capterra listing, and one Medesync Capterra duplicate in the market section.

### Questions to ask a real clinic
1. Which EMR do you use, and how long would it take to get an export of patients and appointments?
2. What do you use today to confirm appointments, and who sends the reminders?
3. How many minutes does a normal arrival take, and what makes it take longer (expired card, stale contact details)?
4. Do you have a kiosk? Who set it up? What does it cost you each month? How often do patients bypass it?
5. How do patients book (phone, RVSQ, Clic Santé, EMR add-on)? Do cancellations from RVSQ or Clic Santé reach your agenda by themselves?
6. After surgery, how do you follow patients today (calls, paper, nothing)? Who makes the calls and how long do they take?
7. Do you use Navig or any triage tool at the desk? How much longer do calls take?
8. What did your EMR vendor charge for add-ons (kiosk, forms, reminders, booking)?
9. Where are your EMR and backups hosted? Who is your privacy officer?
10. Have you ever left an EMR vendor? What did it cost and how long did it take?
11. Would a link-based tool that works beside your EMR be acceptable if it adds no step for the secretary?
12. Which forms do patients fill in before surgery, and who types them into the record?
