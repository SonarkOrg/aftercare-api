# Hosting, login and security: what is common practice (A-D)

Date: 2026-11-30. Research only. No code touched.
Tier labels: [opened] = page or file read in full for that fact; [snippet] = search-result text only; [estimate] = our reasoning.
"Not found" means we looked and saw nothing. Existing research read first (headings only): competitors-and-acquisition, front-desk-pain-points, grants-and-funding, health-card-and-patient-access, medical-forms-clinics-and-hospitals. None covers A-D.

## A. Hosting region

### A1. What the law says (LRSSS, R-22.1, up to date 15 Oct 2026)
- Art. 77 [opened: https://legisquebec.gouv.qc.ca/fr/pdf/lc/R-22.1.pdf, curl with browser UA]: an organisme (a private clinic is one, see journal) may give health information to a mandatary or service supplier (other than a contract to deliver health and social services) when it is necessary for the mandate. The contract must be written and, when the supplier is not itself an organisme, must say, on pain of nullity, on pain of nullity, which LRSSS rules apply, the confidentiality and protection measures, use only for the mandate, a confidentiality undertaking from every person who may see the data, use of only organisme-authorised tech products when remote, prompt notice of any breach, audit rights, free return of data, and secure destruction at the end. A sub-contractor must be notified to the clinic and is bound by the same duties.
- Art. 78 [opened, same PDF]: BEFORE giving a mandate or contract that involves communicating information OUTSIDE QUEBEC, the clinic must make sure an EFVP was done. The contract may be concluded ONLY if the EFVP shows the information would get "adequate protection", including against generally recognised privacy principles. The art. 77 contract must reflect the EFVP result and the agreed risk mitigations. The same applies when the clinic entrusts a person or group outside Quebec with collecting, using, communicating or keeping information for it.
- Art. 106 [opened, same PDF]: an EFVP is needed for any acquisition, development or "refonte" of a technology product that involves collecting, keeping, using, communicating or destroying information; it is proportional to sensitivity, purpose, volume, spread and medium. A product certified with an EFVP done in the certification process replaces the clinic's EFVP. Art. 106 al. 2 also requires that the project can give computerised information collected from the person back to them in a structured, commonly used format.
- Art. 107 [opened, same PDF]: the clinic must keep a register of every technology product or service it uses and publish it on its website or make it public by another appropriate means.
- Plain meaning [estimate]: hosting outside Quebec (including Canadian regions outside Quebec, and Canadian regions run by US companies where staff or support sit elsewhere) is not forbidden. It is allowed only after a written EFVP says protection is adequate. Hosting inside Quebec removes the art. 78 trigger for the hosting itself, but remote support staff or sub-processors located elsewhere can still trigger it.
- Who owns the EFVP: the clinic (journal: a vendor kit never replaces it). So a vendor that hosts outside Quebec forces every clinic to do an out-of-Quebec EFVP before signing.

### A2. What the TGV (Santé Québec certification grid) asks
Source: liste-criteres-TGV_v2026-04-24.xls [opened, downloaded from https://cdn-contenu.quebec.ca/cdn-contenu/sante/documents/Professionnels/certification-produits-services-technologiques/liste-criteres-TGV_v2026-04-24.xls, converted to CSV].
- P11.18 (verbatim idea, French): hosting of personal information by ANY component (including redundant components and backups) is done so as to meet Quebec law, and "se trouve sur le territoire du Québec". Failing that, you must clearly tell the buyer and users and make sure they benefit from a legal regime offering adequate protection. [opened]
- So: the grid's default is Quebec territory for primary AND backups; outside is allowed only with clear disclosure plus an adequate legal regime. [opened] "Quebec territory" is the wording; whether a Canadian region in another province counts as "failing that" is my reading, not stated [estimate].
- Certification itself: UNCLEAR, earlier wording "probably optional" is withdrawn. The quebec.ca page https://www.quebec.ca/sante/professionnels/certification-produits-services-technologiques/a-propos [opened 2026-11-30] says certification is mandatory "dans les cas et circonstances" where the product (1) handles (collects, keeps, uses, changes, communicates or destroys) health and social services information, OR (2) is or will be linked to a shared information asset, OR (3) will be deployed in more than one Quebec health establishment with web access; the three are joined by "ou". The first trigger could cover us. Certification lasts five years, renewed annually after a self-declaration; fees are unpublished, paid by the vendor and non-refundable. The 2013 rule reading in our journal (binds clinics only for DSQ-linked assets) is not reconciled with this page. Only the Bureau (certification@sante.quebec) can say; ask in writing.

### A3. Cloud regions that exist in Quebec (facts)
| Provider / region | Fact | Tier |
|---|---|---|
| Azure Canada East | Physical location "Quebec", 0 availability zones ("N/A"), paired with Canada Central (Toronto, 3 AZ). Source: https://learn.microsoft.com/en-us/azure/reliability/regions-list (page metadata: content date 2025-09-23, site update stamp 2026-11-22) | [opened] |
| Azure Canada Central | Toronto, 3 AZ | [opened] |
| AWS ca-central-1 "Canada (Central)" | 3 AZ, geography "Canada" on https://docs.aws.amazon.com/global-infrastructure/latest/regions/aws-regions.html. That page does NOT say Montreal. An Amazon press release of Dec 2016 (https://press.aboutamazon.com/2016/12/amazon-web-services-cloud-now-available-to-customers-from-data-centers-in-canada) says "AWS Canada (Central) Region in Montreal, Quebec". Also ca-west-1 "Canada West (Calgary)" (opt-in, 3 AZ). | AZ count [opened]; "Montreal" [opened, 2016 source, not a current AWS docs statement] |
| GCP northamerica-northeast1 | "Montréal, Québec", zones a, b, c. Source: https://docs.cloud.google.com/compute/docs/regions-zones. Toronto is northamerica-northeast2. | [opened] |
| OVHcloud BHS (Beauharnois) | Campus about 50 km SW of Montreal, powered by Hydro-Quebec; OVH claims it is "immune from extraterritorial legislation" (marketing claim, not a certificate). A search also returned news (The Register, Heise, Nov 2025) that an Ontario court ordered OVHcloud to hand over customer data, which cuts against that claim; reasoning not read. No health-specific certification found. The "about 50 km" distance comes from one listing; others say only "a few dozen km". | [snippet] |
| Micrologic | Search did not return it. Not found. | not found |

Reading for us [estimate]: only three big-cloud options give a Quebec-territory region with multiple zones in one place and a backup region that is ALSO in Quebec: GCP Montreal has 3 zones; AWS ca-central-1 has 3 AZ (Montreal per snippet); Azure Canada East has no AZ and its pair is Toronto, so a "backups also in Quebec" design on Azure needs a second copy inside Canada East, and Azure's own pairing sends it out of Quebec. For TGV P11.18, backups must also be in Quebec; cross-region backup inside Quebec is hard on every provider because each has only one Quebec region (Azure: Canada East only; AWS: one; GCP: one). So "all copies in Quebec" means same-region cross-zone or same-region cross-account backups. [estimate]

### A4. What EMR vendors say
- Jane App [snippet at first, then opened, see the update below]: account location chosen at sign-up; for Canada data are stored in Montreal, Quebec and Calgary, Alberta, on SOC 2 audited servers; Jane says it enables clinics to comply with Law 25 (vendor claim, not independent). The Jane guide pages themselves returned 404 to WebFetch today (https://jane.app/guide/security-faq), so I could not open them.
- Omnimed [snippet]: appears on the MSSS/Santé Québec certified list; where it hosts was NOT found. Canada Economic Development for Quebec Regions announced a $250,000 repayable contribution in May 2023 (program: Regional Economic Growth through Innovation) so Omnimed can "increase its data storage and processing capacity" and eventually strengthen protection for hosted clinical data [opened https://www.canada.ca/en/economic-development-quebec-regions/news/2023/05/government-of-canada-supports-omnimed-and-its-unique-project-in-quebecs-digital-health-sector.html]; no result of the project found. The "on the certified list" part stays [snippet]. Its confidentiality page 404s.
- Medesync, Clinic Aid, Telus Sante: not found in search.
- Quebec government cloud policy (Enonce d'orientations en infonuagique et en hebergement) [opened: https://www.quebec.ca/gouvernement/ministeres-organismes/cybersecurite-numerique/publications/architecture-entreprise-gouvernementale/enonce-orientations-infonuagique-hebergement]: applies to public bodies under the governance law, not private clinics. Highly sensitive data (Protégé C, Secret, Très secret; Protégé B or Confidentiel if judged critical) must be on sovereign infrastructure: Nuage gouvernemental, a Quebec or Canadian government data centre, or a public cloud designated by the minister, with documented risk mitigation as the exception route. It does not require Quebec territory; orientation 2 says that for providers outside Quebec the body must ensure they respect art. 70.1 of the Access Act. So it is a signal, not a rule for us.

Update to A4 (Jane App), now opened:
- https://jane.app/guide/cloud-security-white-paper [opened]: Jane runs on Amazon Web Services; Canadian accounts are stored in "Montreal, Quebec, and Calgary, Alberta"; "continuous and automated monitoring and vulnerability scanning" but NO pen-test schedule; 2-Step Verification "available (and enforceable)"; the page does NOT describe auto-logout or give a number; it only links a guide titled "How to Set the Auto-Logout Duration for Staff" (not opened).
- https://jane.app/features/security-and-reliability [opened]: SOC 2 Type 2; regional data centres in Canada, US, UK, Australia chosen at sign-up; 2-Step by SMS or authenticator app (the page also lists a saved recovery code); "Trust a browser for up to 30 days"; clinic can require 2-Step for all users.
- Takeaway [estimate]: the best-known Canadian clinic SaaS puts Canadian data in Montreal AND Calgary (so not Quebec-only), and the pages we opened publish no session-timeout number. Market practice is "Canada", not "Quebec only".

### A5. Recommended default for A
- Default: one cloud region in Quebec (GCP Montreal, or AWS ca-central-1 once Montreal is confirmed in the current AWS console/docs; only a 2016 press release says it), all copies including backups in the same Quebec region (cross-zone, separate account/project). Reason: it satisfies TGV P11.18 and avoids art. 78 for hosting, so no out-of-Quebec EFVP per clinic. [estimate]
- Do not pick Azure Canada East as primary: no availability zones and its paired region is Toronto [opened]. Fine as a secondary choice only if the clinic accepts a Toronto copy under art. 78.
- Remote support: if staff or sub-processors outside Quebec can read data, art. 78 can still apply [estimate]. Keep admin/support inside Quebec or document it in the EFVP.
- OVH Beauharnois is a real Quebec option [snippet] but I found no health certification; prefer a hyperscaler with SOC 2 / ISO reports in the first year.
- Evidence strength: law text strong [opened]; TGV text strong [opened]; vendor practice weak (only Jane, which uses Calgary too).
- Privacy officer must confirm: (1) that a clinic EFVP is still required for a Quebec-hosted vendor with US-parent cloud (CLOUD Act exposure is a legal opinion, not researched here); (2) whether Canadian regions outside Quebec are acceptable if the EFVP is done; (3) the art. 77 contract wording; (4) whether TGV certification is needed at all.

## B. Auth0 tenant model

### B1. Facts
- Auth0 pricing page https://auth0.com/pricing [opened 2026-11-30], B2B, USD per month: Free 25,000 MAU $0; Essentials 500 MAU $150, 1,000 MAU $300, 2,500 MAU $700; Professional 500 MAU $800, 1,000 $800, 2,500 $1,200; Enterprise "contact us". Organizations: Free 5, Essentials and Professional "Unlimited (subject to system limitations)", Enterprise custom. Enterprise SSO connections: Free 1, Essentials 3 included (add-on $100/month each), Professional 5. MFA: Free has no "Pro MFA"; Essentials includes Pro MFA; Enterprise MFA is a $100/month add-on on Essentials and included on Professional. Custom domain: included on Essentials and up (Free 1, needs a credit card). Tenants per account: Free 1, Essentials 3, Professional 12, Enterprise unlimited.
- Organizations model [opened: https://auth0.com/docs/manage-users/organizations/organizations-overview]: the page says "Each organization requires its own federation and lightweight branding of the authentication experience" and that separate login domains per customer would need "multiple Auth0 tenants". It does not say outright that organizations sit inside one tenant (implied only). It does not mention MFA.
- Data residency: https://auth0.com/platform/cloud-deployment [opened] lists public cloud as "United States, United Kingdom, Europe, Australia, Japan, and Canada" and private cloud as "over 60 regions ... including Canada". The Auth0 endpoints doc [opened: https://auth0.com/docs/troubleshoot/customer-support/operational-policies/public-cloud-service-endpoints] lists address patterns `https://login.[au|ca|eu|jp|uk].auth0.com` under the heading "Australia, Canada, Europe, Japan and UK regions". An Auth0 staff reply dated 23 Nov 2021 [opened: https://community.auth0.com/t/public-cloud-deployment-region-canada/73562] said Canada was private cloud only. Conclusion: a Canada public region now appears to exist, but the page does not say it is in Quebec and does not say which plans can pick it [estimate]. The first Auth0 page we used for this (docs data-residency) returned 404.
- Auth0 is owned by Okta, a US company [not verified here; general knowledge, label estimate]. Same US-parent question as for the clouds.

### B2. Other options
| Option | Facts | Tier |
|---|---|---|
| Keycloak | Open source, CNCF incubation project, self-hosted so it runs in the same Quebec region as the app; cost is our ops work and patching | [opened https://www.keycloak.org/] |
| AWS Cognito | Available in ca-central-1 since 22 Jan 2019 (AWS announcement "Amazon Cognito is now available in the AWS Canada (Central) Region"); Essentials tier 10,000 free MAU then $0.015 per MAU (direct), federated SAML/OIDC only 50 free MAU; pricing page shows no Canada-specific price | region [opened https://aws.amazon.com/about-aws/whats-new/2019/01/amazon-cognito-is-now-available-in-the-aws-canada-central-region]; price [opened https://aws.amazon.com/cognito/pricing/] |
| Microsoft Entra External ID | A Microsoft Q&A answer says Canada is lumped into the North America geography and the service is "non-regional"; the official page for External ID location 404'd. Not a Quebec option as far as we can tell | [snippet] |

### B3. Recommended default for B
- Default: ONE tenant for the whole product with ONE Auth0 organization per clinic, tenant in the Canada public region if the dashboard shows it. Reason: we deploy one app instance per clinic but staff identities are small; one tenant per clinic means a new custom domain, new application, new rules and new bill per clinic, and Free/Essentials cap tenants (1/3). [estimate] The Organizations feature is made for this and is "unlimited" on paid plans [opened].
- Risk to say plainly: one tenant means all clinics' staff accounts (names, e-mails) sit in one directory. If a clinic's privacy officer refuses that, use Keycloak per clinic in the same Quebec region. [estimate]
- Cost: Free plan is 25,000 MAU but only 5 organizations and 1 enterprise SSO [opened]; Essentials starts $150/month for 500 MAU [opened]. For a pre-revenue owner, stay on Free for development and pilot (up to 5 clinics) and decide before the 6th clinic. [estimate]
- If the privacy officer wants identity data also in Quebec: Keycloak on the same host, or Cognito ca-central-1 if Montreal is confirmed. Rewriting auth is real work: the API is an Auth0 resource server [from journal], so switching issuer is mostly config; the web app uses the Auth0 Angular SDK [estimate, not checked here].
- Evidence strength: pricing and feature table strong [opened]; "Canada public region" medium (page + docs, 2021 contradiction); Quebec location not shown.
- Privacy officer must confirm: Auth0 sub-processor list and where support staff sit; whether staff e-mail/name in a US-owned Canadian-region directory is acceptable (EFVP art. 78 path); whether a shared tenant across clinics is acceptable.

## C. Idle session lock and logout length

### C1. Numbers found
| Source | What it says | Tier |
|---|---|---|
| NIST SP 800-63B-4, https://pages.nist.gov/800-63-4/sp800-63b/aal/ | AAL1: overall reauth SHOULD be no more than 30 days, inactivity timeout optional. AAL2: overall SHOULD be no more than 24 hours, inactivity SHOULD be no more than 1 hour. AAL3: overall SHALL be no more than 12 hours, inactivity SHOULD be no more than 15 minutes. Activity resets the inactivity timer. | [opened] |
| OWASP ASVS 5.0 chapter V7 (raw file, github OWASP/ASVS v5.0.0) | 7.1.1 (L2): document the inactivity timeout and absolute lifetime and justify any deviation from NIST 800-63B. 7.3.1 and 7.3.2 (L2): enforce both, "according to risk analysis and documented security decisions". No numbers. | [opened] |
| HIPAA 45 CFR 164.312(a)(2)(iii) | Automatic logoff is "Addressable": "Implement electronic procedures that terminate an electronic session after a predetermined time of inactivity." No minutes in the rule. (That the covered entity sets the time by risk analysis is our reading, [estimate].) | [opened, eCFR full text of 164.312] |
| OntarioMD EMR Specification v4.0 Appendix A, 2.5.3 Workstation security, https://www.ontariomd.ca/EMRCertification/Spec%204.0/EMR_Specification_v40_Appendix%20A_Final_Jan172011.pdf | Mandatory: a way to "quickly lock" an unattended workstation; "for example a screen saver after 30 minutes is not acceptable"; acceptable = user-initiated lock (hot key) AND screen lock with a timeout; unlock needs a password; EMR data not visible while locked; context preserved when unlocked. No exact minutes. | [opened] |
| OntarioMD Automated Authentication Developer's Guide (spec 4.0, dated 20 Jan 2011), https://www.ontariomd.ca/EMRCertification/Spec%204.0/Automated_Authentication_Developers_Guide.pdf | jsessionID and ptLoginToken are "invalid after 60 minutes of inactivity" (service tokens, not a screen lock; 2011 document) | [opened, curl + pdftotext of the saved PDF] |
| Quebec government security reference AC-02(05) (15 July 2026), https://www.cyber.gouv.qc.ca/publications/referentiel/ac-02-05/ref-ac-02-05.pdf | Users must close their session after "[delay set by the organisation]". The delay is a blank filled in by each organisation. Automatic enforcement is control AC-11 (not opened). | [opened] |
| Santé Québec TGV grid S06.19 | "Your application has a function to log out a session automatically after an inactivity delay (configurable)." So the criterion is: the feature exists and the delay is configurable. No number. | [opened] |
| Omnimed (Quebec EMR) | "each session expires automatically after 60 minutes of inactivity" (search-result text of https://omnimed.com/en/aide/safe-disconnection; the page itself answers 404 to WebFetch, so not opened; not checked whether the delay is configurable) | [snippet] |
| Jane App | opened pages give no auto-logout number and no auto-logout description; one guide title (not opened) suggests the duration is settable; 2-Step browser trust up to 30 days | [opened] for what is absent; the "settable" part is [estimate] |
| CMQ, OIIQ, Infoway | No inactivity number found in searches (CMQ results said nothing about session locks). Not opened further. | not found |
| Ontario IPC decisions | The earlier claim (Decision 184: screen unlocked about 10 minutes, patient alone) could NOT be confirmed and is deleted: ipc.on.ca answered 403 and a search only showed Decision 184 as a safeguards complaint against a medical clinic (file HI19-00050). A different decision, PHIPA Decision 151 (July 2021), is reported as a medical clinic whose unlocked screen exposed a physician's schedule and other patients' information. Exposure example, not a rule. | [snippet] |
| Doctors of BC clinic IT guides | Recommend password-protected screensavers or auto-logout "after a period of inactivity"; no number in the search text (guide dated Aug 2018 in one result) | [snippet] |
| French ANS (esante.gouv.fr) FAQ on max session length | page returned empty; summary said "no more than a few tens of minutes" | [snippet], weak |

### C2. Reading
- No Quebec or Canadian source gives a mandatory number. Every one says "set by the organisation / by risk". The only hard Canadian text is OntarioMD: a 30-minute screen saver is too slow, a hot-key lock must exist, and data must be hidden at once. [opened]
- NIST AAL2 (the normal level for staff with MFA) gives 1 hour inactivity and 24 hours overall as the SHOULD ceiling; AAL3 gives 15 minutes. [opened]
- Practice by Quebec vendor: 60 minutes idle (Omnimed) [snippet]. That is long for a reception desk screen showing patient names. [estimate]

### C3. Recommended default for C
- Idle lock (screen hidden, same login, no data fetch) after 5 minutes on the arrivals/desk screen; full sign-out after 15 minutes idle for clinical roles; overall limit 12 hours (one work day, re-login each morning). All three clinic-configurable with a floor of 5 minutes idle lock and a ceiling of 30 minutes, matching TGV S06.19 "configurable". Always offer a one-key manual lock (Escape or a button), as OntarioMD asks. [estimate, built from NIST AAL2/AAL3 range and OntarioMD]
- Reception front-desk exception: a desk screen faces patients, so lock is shorter there (5 min); a back-office nurse screen could be 15 min. Tell the clinic privacy officer that they can change it. [estimate]
- Lock must also stop polling and clear patient names from the DOM (journal: the 20 s arrivals poll runs while masked). [estimate, from our own code notes]
- Real logout needs an Auth0 logout or forced re-auth (journal 2026-11-27 [auth]); a client-side overlay alone is not a logout.
- Evidence strength: medium-weak. No mandatory number exists. NIST + ASVS + OntarioMD give the framework; the numbers are our judgement.
- Privacy officer must confirm: the clinic's own inactivity numbers (ASVS 7.1.1 wants them documented); whether the desk lock is acceptable when a clinic uses shared reception sessions; the clinic policy for shared workstations.

## D. Independent penetration test

### D1. What the TGV asks (S16.03 and the Bureau's orientation)
- Criterion S16.03 (2026-04-24 grid) [opened]: "Submit your application to an intrusion test administered by an independent provider recognised by Santé Québec." Evidence asked: a copy of the report with results, nature of the test and any resulting action plan. (The 2024 grid numbered it S16.02 and said "MSSS", per a search snippet.)
- Orientation document on intrusion tests, https://cdn-contenu.quebec.ca/cdn-contenu/sante/documents/Professionnels/certification-produits-services-technologiques/orientation-tests-intrusion.pdf [opened, read in full, 90 lines]:
  - A prerequisite to TGV certification for every product handling personal, health or social-services data.
  - Done by independent firms specialised in pen testing and privacy.
  - Must follow recognised standards (OWASP, NVD, OSSTMM, NIST named).
  - Run in production or an equivalent environment.
  - ALL roles must be identified and tested in their context. White-box accepted always; grey-box only for some non-sensitive products with no provincial deployment; black-box NOT accepted.
  - Test known-vulnerable (unpatched) components and weaknesses tied to the deployment mode (including cloud).
  - Firm must: have legally authorised representatives in Canada; be specialised in cybersecurity and privacy with staff holding recognised pen-test certifications; provide criminal-record evidence for testers; be responsible for subcontractors; give the report in French to the Bureau free of charge (with client agreement); test in production-like environments.
  - Report must contain: context/objectives/scope; risk method; each test and result; each vulnerability and risk; strengths and weaknesses; unexploited potential vulnerabilities; recommendations; an executive summary.
- No published list of "recognised" firms was found: the quebec.ca certification page [opened] does not list firms and only mentions verification by "une firme externe spécialisée"; one vendor blog (secondary) also says none is published and to confirm with certification@sante.quebec before signing [snippet]. Pen-test repeat frequency: not stated in any document I opened (not found). The certification itself lasts five years and is renewed annually on a self-declaration [opened, quebec.ca page above].

### D2. Price and scope in Canada
| Source | Figure | Tier |
|---|---|---|
| Stingrai (Canadian vendor, 2026) https://www.stingrai.io/blog/average-cost-of-pentest-canada-2026 | Web app: entry CA$5,000-12,000; standard CA$12,000-25,000; complex CA$25,000-40,000+. API: entry CA$8,000-15,000; standard CA$15,000-25,000; complex CA$25,000-40,000. Retest may be included or billed separately. Days: not stated. | [opened], vendor marketing |
| Packetlabs (Canadian vendor) https://www.packetlabs.net/posts/guide-to-the-average-cost-of-a-pentest-in-canada/ | Small narrow web app CAD 5,000-15,000; web/mobile app CAD 8,000-35,000; "several days to a few weeks"; "illustrative estimates", not verified averages. Frequency: annually, after significant change, before major releases, or when a standard or contract requires it. | [opened], vendor marketing |
| Compass IT (currency not stated, likely USD) | login portal 8,000-15,000; multi-role app with APIs 15,000-35,000+; stand-alone API 6,000-18,000; small business 8,000-20,000 a year | [snippet] |
| Cheap tools (GetApp listing) | about $500 for 3 roles / 20 pages / 10 endpoints, probably mostly automated | [snippet]; would NOT meet the TGV white-box, all-roles, certified-tester rules [estimate] |

### D3. Reading and recommended default for D
- Our app has 4 staff roles + public patient links + API; the TGV wants every role tested white-box. Expect "standard" band: about CA$12,000-25,000 for web + API together, possibly more because of the French report, background checks and production-like environment. [estimate from vendor ranges, not a quote]
- Cadence: once before the first real patient (or before certification), then yearly and after big changes (new auth model, new public endpoint, new storage). [estimate]
- Do not buy the test before the code freezes: retest and rework double the bill. Do all our own fixes first (OWASP ASVS L2 self-check, dependency scan, config guards already built).
- Get 2-3 written quotes with the same scope sheet. Ask each: white-box? every role? French report? Quebec-recognised? retest included? price in CAD?
- Evidence strength: TGV requirements strong [opened]; prices weak (vendor ranges only, no real quotes).
- Privacy officer / Bureau must confirm: whether certification is needed at all; whether the firm we pick is "recognised" (ask certification@sante.quebec in writing); whether a clinic contract, not TGV, drives the test requirement.

## Fact-check (2026-11-30)

Every [opened] claim was opened again (statute, grid, PDFs by curl + pdftotext; web pages by WebFetch) and compared word by word. The log below has the steps, then the summary.

### Step 1: statute, TGV grid, intrusion-test orientation, OntarioMD, NIST (all re-opened)
- R-22.1 art. 77 [opened again, curl PDF, text read]: matches, with two additions. The article covers contracts "autre que celui visant la prestation de services du domaine de la santé et des services sociaux" (so it does not govern a contract to deliver health services). The mandatory contents apply "lorsque la personne ou le groupement ... n'est pas un organisme" (our case as a vendor).
- Art. 78 [opened again]: the earlier note "text cut at that point" is now complete. The second paragraph says the same duty applies when the clinic entrusts a person or group OUTSIDE Quebec with collecting, using, communicating or keeping information for it. The EFVP is the art. 45 EFVP "avec les adaptations nécessaires".
- Art. 106 [opened again]: matches. Extra fact: art. 106 al. 2 also requires that the project lets computerised information collected from the person be given back to them in a structured, commonly used technological format. Art. 107 [opened again]: register must be published on the clinic site or made public by another appropriate means.
- TGV P11.18, S06.19, S16.03 [opened again, xls converted to csv]: wording matches. S16.03 evidence column also confirmed (copy of the report with test results, nature of the test, action plan if any).
- Intrusion-test orientation PDF [opened again, 90 lines]: every point in D1 matches.
- Quebec reference AC-02(05) [opened again, PDF dated 15 July 2026]: matches (blank "[Affectation ...]" delay; AC-11 named for automatic enforcement).
- OntarioMD EMR Spec 4.0 Appendix A, 2.5.3 [opened again]: matches. Added context: the document is dated 17 January 2011 (15 years old), so it is a historical benchmark, not a current rule.
- NIST SP 800-63B-4 AAL page [opened again]: AAL1 30 days SHOULD, inactivity optional; AAL2 24 h SHOULD, inactivity SHOULD be no more than 1 hour; AAL3 12 h SHALL, inactivity SHOULD be no more than 15 minutes. Matches. Note: AAL2 and AAL1 overall timeouts are SHOULD, only AAL3's overall limit is SHALL.

### Step 2: cloud regions, Jane, Auth0, Keycloak, Cognito, Quebec cloud policy (all re-opened)
- Azure regions list [opened again]: Canada East = physical location "Quebec", zones N/A, pair Canada Central; Canada Central = Toronto, 3 zones. Correct. The page's own front matter says `ms.date` 2025-09-23 and `updated_at` 2026-11-22 (so "updated 2026-11-22" is the site's update stamp, not a content-review date).
- GCP regions-zones [opened again]: northamerica-northeast1 = "Montréal, Québec", zones a/b/c; northeast2 = Toronto. Correct.
- AWS regions page [opened again]: ca-central-1 "Canada (Central)", 3 AZ, geography "Canada", not opt-in; ca-west-1 "Canada West (Calgary)", 3 AZ, opt-in required. The page does not say Montreal for ca-central-1. UPGRADED: "Montreal" is now [opened] on an Amazon press release (https://press.aboutamazon.com/2016/12/amazon-web-services-cloud-now-available-to-customers-from-data-centers-in-canada), subheadline "new AWS Canada (Central) Region in Montreal, Quebec", dated 7-8 Dec 2016. It is a 2016 source, so it shows where the region was launched, not a current statement; a web search also returned a later source saying "Canada Central in Montréal, Quebec" (snippet only).
- Jane cloud white paper [opened again]: AWS; Canadian accounts "Montreal, Quebec, and Calgary, Alberta"; "continuous and automated monitoring and vulnerability scanning on the AWS infrastructure"; no penetration test mentioned; 2-Step "available (and enforceable)". CORRECTION: the page does NOT describe auto-logout or any duration. It only links to a guide titled "How to Set the Auto-Logout Duration for Staff". So "auto-logout exists, duration set by the clinic" is an inference from that link title, not an opened statement.
- Jane security-and-reliability page [opened again]: SOC 2 Type 2 wording, regions Canada/US/UK/Australia chosen at sign-up, trust a browser up to 30 days, clinic owner can require 2-Step for all staff. 2-Step methods: the page lists SMS, authenticator app or a saved recovery code, while the FAQ on the same page says SMS and third-party authenticator apps (the page does not explain the difference).
- Auth0 pricing [opened again]: every price in B1 matches (Free 25,000 MAU $0; Essentials 500/1,000/2,500 MAU = $150/$300/$700; Professional 500/1,000/2,500 = $800/$800/$1,200; Organizations Free 5, paid "Unlimited" subject to system limitations; SSO connections 1 / 3 / 5; Enterprise MFA $100/month add-on on Essentials, included on Professional; custom domain needs card verification on Free; tenants 1 / 3 / 12). Yearly billing = 11 times monthly (added fact).
- Auth0 Organizations overview [opened again]: CORRECTION. The page does not say outright that organizations live inside one tenant; it only implies it (the limitations text says separate login domains per customer would need "multiple Auth0 tenants"). It says "Each organization requires its own federation and lightweight branding of the authentication experience." It says nothing about MFA. Label for "one tenant, many organizations" changed to implied by the page.
- Auth0 cloud-deployment page [opened again]: public cloud "Deployment regions" row lists United States, United Kingdom, Europe, Australia, Japan, and Canada; private cloud "Over 60 regions ... including Canada, UAE, and Singapore". It does not say which plans can pick a region and does not say where in Canada.
- Auth0 public-cloud endpoints doc [opened again]: CORRECTION. The page has no literal `*.ca.auth0.com` address. It uses a placeholder pattern `https://login.[au|ca|eu|jp|uk].auth0.com` under the heading "Australia, Canada, Europe, Japan and UK regions".
- Auth0 community post [opened again]: staff reply dated 23 November 2021 says Canada is private cloud only ("not available on public cloud"). Correct.
- Keycloak.org [opened again]: "Open Source"; "Keycloak is a Cloud Native Computing Foundation incubation project". Correct (the page names no licence).
- AWS Cognito pricing [opened again]: Essentials 10,000 free MAU for direct sign-in, 50 free MAU for SAML/OIDC federation, $0.015 per MAU above the free tier; the page shows no Canada-specific price. The "available in ca-central-1 since Jan 2019" part is still snippet only.
- Quebec cloud policy [opened again]: applies to public bodies under art. 2 of the governance law. Highly sensitive data (Protégé C, Secret, Très secret; Protégé B or Confidentiel if the chief information officer judges it critical) must be on sovereign infrastructure = Nuage gouvernemental, a Quebec or Canadian government data centre, or a public cloud designated by the minister; non-compliance can be handled with documented risk mitigation. It does not require Quebec territory. Orientation 2: for providers outside Quebec the body must ensure they respect art. 70.1 of the Access Act. The first version said "or a cloud designated by the minister" only; the government data centre option and the mitigation exception were missing.

### Step 3: pen-test prices, ASVS, snippet claims
- Stingrai [opened again]: CA$ web entry 5,000-12,000 (small single-role), standard 12,000-25,000 (multi-role SaaS), complex 25,000-40,000+ (large or multi-tenant); API entry 8,000-15,000, standard 15,000-25,000, complex 25,000-40,000; retests may be included or billed separately; no tester-day counts. Matches.
- Packetlabs [opened again]: small narrow web app CA$5,000-15,000; web or mobile app 8,000-35,000; "several days to a few weeks" for a small assessment; "illustrative estimates for budgeting, not verified market averages". Matches.
- OWASP ASVS v5.0.0 V7 raw file [opened again]: 7.1.1, 7.3.1 and 7.3.2 are level 2 and carry no numbers. Matches.
- Snippet claims I could upgrade to [opened]: HIPAA automatic logoff (eCFR), AWS "Montreal" (2016 press release), Cognito in ca-central-1 (AWS announcement 22 Jan 2019), OntarioMD 60-minute service tokens (2011 guide), Omnimed CED grant (canada.ca), quebec.ca certification triggers and renewal.
- Snippet claims I could NOT upgrade: Omnimed 60 minutes (help page 404 to WebFetch), OVH Beauharnois facts, Entra External ID being non-regional (Microsoft Q&A, forum answer), Doctors of BC, French ANS FAQ (page empty), Compass IT and GetApp price points, the 2024 grid numbering S16.02 "MSSS", Omnimed on the certified list, Jane's SOC 2 as independent proof (vendor wording).

### Summary of changes
| # | Where | Change |
|---|---|---|
| 1 | A1 art. 77 | Added the exclusion for contracts that deliver health and social services, and that the mandatory contents apply when the supplier is not itself an organisme. |
| 2 | A1 art. 78 | Completed the text that was "cut": the duty also covers entrusting collecting, using, communicating or keeping to a person outside Quebec. |
| 3 | A1 art. 106 and 107 | Added the structured-format duty (art. 106 al. 2) and that the register must be published. |
| 4 | A2 certification | WITHDRAWN "probably optional". quebec.ca lists three alternative triggers; the first (handling health information) could apply. Added 5-year validity with annual renewal, unpublished non-refundable fees. Bullet 8 in "What this means" changed to match. |
| 5 | A3 AWS | "Montreal" upgraded from [snippet] to [opened] but only from a 2016 press release; the current AWS docs still do not say it. Recommendation text made softer. |
| 6 | A3 Azure | "Page updated 2026-11-22" clarified: content date 2025-09-23, site update stamp 2026-11-22. |
| 7 | A3 OVH | Added the caution that a 2025 news report (snippet) says an Ontario court ordered OVHcloud to hand over data, against its "immune" marketing; distance "about 50 km" is one listing only. |
| 8 | A4 Omnimed | The $250,000 is a repayable contribution (opened on canada.ca), May 2023. |
| 9 | A4 Quebec cloud policy | Added the government and Canadian data-centre option, the Protégé B exception and the risk-mitigation route. |
| 10 | A4 Jane | CORRECTED: the opened pages do not describe auto-logout at all; earlier "auto-logout exists, duration set by the clinic" was an inference from a guide title. Same fix in table C1. |
| 11 | B1 Auth0 Organizations | CORRECTED: the page only implies one tenant, it does not say it; no MFA text. |
| 12 | B1 Auth0 endpoints | CORRECTED: no literal `*.ca.auth0.com`; the page uses a `[au|ca|eu|jp|uk]` pattern. Community reply dated 23 Nov 2021. |
| 13 | B2 Cognito | Region fact upgraded to [opened] (AWS announcement 22 Jan 2019). |
| 14 | C1 HIPAA | Upgraded to [opened] eCFR text; "covered entity picks the time by risk analysis" relabelled [estimate]. |
| 15 | C1 OntarioMD automated authentication | Upgraded to [opened]; added that the guide is from 2011. |
| 16 | C1 IPC Decision 184 | DELETED the "10 minutes, patient alone" claim: not confirmable. Replaced by a snippet note on PHIPA Decision 151. |
| 17 | D1 | Added that no list of recognised firms appears on the quebec.ca certification page (opened). |
| 18 | C3 and "What this means" 5 | Noted that the OntarioMD spec dates from 2011 and that the minute numbers are our judgement. |

### Still unverified (do not quote as fact)
- Where Auth0's Canada public region physically sits, and which plans can choose it.
- Whether Auth0 or Okta details (US ownership, sub-processors) match what a clinic privacy officer needs: the Okta ownership line was never sourced here and stays [estimate].
- Omnimed hosting location and its 60-minute session setting; Medesync, Clinic Aid, Telus Santé hosting: not found.
- Whether a Canadian region outside Quebec "counts" under TGV P11.18: our reading only.
- Whether the Bureau will accept a given pen-test firm, and how often the test must be repeated.
- Real pen-test prices: only vendor marketing ranges.
- Whether certification applies to us (see change 4).
- Idle-timeout numbers: no mandatory number exists in anything we read; ours are judgement.

## What this means for us
1. Host everything (primary, replicas, backups, logs) in ONE Quebec region. GCP Montreal (3 zones) is verified; AWS ca-central-1 has 3 AZ and a 2016 Amazon press release says Montreal, but the current AWS docs we opened do not say it (confirm in the console). This avoids art. 78 for hosting and fits TGV P11.18.
2. Azure Canada East is Quebec but has no availability zones and pairs with Toronto; do not make it the default.
3. Anything outside Quebec (support staff, sub-processors, e-mail/SMS vendors, Auth0) can trigger LRSSS art. 78: the clinic must have an EFVP that says protection is adequate before signing. Put a sub-processor list in the art. 77 contract.
4. Auth0: one tenant, one organization per clinic, Canada public region if the dashboard offers it. Free plan (5 organizations) is enough for a pilot; decide at clinic 6. Keycloak in Quebec is the fall-back if a privacy officer refuses a US-owned directory.
5. Idle lock: default 5 minutes on desk screens, 15 minutes full sign-out, 12 hours overall, clinic-configurable (TGV S06.19 wants "configurable") plus a one-key manual lock (OntarioMD, a 2011 spec). No Canadian rule gives a mandatory number. The numbers are our judgement.
6. A client-side overlay is not a logout; real expiry needs Auth0 logout or re-auth.
7. Pen test: budget about CA$12,000-25,000 [estimate] for white-box, all roles, French report; do it after code freeze and before real patient data; confirm the firm with the Bureau first.
8. Do not buy a TGV pen test until we know whether certification is required. The quebec.ca page lists three alternative triggers and the first (handling health information) could apply to us; ask the Bureau in writing.
9. Every number here from a vendor blog is marketing; replace with real quotes.
10. The privacy officer, not the lead, signs off on hosting region, tenant model and timeouts for each clinic.

## Open questions for the owner
1. May we default to Quebec-only hosting even if it costs more or limits some managed services?
2. Is a US-owned identity provider (Auth0/Okta) acceptable for staff directories if the first clinic's privacy officer says no? Are you willing to run Keycloak?
3. Can you ask the first clinic what idle timeout they use today and whether reception shares workstations?
4. Who will be the privacy officer for the pilot clinic, and will they sign an art. 77 contract and EFVP?
5. Budget: are you ready to spend about CA$12,000-25,000 on a pen test before the first live clinic, or should we delay until grants/pilot funds exist?
6. Do you want us to write to certification@sante.quebec (recognised firms, whether certification is needed)? It is a written question from you or your company.
