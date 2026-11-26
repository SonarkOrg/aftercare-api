# Health insurance card (RAMQ) and patient access — research record

Date of research: 2026-11-26. Not legal advice. Retention periods, consent/notice wording, the privacy impact
assessment (EFVP) and every item marked "privacy officer" are that person's decision.
Companion file: `front-desk-pain-points.md`.

## How to read this

Every fact sits in one of three tiers. Where a fact-check contradicted the original research, the fact-check
version is recorded here.

- **A — Verified from a primary source.** Statute, regulation, government or regulator document that was
  fetched and read in this research round. Statutes: LegisQuébec consolidations « à jour au 15 octobre 2026 »
  (regulations « à jour au 1er juillet 2026 »). The patient-access fact-checker downloaded R-22.1, P-39.1,
  A-29, the Civil Code, R-22.1 r.1, R-22.1 r.2 and A-29 r.7.2 directly; the card fact-checker re-read copies
  another agent had downloaded.
- **B — Likely but unverified.** Search-engine snippets of pages we could not open (all of
  `ramq.gouv.qc.ca` returned 403), vendor material, third-party code, or sources read by one researcher and
  not re-checked.
- **C — Do not assume.** Things the research suggested or the team might take for granted that have no
  support, or that a fact-check found wrong.

Source access limits: `ramq.gouv.qc.ca` (all pages, manuals, infolettres, forms) 403; `web.archive.org`
unreachable; `decisions.cai.gouv.qc.ca` 403. **No RAMQ page was read by anyone.** A human should read the
RAMQ pages listed in section 8 before any of tier B is built on.

---

## 1. The card

### A — Verified

| Fact | Source |
|---|---|
| The card must carry at least: NAM; birth surname and usual given name; (narrow legacy case) spouse's surname; date of birth and sex; expiry date; photograph; signature | Règlement A-29, r. 7.2, art. 8 |
| Sex marker is « M », « F » or « X » and may reflect gender identity | A-29 r. 7.2 art. 8, last par. (décret 1429-2024) |
| No photo or signature for under-14s. For 75+ the no-photo card is the default unless the person supplies a photo. Also: some care-facility residents, persons under tutorship represented by the Curateur public, residents of Annexe I localities, medical certificate | A-29 r. 7.2 art. 8.0.1–8.0.3 |
| A card reference number is printed on the back, separate from the NAM | quebec.ca SAG account-creation page (updated 19 June 2025) |
| The regulation says nothing about machine-readable elements (barcode, stripe, chip) | A-29 r. 7.2 |
| Hospital cards at the MUHC stopped on 28 Aug 2025; "the health insurance card (RAMQ) will be used to identify patients" | MUHC, 27 Aug 2025 |

### B — Likely but unverified

| Claim | Basis |
|---|---|
| A 1D barcode represents the NAM and "contains no other information" | snippet of RAMQ "Using your Health Insurance Card" |
| Cards issued since 24 January 2018 have an additional 2D barcode containing "information such as" first names, surname and date of birth; the barcode moved to the back in 2018 | RAMQ snippets (page and 2018 infolettre) |
| Pre-2018 cards remain valid until they expire, so both generations circulate | CNW release, opened by one researcher, not re-checked |
| The front shows either the spouse's name or a card sequence number | snippet of a RAMQ manual |
| Validity is "4 to 8 years", 1 year for a newcomer's first card; valid until the last day of the expiry month | RAMQ snippets (the original report's "generally 8 years" was corrected by the fact-check) |
| X-marker cards issued since 10 October 2024 | snippet (RAMQ infolettre, INSPQ) |
| Embossing ends "à compter de l'hiver 2029"; RAMQ is surveying practices that rely on the imprint | snippet of RAMQ infolettre 016 (22 April 2026) |
| RAMQ tells professionals the NAM « peut être saisi manuellement… ou être lu par un lecteur » and that reading the barcode « évite les erreurs de transcription » | RAMQ snippets |
| The 2D code is PDF417 with line-prefixed fields `CNAM`, `CPRN`, `CNOM`, `CEPO`, `CSEQ`, `CEXP` (YYYY-MM), `CDTN`, `CSEX` and a `ZQ…` line | one npm package (`@parselo/scanner-core` 0.4.1) whose own comment says "Reverse-engineered from a single real card; treat as best-effort" |
| A Quebec billing app (Xacte) reads the barcode of old and new cards and also offers OCR | vendor blog, opened by one researcher |
| Omnimed's kiosk recognises the patient from the card barcode | vendor brochure, opened by researchers, not re-checked |

### C — Do not assume

1. **Any barcode symbology, payload or field layout.** Unpublished. Test real cards (pre-2018 and post-2018)
   with a 2D scanner before writing a parser.
2. **That the 2D code carries expiry, sequence number or sex.** Single reverse-engineered source.
3. **That there is no magnetic stripe — or that there is one.** No source either way; the only "magnetic
   stripe" hit described another province's card. Do not build a mag-stripe workflow.
4. **That the card is photo ID.** Not for under-14s, not by default for 75+, and others.
5. **That cards last 8 years.** Store the actual expiry year-month.
6. **That a card that looks valid means the person is eligible.** Eligibility can lapse while the card looks
   valid (snippet).
7. **That the winter-2029 end of embossing is exact.**

---

## 2. The NAM (numéro d'assurance maladie)

### A — Verified

- Composition (MSSS « Feuillet Marqueur X », 24-302-01W): first three letters of the surname, first letter
  of the given name, last two digits of the birth year, birth month (**+50 for female biological sex**), birth
  day, then a two-character « code administratif de la RAMQ ». Example: « BOUF 9401 1419 = masculin /
  BOUF 9451 1419 = féminin ». (Read by the researcher and the card fact-checker; the second fact-checker
  used a copy.)
- The X marker « ne modifie pas le numéro d'assurance maladie (NAM) qui indique le sexe biologique ». The NAM
  and the card's M/F/X marker are independent by design.
- The letters come from the **birth** surname and usual given name (A-29 r. 7.2 art. 8).
- Under LRSSS art. 2 al. 2 the NAM is a health and social services information when attached to health
  information or « recueilli en vue de l'enregistrement, de l'inscription ou de l'admission… ou de sa prise
  en charge ».
- A-29 r. 7.2 art. 28.1: RAMQ may send « les algorithmes de calcul et les autres mécanismes qu'elle utilise
  pour valider les renseignements » to accredited professionals or their billing agency, for use
  « exclusivement » on data sent to RAMQ; misuse ends accreditation (art. 26). The text concerns billing
  data in general.

### B — Likely but unverified

- « 12 caractères dont les 4 premiers sont des lettres et les 8 autres des chiffres » (RAMQ infolettre as
  quoted by a third-party validator). Consistent with the verified composition.
- The 11th digit separates people whose first 10 characters collide and the 12th is a check digit (uncited
  French Wikipedia only).

### C — Do not assume

1. **That a check-digit algorithm is known.** Four searches found none; the MSSS leaflet does not even call
   the ending a check digit. A researcher's recollection of an EBCDIC/weights/mod-10 method was from memory and
   could not be found: **do not implement it**, do not hard-reject on any home-made check character, and do
   not label the 12th character a "check digit" in UI or code.
2. **That art. 28.1 gives us a route to an official NAM validator.**
3. **That sex or gender can be derived from the NAM for display.**
4. **That the century can be derived** (two-digit year), or that the letters match the patient's current name.
5. **That the NAM on a file belongs to that patient.** A child under one may be seen on the parent's card
   (Protecteur du citoyen page, fetched).

### Validation rule to implement (follows from the above)

- Normalise: strip spaces, uppercase.
- Structure: `^[A-Z]{4}\d{8}$`; month in 01–12 or 51–62; day 01–31.
- Soft cross-check with the date of birth on file (YY, MM mod 50, DD). Mismatch = warning, never a block.
- No check-digit rejection. No sex inference. No comparison of the letters against the current name as a block.

---

## 3. Legal constraints on asking for, reading and capturing the card

### A — Verified

| Rule | Source |
|---|---|
| « La production de la carte d'assurance maladie ou de la carte d'admissibilité ne peut être exigée qu'à des fins liées à la prestation de services ou à la fourniture de biens ou de ressources en matière de santé ou de services sociaux dont le coût est assumé par le gouvernement, en tout ou en partie, directement ou indirectement, en vertu d'une loi dont l'application relève du ministre de la Santé et des Services sociaux » | Loi sur l'assurance maladie (A-29) art. 9.0.0.1 |
| A person may not « confier à un tiers, prêter, donner, vendre » the card and « nul ne peut exiger ni accepter » that, except an « établissement » (LGSSS and the Inuit/Naskapi and Cree acts, art. 1 o)). Fine 500 $ to 5 000 $ | A-29 art. 9.1, 9.2 (art. 9.1.1 covers holding someone else's card) |
| A « cabinet privé de professionnel » and a « centre médical spécialisé » are health-sector organisms under LRSSS | R-22.1 Annexe II par. 1–2 |
| P-39.1 (private-sector act) does not apply to LRSSS information held by such an organism, or by another person « pour le compte de ce dernier » | P-39.1 art. 3 par. 3 |
| « Un organisme ne peut recueillir que les renseignements nécessaires à la réalisation de sa mission… »; the person must be informed at collection (six items, including retention period and the right to restrict access) | R-22.1 art. 13, 14 |
| For non-health personal information under P-39.1: no refusal of service for declining to give non-necessary information; « En cas de doute, un renseignement personnel est réputé non nécessaire » | P-39.1 art. 9 |
| CAI fact sheet for businesses (2020): presenting an ID is generally sufficient; collecting its contents or copying it « (de quelque façon que ce soit) ne sont d'ordinaire pas nécessaires »; consent does not cure a non-necessary collection; one decision ordered a business « de ne plus conserver de copies de pièces d'identité ». Health-card row: « Exigible : Pour la prestation de soins ou la fourniture de biens ou de services en santé (art. 9.0.0.1) ». The sheet is general information (« ne lie pas la Commission ») and addresses P-39.1 businesses | CAI, `CAI_FIC_Pieces_ID_Entreprises.pdf` |
| Without a valid card the patient pays and has one year to claim reimbursement; exceptions: emergencies, children under one (parent's card), 14–17 consulting without parental permission | Protecteur du citoyen, 5 March 2025 |

### Readings of those texts (fact-checked)

- **Presenting the card and having it read at the desk is permitted.** Art. 9.1 forbids *entrusting or
  keeping* the card; the original report's heading "may not be handed over to a clinic" was overstated.
- **A private clinic cannot keep the physical card** (it is not an « établissement »). Confirmed as a
  reading; the LGSSS definition itself was not read.
- **A clinic cannot demand the card for care that is not publicly funded.** Art. 9.0.0.1 limits *demanding
  production of the card*. It does **not** by itself forbid recording a NAM; what limits collection is
  necessity (LRSSS art. 13). Whether to hold a NAM for non-insured care (e.g. privately paid surgery
  follow-up) is a privacy-officer decision, not settled either way.

### B — Likely but unverified

- CAI decisions (a staffing firm, 2015; file 1018144-S, 2021, the health ministry photographing health
  cards) found a card copy/photo not necessary to verify identity. Snippets only; decisions not read.
- "We hold the data on the clinic's behalf, so LRSSS rules flow to us by contract" — inference, consistent
  with R-22.1 art. 5; the specific obligations on a service provider were not read.
- RAMQ « Vérification de l'admissibilité »: real-time eligibility check; form 4122 for administrative staff
  using the RAMQ online service, form 4123 for staff using billing software (B2B) or for the software
  developer, who must integrate the B2B application first. Snippets only.

### C — Do not assume

1. That any text says a clinic **may** scan, copy or record the card. None was found, for or against; no CAI
   guidance specific to clinics exists that we could find.
2. That requests for a *copy* of the card by other bodies (Collège des médecins, MSSS forms) justify our
   storing one. Not verified.
3. That every customer clinic is an LRSSS « cabinet privé de professionnel » (only a cabinet « au sens de la
   LGSSS » counts; legal form not checked).
4. That we can call RAMQ's eligibility service. Our eligibility for B2B access is unknown.
5. That the card can be required or used as general ID, or as a login/identity factor.

### What this means for storage (consistent with the existing hard rules)

- **Never store** an image, photo, scan or video frame of a card; never upload a frame to our server or a
  third party; never keep the raw barcode payload.
- **May store** (necessity under art. 13, privacy officer confirms): NAM encrypted with `PhiCrypto` and shown
  masked; expiry as year + month; the card sequence number as a separate short field if needed.
- NAM is optional per patient; never a primary key, link code, login factor or URL component; never logged.
- UI wording: "format OK / expires MM-YYYY", never "valid with RAMQ" or "eligible". A staff-set "verified with
  RAMQ" flag is the only honest way to record an external check today.

---

## 4. Scanning technology: options and recommendation

Sizes and browser-support figures below were measured or read by one researcher (npm registry, `npm pack`,
caniuse, vendor docs) on 2026-11-26 and were **not** independently re-checked. The card-side premise (which
barcodes exist) is tier B.

| Option | Bundle cost | Works where | Hardware | Privacy | Verdict |
|---|---|---|---|---|---|
| Manual typing | 0 | everywhere | none | local | **Mandatory baseline** |
| USB 2D imager in keyboard ("wedge") mode | a few kB of our own code | every browser | about CAD 240–450 per desk (Zebra DS2208, Honeywell Voyager XP 1470g; listings, not verified) | nothing leaves the PC | **Primary accelerator** |
| Magnetic-stripe reader | — | — | — | — | No evidence the card has a stripe; do not build |
| WebHID / Web Serial | 0 | Chromium desktop only; Chrome blocks keyboard-class HID so the scanner must be reprogrammed | same scanner | local | Skip |
| Native `BarcodeDetector` | 0 | Android, macOS, ChromeOS; not Windows desktop reliably, not Firefox, disabled in Safari/iOS | device camera | on-device | Progressive enhancement only, after `getSupportedFormats()` |
| Camera + `zxing-wasm` 3.1.8 (reader wasm 946 kB raw / 411 kB gzip; JS 43 kB / 12 kB gzip; MIT wrapper over Apache-2.0 zxing-cpp; reads PDF417, DataMatrix, QR, Aztec, Code 128, Code 39) | about 425 kB gzip, lazy | phone/tablet rear camera good; fixed-focus desktop webcams weak | none | on-device **only if the wasm is self-hosted** | **Fallback** |
| OCR of the card front (`tesseract.js` 7.0.0: core wasm 2.87 MB / 1.06 MB gzip + French data 707 kB gzip) | about 2 MB gzip, lazy | unproven on glossy holographic cards; no published accuracy test on RAMQ cards | none | on-device if self-hosted | Not now |
| Phone hand-off (desk shows QR with one-time pairing token; phone decodes and posts decoded text) | reuses the camera decoder | depends on phone and network | none | value transits our server | Later phase; needs security design |

### Recommendation

1. **Typing always works.** Every scan option only pre-fills the same fields and fails silently back to typing.
2. **Primary: USB 2D imager in keyboard mode** into a dedicated "scan or type" NAM field. Write a small
   in-house listener (Enter suffix, inter-key speed threshold, minimum length, uppercase normalisation, NAM
   structure validation) rather than adding onScan.js (last release 2020). Ship a one-page scanner setup
   sheet (keyboard mode, Enter suffix, keyboard layout matching Windows).
3. **Fallback: camera scan with lazy, self-hosted `zxing-wasm`** (own lazy chunk; initial bundle budget
   650 kB is untouched), using native `BarcodeDetector` where available.
4. **Later, if wanted:** phone hand-off. **Not now:** OCR, WebHID, Web Serial, mag-stripe, imprint.
5. **Before coding any parser:** obtain real cards of both generations and record what the 1D and 2D codes
   actually contain. Until then, a scan is assumed to yield the NAM only.

### Pitfalls recorded

- A keyboard-wedge scan types into whatever has focus. A scan landing in a search box that mirrors its query
  to the URL, or in a notes field, breaks "no PHI in URLs". Guard the listener and the focus.
- JavaScript cannot tell a scanner from a keyboard; a suffix key is more reliable than timing alone. Keys
  typed during a scan get mixed into it.
- Scanner/OS keyboard-layout mismatch corrupts characters (documented by Odoo). A 12-character alphanumeric
  NAM should survive US vs Canadian-French layouts (inference); a 2D payload with accents or separators may
  not. Caps Lock can flip case.
- `zxing-wasm`, `barcode-detector` and `tesseract.js` all fetch wasm/data from a public CDN (jsDelivr etc.)
  by default. That breaches the front-end "no CDN assets" rule and sends traffic to a third party. Override
  (`prepareZXingModule({ overrides: { locateFile } })`) and self-host; `ZXING_WASM_SHA256` verifies the file.
- Camera: request a high-resolution rear camera (a wide PDF417 "would ideally be at least 1156 pixels wide");
  iOS needs `<video autoplay playsinline>`; release camera tracks on stop; decode frames in memory and
  discard them.
- Phone hand-off: RFC 10027 (BCP 247, Aug 2026, partly read) says the two devices have "no technical
  mechanisms … to establish mutual authentication". Minimum: start only from an authenticated staff session,
  token bound to that staff member and form, single-use, expires in a minute or two, rate-limited, an
  `AccessPolicy` row, desk shows and confirms the value before saving, value never in a URL or log.
- Any camera feature and the hand-off go to the privacy officer for the EFVP.

Sources: https://github.com/axenox/onscan.js ;
https://www.odoo.com/documentation/18.0/applications/inventory_and_mrp/barcode/setup/device_troubleshooting.html ;
https://caniuse.com/mdn-api_barcodedetector ; https://developer.chrome.com/docs/capabilities/shape-detection ;
https://developer.mozilla.org/en-US/docs/Web/API/Barcode_Detection_API ;
https://raw.githubusercontent.com/Sec-ant/zxing-wasm/main/README.md ; https://github.com/Sec-ant/barcode-detector ;
https://github.com/zxing-js/library ; https://caniuse.com/webhid ; https://caniuse.com/web-serial ;
https://developer.chrome.com/docs/capabilities/hid ;
https://github.com/naptha/tesseract.js/blob/master/docs/performance.md ;
https://github.com/naptha/tesseract.js/blob/master/docs/faq.md ; https://www.rfc-editor.org/rfc/rfc10027.html ;
https://www.xacte.net/en/blog/automatic-nam-scanning-xacte ;
https://newswire.ca/fr/news-releases/nouveau-visuel-et-mesures-de-securite-renforcees-pour-la-carte-dassurance-maladie-670549483.html

---

## 5. Patient access and delegation: the legal picture

Statute references are to the LRSSS (Loi sur les renseignements de santé et de services sociaux, chapitre
R-22.1) unless stated. All tier-A rows were confirmed by the fact-check against LegisQuébec.

### A — Verified

**Framework**

| Rule | Article |
|---|---|
| A private clinic or CMS is an LRSSS organisme; LRSSS, not P-39.1, governs its health information | Annexe II; P-39.1 art. 3 par. 3 |
| Collect only what is necessary; inform at collection | art. 13, 14 |
| An EFVP is required for the technology project, and the project must allow the structured export (a prior EFVP on a certified product can stand in) | art. 106 |
| Annexe II organisms must evaluate logging mechanisms « le cas échéant » and the communications register yearly, and analyse accesses, uses and communications at least once a year | R-22.1 r.2 art. 6, 7 |

**The patient's own rights**

| Rule | Article |
|---|---|
| Right to be informed of and access one's information. Refusal only « momentanément », on a health or social-services professional's opinion of likely « préjudice grave pour sa santé », with documented reasons and a set moment when access opens | art. 17 |
| Information supplied by a third party that would identify them is excluded, unless supplied by an intervenant in the exercise of functions or the third party consents in writing | art. 20 |
| Formal route: written request to the privacy officer with proof of identity and capacity; the article « ne restreint pas la possibilité… d'avoir accès à un renseignement par tout autre moyen mis à sa disposition » (basis for a self-serve portal) | art. 32 |
| Reply « avec diligence et au plus tard dans les 30 jours »; silence is refusal. Assistance of a professional on request. Free, on site or remote, with a copy (art. 66 applies once a formal request is granted) | art. 34, 35, 66 |
| Right to know the name of whoever accessed, used or received the information, with date and time — **in force** | art. 18 |
| The duty to log all accesses is marked **« Non en vigueur »** in the 15 Oct 2026 consolidation; no in-force date found | art. 103 |
| Meanwhile: a register of communications (type of information, recipient, purpose and justification); art. 18 is exercised through it. It covers communications, not internal accesses, and excludes communications to the person and linked persons | art. 265 |
| Rectification if « inexact, incomplet ou équivoque » or unlawfully collected/kept; a refused request must on request be recorded with the item; corrected copy free; forwarded to prior recipients on request | art. 19, 37, 67, 68 |
| Restriction of a named intervenant or category from specific information; overridable only if life or integrity is at risk and consent cannot be obtained in time. Services cannot be compromised | art. 7, 10 |
| The restriction notice is written and signed, names the person, the intervenant or category and the information; made by parent/tutor for under 14; withdrawable or modifiable at any time in writing; a designated person or the receiving intervenant explains the consequences | R-22.1 r.1 art. 3, 4; r.2 art. 4 |
| Refusals for the future: grief-process access by spouse/close relative, cause-of-death access, researchers, use of name and contact details for donation solicitation | art. 8 |
| Computerised information « recueilli auprès de la personne concernée, et non pas créé ou inféré » is communicated « dans un format technologique structuré et couramment utilisé » unless serious practical difficulty. LRSSS art. 66 has no transfer-to-third-party clause (P-39.1 art. 27 does) | art. 66 al. 2 |

**Minors**

| Rule | Article |
|---|---|
| Consent for a minor under 14 is given by the holder of parental authority or tutor; a minor of 14+ consents personally « à moins que la loi ne prévoie un consentement par le titulaire de l'autorité parentale » | art. 6 al. 4; C.c.Q. art. 17 |
| A minor under 14 has **no personal right** to be informed of or access their information (except through a lawyer in judicial proceedings) | art. 21 |
| Parent/tutor of a minor under 14 has access and rectification, unless the DPJ determines likely harm in listed youth-protection situations | art. 23 |
| Parent/tutor of a 14–17 minor has access **only if** the organisme, after consulting the minor, considers no harm to health or safety would likely result; the DPJ is also consulted in art. 23 situations; al. 2 excludes some youth-protection information outright | art. 24 |

**Adults who cannot act alone, and death**

| Rule | Article |
|---|---|
| Tutor or mandatary of an incapable adult has full access and rectification | art. 26 |
| Anyone who may consent to care for another has access « à condition que cela soit nécessaire à l'exercice de ce pouvoir ». A spouse, close relative or person showing a particular interest consents to care for an unrepresented incapable adult, so this can reach an informal caregiver, need-limited | art. 22; C.c.Q. art. 15 |
| A person swearing intent to seek tutorship, homologation of a mandate or temporary representation gets access to the assessment reports, only if the assessment concludes incapacity | art. 25 |
| After death: heirs, liquidators, successible, particular legatee, insurance/death-benefit beneficiaries (as needed for their rights); spouse/close relative for grief unless refused under art. 8; cause of death; genetically linked persons; parent of a deceased child under 14 (excluding psychosocial information) | art. 27–31 |

**Government portal (for comparison and vocabulary)**

| Fact | Source |
|---|---|
| Carnet santé Québec is for 14+; under-14 information is « intégrée à celle de leurs parents »; excludes persons « sous tutelle, sous curatelle ou dans une situation où une autre personne vous représente »; offers « donner accès à une personne de confiance » and the list of intervenants who accessed the information | quebec.ca Carnet page (updated 28 Jan 2026) |
| MSSS DSQ policy (2026): medications and laboratory (excluding pathology/cytology) in real time; imaging, pathology, cytology 7 days after filing; effective « au plus tard le 1er janvier 2027 »; history limits 5 years (medications, imaging) and 3 years (labs); a request for another person needs « une procuration originale écrite… ou une copie du document prouvant la représentation légale » — the Ministry's rule for DSQ requests, not binding on a clinic | MSSS 26-715-01W |
| The 30-day delay was challenged; the Superior Court rejected the stay on 3 Feb 2026; the grounds are the Charters, not LRSSS art. 17 | Fortier c. PGQ, 2026 QCCS 454 |
| SAG account: 14+, own name only, one email per account; proof by NAM, NAS, plus a notice-of-assessment number or a card reference number; a mailed secret (up to 15 days) can replace only one missing item; in-person help at SAAQ centres | quebec.ca SAG page (19 June 2025) |
| Public-sector portability guidance: CSV, XML, JSON suitable; image or PDF not; data « générés par son activité » (histories) is in scope. This page interprets the public-sector act (A-2.1), not LRSSS or P-39.1 | quebec.ca portability page (updated 23 Nov 2026) |

### B — Likely but unverified

- RAMQ « gestion des accès » (9 Feb 2026): a capable person can give access to another capable person;
  revocable at any time; the delegate can renounce and needs their own SAG account. Snippet only.
- RAMQ: 14–17 year-olds "may not grant anyone else access… nor may you access other health booklets".
  Snippet only.
- As vendor we hold information « pour le compte » of the clinic so LRSSS obligations reach us by contract
  (inference; depends on the contract and the clinic's legal form).
- Comparators (not re-checked): MyChart at MaineHealth uses age-banded proxy tiers with automatic
  transitions; the Swiss EPD requires each representative to have their own electronic identity and keeps an
  access log the patient cannot delete; France's Mon espace santé lets a professional hide a document from
  legal representatives. US study (Steitz et al., JAMA Netw Open 2023, n=8,139): 95.7% preferred immediate
  release of results. French "1 month notice / 3 months auto-release" timings are snippet-only.

### C — Do not assume

1. **That a 14–17 patient can delegate access**, or that a capable-14+ "personne de confiance" grant is
   lawful for minors. LRSSS has no delegation article (the basis would be consent under art. 6) and the
   government portal reportedly forbids it. Privacy officer decides.
2. **That a parent keeps access after the 14th birthday**, or that reception may "add mom" to a teen's file.
   Art. 24 requires a recorded opinion after consulting the minor.
3. **That an under-14 patient can have their own file view or account.** Art. 21.
4. **That informal caregivers have no rights** (art. 22 can apply) **or full rights** (need-limited only).
   The research report's heading "an informal caregiver does not" was wrong as stated.
5. **That a category-wide 7-day hold is a legal norm for a clinic.** It is the Ministry's DSQ policy, under
   Charter challenge. LRSSS supports only an individual, documented, temporary hold by a professional
   (art. 17). Clinician and privacy officer decide; whether the 2026 policy is already live was not
   established.
6. **That access logging is already mandatory**, or that the art. 265 register covers internal accesses.
7. **That portability covers only what the patient typed.** Activity-generated data may be in scope; the
   only official format guidance is written for public bodies. PDF alone is not a portable format.
8. **That a restriction "has no end date" or can be a simple toggle.** It is a signed written notice with a
   staff explanation step, changeable in writing at any time.
9. **That SAG can be used by a private vendor** (the service page is titled « à l'intention des organismes
   publics »), or that any Quebec text sets an identity-assurance level for a clinic portal. None was found.
10. **That "identity confirmed at the desk" can rest on the health card alone** (see section 1, C-4, and
    art. 9.0.0.1).
11. **That the Carnet delegation is all-or-nothing** (researcher's inference, no source).
12. **That delegation survives death.** Art. 27–31 open a separate regime.

### Design consequences that follow directly from tier A

- Two distinct relationships, not one: (a) **legal representative** — parent/tutor of an under-14 (art. 23),
  tutor/mandatary of an incapable adult (art. 26) — verified by staff, not revocable by the patient;
  (b) **patient-granted access** for a capable adult — scoped, expiring, revocable. Each delegate has their
  own identity; no shared credentials. Whether (b) is open to 14–17 is undecided (C-1).
- Automatic transitions: parental access ends at the 14th birthday; every delegation ends at death.
- A per-item "withheld temporarily by a professional" state with reason and release moment (art. 17);
  masking of third-party-identifying notes (art. 20).
- "Request a correction" and "restrict a staff member" are privacy-officer workflows with statutory shapes,
  not direct edits or toggles; an audited break-glass exists only for life or integrity.
- "Download my file": a readable copy (access) plus a structured export (JSON/FHIR) (art. 66 al. 2).
- The patient-visible access journal (who, role, what, date, time, including delegates and outside
  disclosures with purpose) satisfies art. 18 now and matches art. 103 when it comes into force. How to avoid
  revealing a 14–17 patient's confidential care to a parent through the log or notifications is open.
- `/q/{code}` links remain suitable for a single task. Whole-file access and delegation need stronger
  identity; the required level is undefined in Quebec texts (C-9).

---

## 6. Items to put to the privacy officer

1. May the clinic record a NAM for care that is not publicly funded (art. 9.0.0.1 vs LRSSS art. 13)?
2. Art. 14 collection notice wording for the NAM, expiry and any scan feature.
3. Camera decoding and phone hand-off in the EFVP (art. 106); whose phone may be used.
4. Storage of proof-of-representation documents (record type/date/expiry vs keep a copy).
5. Delegation for 14–17; art. 24 procedure and how the "consulted the minor" opinion is recorded.
6. Result-release holds: categories, duration, who sets them.
7. Identity assurance for whole-file access; second factor; fallback proofing.
8. Retention of the access journal and whether it is immutable to the patient.
9. Portability scope (activity-generated data) and export format.
10. Reception's permission to enter a NAM (today `PUT /api/patients/*/health-number` is CLINICAL_WRITE).

## 7. Open technical questions

1. What the 1D and 2D codes on real cards contain (both generations); symbology; magnetic stripe yes/no.
2. Whether RAMQ will grant B2B eligibility-check access (form 4123) to a non-billing product.
3. Duplicate detection needs a keyed blind index of the NAM (none exists; `health_number_enc` uses a random IV).
4. The exact RAMQ billing rule for expired/unpresented cards in clinics.

## 8. Sources

Primary, read:
- Loi sur l'assurance maladie (A-29): https://www.legisquebec.gouv.qc.ca/fr/pdf/lc/A-29.pdf
- Règlement A-29, r. 7.2: https://www.legisquebec.gouv.qc.ca/fr/document/rc/A-29,%20r.%207.2
- LRSSS (R-22.1): https://www.legisquebec.gouv.qc.ca/fr/pdf/lc/R-22.1.pdf
- R-22.1, r. 1: https://www.legisquebec.gouv.qc.ca/fr/document/rc/R-22.1,%20r.%201
- R-22.1, r. 2: https://www.legisquebec.gouv.qc.ca/fr/document/rc/R-22.1,%20r.%202
- P-39.1: https://www.legisquebec.gouv.qc.ca/fr/pdf/lc/P-39.1.pdf
- CAI fact sheet: https://cai.gouv.qc.ca/uploads/pdfs/CAI_FIC_Pieces_ID_Entreprises.pdf
- CAI « Pièces d'identité » page: https://www.cai.gouv.qc.ca/protection-renseignements-personnels/sujets-et-domaines-dinteret/pieces-identite
- MSSS « Feuillet Marqueur X »: https://santelaurentides.gouv.qc.ca/fileadmin/internet/cisss_laurentides/Espace_employe/2024/EDI/Feuillet_Marqueur_X.pdf
- MSSS DSQ access policy 2026: https://publications.msss.gouv.qc.ca/msss/fichiers/2026/26-715-01W.pdf
- Carnet santé: https://www.quebec.ca/sante/vos-informations-de-sante/carnet-sante-quebec/
- LRSSS citizen page: https://www.quebec.ca/sante/vos-informations-de-sante/loi-renseignements-sante-services-sociaux
- SAG account creation: https://www.quebec.ca/gouvernement/identite-numerique/authentification-gouvernementale/comment-creer-compte-service-authentification-gouvernementale
- Portability guidance (public sector): https://www.quebec.ca/gouvernement/travailler-gouvernement/normes-gouvernance-pratiques-internes/protection-des-renseignements-personnels/acces-aux-renseignements-personnels/droit-portabilite
- Protecteur du citoyen: https://protecteurducitoyen.qc.ca/en/node/1347
- MUHC: https://muhc.ca/news-and-patient-stories/news/important-change-hospital-cards-are-being-phased-out-muhc
- Fortier c. PGQ, 2026 QCCS 454 (read by the fact-checker; no URL recorded)

Not readable (403) — a human should read these:
- https://www.ramq.gouv.qc.ca/en/citizens/health-insurance/using-card
- https://www.ramq.gouv.qc.ca/SiteCollectionDocuments/professionnels/infolettres/2026/info016-26.pdf
- https://www.ramq.gouv.qc.ca/fr/professionnels/optometristes/services-en-ligne/Pages/verification-admissibilite.aspx
- https://www.ramq.gouv.qc.ca/fr/professionnels/developpeur-logiciels/applications-echange-interentreprises-b2b
- https://www.ramq.gouv.qc.ca/SiteCollectionDocuments/professionnels/formulaires/4122.pdf
- https://www.ramq.gouv.qc.ca/en/news/2026-02-09/new-feature-quebec-health-booklet
- https://decisions.cai.gouv.qc.ca/cai/ss/fr/520923/1/document.do (link-to-file match not confirmed)

Secondary / third-party (tier B):
- https://www.omnimed.com/hubfs/Mat%C3%A9riel%20design/omnimed_brochure_commande%20borne%202025.pdf
- https://registry.npmjs.org/@parselo/scanner-core/-/scanner-core-0.4.1.tgz
- https://tools.tnaado.ca/canadian/ramq-number-validator/
- https://fr.wikipedia.org/wiki/R%C3%A9gie_de_l%27assurance_maladie_du_Qu%C3%A9bec
- https://www.protegez-vous.ca/nouvelles/sante-et-alimentation/carnet-de-sante-un-citoyen-poursuit-quebec-pour-avoir-acces-plus-rapidement-a-ses-resultats
- https://www.protegez-vous.ca/nouvelles/sante-et-alimentation/qui-a-consulte-votre-dossier-medical-en-ligne
- https://www.mainehealth.org/patients-visitors/make-most-your-care-mychart/mychart-proxy-access
- https://www.e-health-suisse.ch/upload/documents/Fiche_information_Representation_DEP.pdf
- https://www.e-health-suisse.ch/upload/documents/Fiche_information_Securite_donnees_DEP.pdf
- https://www.esante-occitanie.fr/app/uploads/2026/07/MEMO_MES_adolescents.pdf
- https://pmc.ncbi.nlm.nih.gov/articles/PMC10028486/
