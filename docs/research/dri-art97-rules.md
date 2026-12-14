# DRI particular rules (LRSSS art. 97): what exists and whether it binds an Annex II clinic

Ticket: `docs/tickets/PRIV-A-32-dri-art97-rules.md` (EFVP action A-32). Research date and access date for every
source below: **2026-12-14**. This file reports what the texts say; it takes no legal position. The privacy officer
or a lawyer concludes.

Tiers (same as the other research files):
- **[A] Verified**: a primary source I opened and read.
- **[B] Likely, unverified**: search-result snippet only, or the source is a secondary document.
- **[C] Do not assume.**

## 1. Bottom line

1. LRSSS art. 97 and art. 98 exist, bind **organismes** (and an Annex II private clinic is an organisme: art. 4 par. 2
   and Annex II par. 1) **[A]**. So the statute itself does not exclude clinics from DRI rules.
2. The only DRI particular rule whose text I could open is the **2013 rule on certification**. Its own scope article
   names "une personne ou une société qui exploite un cabinet privé de médecin" but limits that case to "actifs
   informationnels auxquels s'applique la LPCRS" **[A]**. The EFVP §7.6 reading is confirmed.
3. Other 2013 particular rules (security, technical agents, registers...) are known **by title only**. Their host
   `ti.msss.gouv.qc.ca` was unreachable from this environment, so I could not read their scope articles **[B]**.
4. No rule newer than 2013 was found, and I found no list of rules "currently applicable to Annex II clinics". Whether
   any rule binds a clinic is **not settled by a primary source I opened** -> the query in
   `docs/compliance/correspondance/dri-question.md` is needed (ticket item 2).

## 2. The statute (all [A], R-22.1 PDF text, "à jour au 15 octobre 2026", already in the scratchpad from the EFVP fact-check; 2026-12-14 re-read)

Source: https://www.legisquebec.gouv.qc.ca/fr/pdf/cs/R-22.1.pdf (local copy `efvp-fcheck-z3/dl/R-22.1.txt`; a fresh curl of
this exact URL returned an HTML error page, the `lc` URL listed by search, https://legisquebec.gouv.qc.ca/fr/pdf/lc/R-22.1.pdf, was not re-fetched).

- **Art. 97, who it binds** (first sentence): "Le dirigeant réseau de l'information désigné par le ministre en
  application de l'article 8 de la Loi sur la gouvernance et la gestion des ressources informationnelles des
  organismes publics et des entreprises du gouvernement (chapitre G-1.03) définit **à l'endroit des organismes**, dans
  l'exercice des fonctions qui lui sont dévolues en vertu de l'article 10.1 de cette loi et en cohérence avec les
  règles de gouvernance des renseignements visées à l'article 90, des règles particulières applicables en matière de
  gestion des renseignements qu'ils détiennent portant notamment sur :" 1° security management and guiding principles;
  2° protection and confidentiality of information in any technological product or service; 3° identity management;
  4° access authorisations and authentication levels; 5° physical and logical security, incident and risk management;
  6° categorisation of information; 7° accountability on security of the products used by organismes.
- Art. 97 last paragraph: "Ces règles particulières entrent en vigueur après leur approbation par le ministre de la
  Cybersécurité et du Numérique. **Elles ne sont pas soumises à la Loi sur les règlements** (chapitre R-18.1)." So they
  are not published in the Gazette officielle as regulations; I found no Gazette publication, which is consistent.
- **Art. 98**: the DRI "s'assure du respect des règles particulières qu'il définit" and may, by a peremptory demand, require
  "de tout organisme la production ... de tout renseignement ou de tout document permettant de vérifier le respect de ces
  règles particulières"; the organisme must comply within the time fixed.
- **Art. 4**: "est un organisme du secteur de la santé et des services sociaux ... 2° une personne ou un groupement visé à
  l'annexe I ou à l'annexe II". **Annexe II par. 1°**: "une personne ou un groupement qui exploite un cabinet privé de
  professionnel au sens de la Loi sur la gouvernance du système de santé et de services sociaux (chapitre G-1.021) ...".
- **Art. 263** (transition): the particular rules defined under LMSSS art. 5.2 and LGGRI art. 10.1 "sont réputées avoir été
  définies en application de ce dernier article et de l'article 97 de la présente loi jusqu'à ce qu'elles soient
  remplacées ou abrogées en vertu des articles 92 ou 97". So the 2013 rules continue as art. 97 rules **[A]**.
- **Art. 262**: a product certified or homologated under the DRI rules "est considéré comme certifié" under the art. 92 regulation.
- Where art. 97 is used as a standard: art. 77 par. 2° b (contract protection measures must comply "aux règles
  particulières définies par le dirigeant réseau de l'information en vertu de l'article 97"), art. 60 (centre d'accès), and the
  research-authorisation test (3° "mesures de sécurité ... conformes aux règles de gouvernance ... et aux règles particulières ... art. 97")
  **[A]**. The MSSS guide 24-522-03W says (s. 9.3.1.3) an organisme must evaluate its technological products at least every two years
  and "à chaque fois qu'est modifiée une règle particulière définie par le dirigeant du réseau de l'information applicable à un tel produit ou un tel service
  (art. 17 du Règlement sur la gouvernance)" **[A]** (https://publications.msss.gouv.qc.ca/msss/fichiers/2024/24-522-03W.pdf, opened by curl + pdftotext).
- Art. 92-93 certification regulation: none exists (EFVP §7.6, unchanged). R-22.1 art. 268 keeps LPCRS (P-9.0001) data accessible under that
  law until art. 220 is in force **[A]**; I did not check whether art. 220 is in force.

## 3. The rules

### 3.1 Règle particulière sur la certification des produits et services technologiques, v1.00 [A]

| Item | Value |
|---|---|
| Date | Issued 2013-06-20; approved by the Conseil du trésor 2013-05-21 (C.T. 212626); in force 2013-06-20 (art. 5-6 of the rule) |
| Defined by | DRI of the health and social services sector and the MSSS sectoral information officer (preamble) |
| Legal basis | G-1.03 art. 10; LMSSS (M-19.2) art. 5.2; LPCRS (P-9.0001) art. 4 (header of the rule). Now deemed an art. 97 rule by R-22.1 art. 263 |
| Who it binds (art. 1) | List of 13 categories, including "11° à une personne ou une société qui exploite un cabinet privé de médecin" and "13° ... un centre médical spécialisé". Then: "Les personnes ou sociétés mentionnées aux paragraphes 1° à 4°, 6° et 11° à 13° du premier alinéa de cet article **ne sont assujetties à la présente règle particulière qu'à l'égard des actifs informationnels auxquels s'applique la LPCRS**." |
| Requirements | Art. 3: the DRI sets the certification process; persons in art. 1 "doivent acquérir uniquement les versions certifiées ... lorsqu'une telle certification existe" (par. 5°); suppliers must apply, follow deadlines, report changes and security problems, fix defects, re-certify when asked (par. 6° a-i). Art. 4: any version of an application "destinée à interagir avec les actifs informationnels du secteur" must be certified and get a unique code "lorsqu'une telle certification est jugée nécessaire par le DRI" |
| Contact printed on the rule | "Pour information : dirigeantreseauinformation@msss.gouv.qc.ca" (first page) |
| Source | https://cdn-contenu.quebec.ca/cdn-contenu/sante/documents/Professionnels/certification-produits-services-technologiques/regle-particuliere-certification.pdf (opened with curl + pdftotext, 2026-12-14; linked from https://www.quebec.ca/sante/professionnels/certification-produits-services-technologiques/orientations-procedures-documents-certification, item 14) |

Reading: a clinic is named in art. 1, but only for assets to which the LPCRS applies (the DSQ and its domains). Aftercare has no
DSQ or shared-asset link (EFVP §7.6), so on its face the rule does not reach it. Open question for the privacy officer: the rule
speaks of the LPCRS, which the LRSSS replaces (art. 268 keeps LPCRS data under the old law only transitionally); whether
"actifs auxquels s'applique la LPCRS" still has a meaning today is a legal reading not answered by any source I opened.

Related, same family:
- Circulaire 2013-026 (2013-12-30), "cadre de gestion de la certification", signed by the DRI; scope = persons or companies subject to the
  three laws and involved in acquiring or renewing products "pour lesquels des exigences de certification ou d'homologation ont été émises" [A]
  (https://cdn-contenu.quebec.ca/cdn-contenu/sante/documents/Professionnels/certification-produits-services-technologiques/circulaire-cadre-gestion-certification-technologiques.pdf).
- Politique sur la certification des DME, approved by the DRI 2015-02-12, in force 2015-02-13; scope "de manière générale, au sens de la LPCRS"; for DME
  vendors/gestionnaires of source systems [A] (https://publications.msss.gouv.qc.ca/msss/fichiers/2024/24-715-20W.pdf). This is a DRI policy, not a "règle particulière".

### 3.2 Other 2013 particular rules (title or number only) [B]

Found only as search-result titles and snippets; `ti.msss.gouv.qc.ca` answered HTTP 502 to curl and ENOTFOUND to WebFetch on 2026-12-14, so none was opened.
All appear in the MSSS "Recueil des politiques de gestion", volume 04, chapter 02 (document numbers from the URLs):

| Doc no. in URL | Title as given by the search tool | URL (not opened) |
|---|---|---|
| 04-02-07-01 | "RP PSC (version 1.00)" (abbreviation not expanded by any source I read) | https://www.ti.msss.gouv.qc.ca/getfile/699d8e92-f4ba-4a80-907e-064b1036126d/04-02-07-01---RP---PSC-(version-1-00)-1-.aspx?ext=.pdf |
| 04-02-08-01 | Règle particulière, agents techniques (administrateurs techniques; includes signed confidentiality commitment, per snippet) | https://www.ti.msss.gouv.qc.ca/getfile/4486c19f-4ab9-47b6-91c9-64a11008e66b/04-02-08-01---RP---Agent-technique-(version-1-00)-.aspx?ext=.pdf |
| 04-02-10-01 | "RP RU (version 1.00)" | https://www.ti.msss.gouv.qc.ca/getfile/e5b1cc7c-a223-4abd-b7ee-1a5dee96e980/04-02-10-01---RP---RU-(version-1-00)-1-.aspx?ext=.pdf |
| 04-02-12-01 | "RP RI (version 1.00)" | https://www.ti.msss.gouv.qc.ca/getfile/5952e331-ef72-4afa-b124-9da27cbde476/04-02-12-01---RP---RI-(version-1-00)-1-.aspx?ext=.pdf |
| 04-02-13-01 | "RP RO (version 1.00)" (snippet: register of organismes; applies to établissements under the LSSSS) | https://www.ti.msss.gouv.qc.ca/getfile/323b10d1-0592-4a15-945f-0ea43ad7d88a/04-02-13-01---RP---RO-(version-1-00)-1-.aspx?ext=.pdf |
| 04-02-15-01 | "RP DL (version 1.00)" | https://www.ti.msss.gouv.qc.ca/getfile/202c6f51-2eba-4f52-b89c-8a0c05a4cdf6/04-02-15-01---RP---DL-(version-1-00)-1-.aspx?ext=.pdf |
| 04-02-16-01 | "RP DI (version 1.00)" | https://www.ti.msss.gouv.qc.ca/getfile/2528bee9-f713-4c8d-b739-c30763ec61a6/04-02-16-01---RP---DI-(version-1-00)-1-.aspx?ext=.pdf |
| 04-02-17-01 | "RP SGOEM (version 1.00)" | https://www.ti.msss.gouv.qc.ca/getfile/787d8b0f-9f2d-4477-a67f-1cd3432e82b0/04-02-17-01---RP---SGOEM-(version-1-00)-1-.aspx?ext=.pdf |
| (no number seen) | Règle particulière sur la sécurité logique, v1.00, issued 2013-06-20. Snippet: applies "notamment aux gestionnaires opérationnels de banques de renseignements de santé et aux agences"; requires reporting security incidents to the DRI under a separate "Règle particulière sur l'obligation de déclaration d'un incident de sécurité"; vulnerability analyses and audits | https://www.ti.msss.gouv.qc.ca/getfile/8b99a4b9-11d8-4a78-9eaa-5f7cf003778a/RP---Securite-logique-(version-1-00).aspx?ext=.pdf |

Also named but not found as a document: "Règle particulière sur l'obligation de déclaration d'un incident de sécurité" (named in the security rule, snippet) and
"Règle particulière sur la sécurité organisationnelle", named in the MSSS ministerial security policy MSSS-POL02 (Nov. 2016), which I opened
(https://www.msss.gouv.qc.ca/inc/documents/ministere/acces_info/demandes-acces/2022-2023/2022-2023-176-Document.pdf, p. 1, "s'inscrit en conformité de ... la Règle particulière sur la sécurité organisationnelle") [A that the name exists; B for everything else].

Do not assume: that these rules bind Annex II clinics (the snippets suggest établissements, agences, gestionnaires of LPCRS assets); that they are still in force
unchanged; or that they were replaced. R-22.1 art. 263 keeps them "jusqu'à ce qu'elles soient remplacées ou abrogées", and I found no replacement.

### 3.3 Not particular rules (do not confuse) [A for existence]

- MSSS directives DIR04 (normalisation) and DIR06 (recours aux services infonuagiques, v1.4, "approuvée par le sous-ministre associé, DRI"): titles from search results, not opened [B]. They are directives, not art. 97 rules.
- The TGV criteria grid and the certification "orientations" (intrusion tests, remediation delay, cloud, MFA): certification-process documents on quebec.ca [A that they are listed there; contents previously used in the EFVP, see `docs/research/hosting-login-security-common-practice.md`]. They bind a supplier that applies for certification, not by themselves a clinic.
- Treasury Board "Directive sur les services de certification offerts par le gouvernement du Québec" (décret 6-2014): PKI certification services, unrelated; opened, ignore.
- quebec.ca page https://www.quebec.ca/sante/professionnels/orientation-gouvernance-ressources-informationnelles mentions "règles particulières" and "directives" only as forms of the architecture and gives no content, no DRI name; contact service.architecture.entreprise@msss.gouv.qc.ca (opened by WebFetch) [A that nothing useful is there].
- quebec.ca certification page https://www.quebec.ca/sante/professionnels/certification-produits-services-technologiques/a-propos: says "selon les règles du dirigeant réseau de l'information" and gives certification@sante.quebec; does not use the words "règle particulière" or "cabinets privés" (WebFetch summary, not a full read) [A for the contact, see EFVP §7.6].

## 4. Mapping to product controls

No control is called "existing" here: I did not verify any control against the code for this ticket. Mapping uses the EFVP ids.

| Rule or topic | Applies to Aftercare? | Control / ticket |
|---|---|---|
| Certification rule 2013 (3.1) | Not on its face (clinic bound only for LPCRS assets; no DSQ link) [A text, reading unconfirmed] | A-31 (written question to the certification Bureau, EFVP §7.6) |
| Security / incident rules 2013 (3.2) | **Unknown**: text not read, scope not known [B] | Query in `docs/compliance/correspondance/dri-question.md`; if it applies, incident handling = EFVP §11 and A-27; technical admin commitments = A-14 (contract art. 77), A-28; hosting/security baseline = A-08 |
| Art. 77 2° b (contract measures must comply with art. 97 rules) | Yes, as a reference in the contract the clinic signs [A] | A-14 (contract model), A-13 (art. 78 / 45) |
| r.2 art. 17 evaluation each time a rule changes | Yes for the clinic [A, guide 24-522-03W] | EFVP §12.2 point 11 already says "Tout changement de loi, de règlement ou de règle particulière (art. 97) applicable"; no edit needed |
| Rule 7 topics of art. 97 (accountability on security of products) | A rule may exist later [C] | Watch item for A-32 follow-up |

## 5. What remains unknown

1. The scope article and requirements of every 2013 rule except certification (host unreachable).
2. Whether any art. 97 rule has been defined or replaced since 2013 under the LRSSS (art. 97 requires approval by the ministre de la Cybersécurité et du Numérique; no list found).
3. Whether the DRI treats Annex II clinics as bound by the 2013 security rules, and whether "LPCRS assets" in the certification rule still exists after the LRSSS.
4. Whether the DRI contact address on the 2013 rule (printed on a document republished by the MSSS with "© Gouvernement du Québec, 2024") is still monitored.

## 6. Fetch log (2026-12-14)

- OK: legisquebec R-22.1 text (earlier copy); cdn-contenu.quebec.ca certification rule, circulaire 2013-026, Treasury Board directive; publications.msss.gouv.qc.ca 24-522-03W, 24-715-20W, 25-107-02W (no mention of art. 97 rules in 25-107-02W beyond the evaluation calendar); msss.gouv.qc.ca 2022-2023-176; quebec.ca pages by WebFetch.
- Failed: `https://www.legisquebec.gouv.qc.ca/fr/pdf/cs/R-22.1.pdf` returned HTML (no PDF) to curl; `https://www.msss.gouv.qc.ca/professionnels/documents/technologies-information/certification-produits-services/regle-particuliere-certification.pdf` returns an MSSS 404 page (old path; the cdn-contenu path works); `ti.msss.gouv.qc.ca` and `www.ti.msss.gouv.qc.ca` unreachable (HTTP 502 via proxy, ENOTFOUND in WebFetch); legisquebec G-1.03 PDF returned HTML; publications.msss.gouv.qc.ca 25-107-01W is a PDF with 0 pages; no result found on the Gazette officielle (and art. 97 says the rules are outside the Loi sur les règlements).
