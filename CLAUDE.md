# Aftercare — working memory (API repo, canonical for product rules)

Read this file AND `../fe-aftercare-web/CLAUDE.md` before any work. Both are the shared memory for every
agent and session. When you learn something that would have saved you time, or make a mistake, append it to
the Journal at the bottom of the relevant file (see "Journal protocol"). Do not rewrite other sections
unless asked; the lead curates them.

## Product

Quebec patient-aftercare and clinic front-desk system for small/medium clinics (surgery follow-up first).
Two repos, always developed together on the same branch name:

- `aftercare-api` — Spring Boot 3.2, Java 17, Postgres 16, Flyway.
- `fe-aftercare-web` — Angular 17 (NgModules, lazy modules).

What exists: follow-ups with daily check-ins (FHIR R4 Questionnaire subset, rules as data), alerts,
pre-appointment questionnaires with readiness, appointments + metrics, patient file (medical info,
encrypted RAMQ, contacts, care team, timeline/notes, documents, messages, access audit), settings,
reports, staff roles (ADMIN, PHYSICIAN, NURSE, RECEPTION), notification outbox (email/SMS), missed
check-in job, retention job, public rate limiting, fr-CA (default) + en-CA.

Patients have NO account today: they use `/q/{code}` access links (code stored encrypted) that open one
check-in, one pre-appointment questionnaire, or a message thread.

## What the owner wants (do not drift)

- It must make secretaries' and nurses' lives EASIER. Fewer clicks, no double entry, nothing that adds a
  step to the front desk. If a feature adds work for staff, redesign it.
- Patients control their information: see their file, download it, share with family via delegated
  access, see who accessed it. Market it as "control", never "ownership" (the clinic is the legal
  custodian in Quebec).
- Design: the "v2" layout + glassmorphism + Bleu Québec palette. See the FE CLAUDE.md. The owner rejected
  generic "AI slop", coloured left-border accents, and any redesign that changes the layout.
- French (fr-CA) first, English second. Every user-visible string goes through i18n in both languages.
- Division of labour the owner asked for: the strongest model designs and reviews; Sonnet/Haiku implement;
  the lead verifies live before commit.

## Hard rules

- Branch: develop and push ONLY on `claude/determined-cray-fucw4d` in both repos. Never open a PR unless
  the owner asks. Subagents never commit or push; the lead does after verifying.
- PHI: RAMQ numbers, access-link codes and anything similar are encrypted with `PhiCrypto` (AES-GCM, AAD
  bound to the row, e.g. `patient:{id}`). Never log PHI, never put it in URLs, never return a full RAMQ
  to the client (masked only), never store images of health cards.
- Authorization is deny-by-default: every new staff endpoint needs a row in `AccessPolicy` and a test.
  Every read of a patient's data writes an access-audit entry.
- Schema changes are Flyway migrations only (`db/migration/common` V-next; `ddl-auto=validate`). Never edit
  a migration that has been pushed.
- Public (unauthenticated) endpoints must be rate-limited and must not reveal whether a patient exists.
- Clinical content (questions, thresholds) is placeholder until a clinician validates it; say so.
- Quebec specifics: Law 25 + the health information act (LRSSS). Minors 14+ consent on their own.
  Retention periods, consent wording and the privacy impact assessment are the privacy officer's call —
  flag, don't decide.
- Never delete data in the local DB to hide a mistake; report it.

## Run and test (this container)

- Postgres: `pg_ctlcluster 16 main start`; DB/user/password are all `aftercare` on localhost:5432.
  Reset: drop and recreate the `aftercare` database, then restart the API (Flyway + seeder rebuild it).
- API: `cd aftercare-api && mvn spring-boot:run -Dspring-boot.run.profiles=local` (port 8080, binds
  127.0.0.1). Dev token: `GET /dev/token?role=ADMIN|PHYSICIAN|NURSE|RECEPTION`.
- Tests: `mvn test`. If the API is running from this tree, do NOT run `mvn clean` or `mvn test` here
  (it deletes/rewrites `target/classes` under the running app) — copy the repo to the scratchpad and test
  there.
- Seed patient links are in the README ("Local development").

## Architecture notes

- Packages under `com.aftercare.aftercareapi`: `controller`, `Services` (+ `notifications`, `jobs`),
  `Models`, `Repositories`, `Enums`, `config` (+ `security`).
- Auth: Auth0 JWT resource server; profile `local` uses an HS256 dev token. `StaffContextFilter` resolves
  the staff member; `/api/me` returns role + permissions. Error body:
  `{"status","error","message","fieldErrors"}` with stable `error` codes (NOT_STAFF, LAST_ADMIN, …).
- Notifications: outbox table with atomic claim; `LoggingSender` by default, SMTP/Twilio by config.
- Jobs use a `job_locks` lease so two instances never run the same job.
- `uiLanguage` contract is UPPERCASE `'FR' | 'EN'`.

## Known gaps (owner or privacy officer must provide)

Real SMTP/Twilio credentials, `BOOTSTRAP_ADMIN_SUB`, `PHI_ENCRYPTION_KEY`, `FRONTEND_BASE_URL`, proxy IPs,
retention periods, consent wording, privacy impact assessment (EFVP), clinician/translator sign-off on
French clinical vocabulary, the medical-device regulatory question.

## Mistakes already made (don't repeat)

- `pkill -f <pattern>` killed its own shell because the pattern matched the command line. Find PIDs with
  `pgrep`, then `kill` them by number in a separate command.
- `mvn clean` under a running devtools app broke the app (see Tests above).
- REQUIRES_NEW audit calls inside a transaction starved the connection pool. Don't nest REQUIRES_NEW
  per row; batch or use the outer transaction.
- A decryption path acted as an oracle (RAMQ / link code). Always bind AAD to the row and return the same
  error for "not found" and "bad code".
- The last admin could remove their own access; RECEPTION could redirect a patient's messages by editing
  the email. Any endpoint that changes contact details or roles needs an explicit policy decision.
- The notification dispatcher could double-send before the atomic claim was added.
- An agent was told the wrong casing for `uiLanguage` (it is uppercase). Check contracts in code, not in
  the prompt.
- A reviewer agent created test patient "Test Essai" in the local DB. Use obviously-named test data and
  say so in your report.
- Playwright through the proxy needs the CA in the NSS store; never disable TLS verification.

## Journal protocol

Append-only. One or two lines per entry, newest last, format:
`- YYYY-MM-DD [area] what happened → what to do instead.`
Append with a single shell append so parallel agents don't clobber each other:
`printf '%s\n' '- 2026-11-26 [checkin] …' >> CLAUDE.md`
Never use Edit/Write on this file from a subagent. Only facts you verified.

## Journal
- 2026-11-26 [process] The scratchpad was wiped between sessions and all specs written there were lost → specs and research live in `aftercare-api/docs/` (specs in `docs/specs/`, research in `docs/research/`) and are committed.
- 2026-11-26 [env] A fresh container has no node_modules, no ~/.m2, Postgres stopped and no `aftercare` role/database → `pg_ctlcluster 16 main start`, create role+db `aftercare`/`aftercare`, `npm ci`, `mvn -DskipTests test-compile` before anything else.
- 2026-11-26 [research] WebFetch gets 403 on capterra.com/.ca/.co.uk, g2.com, softwareadvice, allnurses, athenahealth, pulsetoday; reddit is blocked for both WebSearch and WebFetch; dumas.ccsd.cnrs.fr blocks bots → for product reviews use softwarefinder.com review pages and Trustpilot (both fetch fine), MGMA articles, PMC, and `pdftotext` on PDFs WebFetch saves locally.
- 2026-11-26 [research] WebFetch 403 on umontreal.scholaris.ca and capterra.fr, and returns raw bytes for some PDFs → `curl -sL -A "Mozilla/5.0 ..."` into the scratchpad then `pdftotext -layout` / strip HTML works for both (and for ctvnews article bodies, which WebFetch truncates); ramq.gouv.qc.ca infolettre PDFs stay 403 either way.
- 2026-11-26 [research] Best primary source on Quebec clinic secretaries: Lespérance 2025 UdeM thesis (8 interviews) — check-in goes from 30 s to 3-5 min when the RAMQ card is expired/missing or coordinates are stale, and constant interruptions are the core pain; GMF receptionists also report longer calls since the mandatory Navig triage tool (April 2026) → any front-desk feature must remove a step, never add a screen to the call/arrival path.
- 2026-11-26 [research] Check-in research: WebFetch 403 on bmjopen.bmj.com, hhs.gov, healthcareitnews, digitalhealth.net, preprints.org, softwareadvice; bjgp.org and pubmed return empty shells; omnimed.com/en/aide pages 404 → use pmc.ncbi.nlm.nih.gov (not www.ncbi redirect), ajmc.com, mgma.com, epicresearch.org, hexi.ox.ac.uk, jane.app/guide, trustpilot, and pdftotext on the Omnimed brochure PDF. No independent benchmark of pre-check-in completion exists (vendor figures only); no Quebec regulator text on waiting-room displays was found.
- 2026-11-26 [research] ramq.gouv.qc.ca returns 403 to WebFetch AND curl for every page/PDF, and web.archive.org is unreachable from here → for RAMQ card facts use legisquebec PDFs via curl (A-29, R-22.1, P-39.1 and the HTML of "A-29, r. 7.2" all fetch fine), the CAI fiche PDF, the MSSS "Feuillet Marqueur X" (santelaurentides.gouv.qc.ca) for NAM composition, and WebSearch snippets for RAMQ pages (mark those as snippet-only).
- 2026-11-26 [research] Health-card reading research: ramq.gouv.qc.ca (HTML and PDFs) is 403 for WebFetch AND curl with a browser UA, web.archive.org is dropped by the proxy, decisions.cai.gouv.qc.ca and Google Groups tesseract threads return 403/empty → RAMQ card facts are only available as WebSearch snippets (1D code = NAM only; 2D code on cards since 2018-01-24 = name + DOB); the barcode symbology is NOT published, so test real cards before choosing a decoder. npm registry + `npm pack` work for measuring real library sizes (zxing-wasm reader wasm 946 kB / 411 kB gz; tesseract core simd-lstm wasm 2.9 MB / 1.06 MB gz; fra best_int 707 kB gz).
- 2026-11-26 [research] Patient-access law check (LRSSS R-22.1, à jour 15 oct. 2026, read via curl+pdftotext): a "cabinet privé de professionnel" is an Annexe II organisme so LRSSS (not P-39.1, see P-39.1 art. 3 par. 3) governs clinic health info; art. 103 (journalisation) is still marked "Non en vigueur" and art. 265 keeps a communications register meanwhile; art. 24 gives parents of a 14-17 access only after the organisme consults the minor; art. 26 gives tuteur/mandataire of an incapable adult full access; Carnet santé excludes people under a protection regime and its 2026 policy moves result delays to real-time (labs) / 7 days (imaging, patho, cyto) by 2027-01-01 → cite articles, do not assume 30 days or that logging is already mandatory; privacy officer decides.
- 2026-11-26 [research] Fetch notes: hopkinsmedicine.org, ramq.gouv.qc.ca, pubmed and esante.gouv.fr (FAQ + PDFs) fail for WebFetch/curl (403/empty/Cloudflare); e-health-suisse.ch PDFs, esante-occitanie.fr PDFs, mainehealth.org, publications.msss.gouv.qc.ca PDFs and legisquebec `fr/document/rc/R-22.1,%20r.%201` HTML work with curl + pdftotext/sed; use pmc.ncbi.nlm.nih.gov for papers.
- 2026-11-26 [backend-map] Verified in code: there is NO RAMQ lookup or duplicate detection (random-IV AES-GCM `health_number_enc` + display-only `health_number_masked`, no hash column; `POST /api/patients/register` never checks duplicates), RECEPTION cannot set a RAMQ (`PUT /api/patients/*/health-number` is CLINICAL_WRITE), and appointment endpoints write no access-audit rows → check-in/health-card work needs a keyed blind-index column, an explicit policy decision for reception, and audit calls; do not assume they exist.
- 2026-11-26 [backend-map] Adding an endpoint needs the SAME row at the SAME index in `AccessPolicy.RULES` and test `security/AccessMatrix.ROWS` (order-compared), a new `Permission` also breaks `MeControllerTests` lists, and a new AuditAction/AuditResource/NotificationTemplate/AppointmentStatus/AccessLinkKind value needs its named CHECK constraint re-created in the next migration (next free version: V7, in `db/migration/common`; `MigrationTests.v1ToV6AreAppliedSuccessfully` pins the list).
- 2026-11-26 [research] Fact-check of the RAMQ card report: legisquebec.gouv.qc.ca answers 403 to WebFetch and to plain curl (no browser UA), ramq.gouv.qc.ca 403 always; statute texts (A-29 art. 9.0.0.1/9.1, A-29 r. 7.2 art. 8/26/28.1, R-22.1 art. 2/6/13/14/21-26 + Annexe II, P-39.1 art. 3/9) were re-read from PDF copies already in the scratchpad and match the report; no public NAM check-digit algorithm was found in 4 searches; R-22.1 art. 21 = a minor under 14 has NO personal right of access (parent/tutor has it, art. 23) → never design a self-service file view for under-14s, and keep every RAMQ-page fact labelled snippet-only.
- 2026-11-26 [research] Fact-check of the patient-access report against legisquebec (R-22.1, A-29, A-29 r.7.2, CCQ, all à jour 15 oct./1er juil. 2026): statute citations hold, but (a) LRSSS art. 22 + C.c.Q. art. 15 give a spouse/close relative who consents to care for an unrepresented incapable adult need-limited access, (b) art. 24 al. 2 excludes some youth-protection information and DPJ must be consulted in art. 23 cases, (c) A-29 art. 9.0.0.1/9.1 let the card be required only for publicly funded health services and only an "établissement" may keep it, (d) cards of under-14s (and some 75+) carry no photo/signature, (e) no primary source publishes the NAM check-character algorithm or the barcode format, (f) RAMQ says (search snippet only) 14-17 year-olds cannot grant or receive Carnet santé delegated access → do not treat the card as photo ID, do not hard-reject on a home-made NAM checksum, and flag 14-17 delegation to the privacy officer. Two agents sharing one scratchpad subfolder name ("fc") mixed their downloads → name scratch folders uniquely.
- 2026-11-26 [research] Durable research record is in `docs/research/front-desk-pain-points.md` and `docs/research/health-card-and-patient-access.md` (three tiers: verified from a primary source / likely but unverified / do not assume; fact-checks override the research) → read them before designing check-in, card scan, patient portal or delegation, and keep the tier labels when quoting them in specs.
- 2026-11-26 [health-card] Reliably readable from a card: only what staff read or type (printed: NAM, birth surname + usual given name, DOB, sex marker M/F/X, expiry, photo/signature except under-14 and by default 75+). Barcode contents (1D = NAM only; 2D since 2018-01-24 = names + DOB), symbology, any expiry/sequence in the 2D code and the presence or absence of a magnetic stripe are all UNVERIFIED (RAMQ pages 403; one reverse-engineered npm package) → typing must always work, a scan is assumed to give the NAM only, and no parser is written before real cards of both generations are tested.
- 2026-11-26 [health-card] NAM validation is structure-only: `^[A-Z]{4}\d{8}$`, month 01-12 or 51-62 (+50 = female biological sex), day 01-31, soft warning on mismatch with DOB; last two characters are an opaque "code administratif" and NO public check-digit algorithm exists → never hard-reject on a home-made checksum, never call the 12th character a check digit, never derive displayed sex/gender from the NAM, never match the letters against the current name (birth surname), and remember a NAM on an under-1 file can be the parent card.
- 2026-11-26 [health-card] Must not store: any card image/photo/camera frame or raw barcode payload (decode in memory, discard); may store encrypted NAM (masked on display), expiry as year-month, sequence number. A-29 art. 9.0.0.1 lets the card be REQUIRED only for publicly funded services and art. 9.1 forbids a clinic keeping the physical card (presenting/reading it at the desk is fine); recording a NAM for non-insured care is a necessity question (LRSSS art. 13) for the privacy officer → NAM stays optional, never an identifier/login factor, UI says "format OK / expires MM-YYYY" and never "valid with RAMQ" (no access to the RAMQ eligibility service).
- 2026-11-26 [health-card] Scan recommendation: USB 2D imager in keyboard mode into a dedicated guarded NAM field (Enter suffix, speed threshold, uppercase, never a search/URL-bound/free-text field), fallback camera decode with lazy self-hosted zxing-wasm (~425 kB gz in its own chunk); zxing-wasm, barcode-detector and tesseract.js default to a public CDN for wasm/data → always override to our origin; no OCR, WebHID, Web Serial or mag-stripe work for now.
- 2026-11-26 [patient-access] Do not assume for the portal/delegation: under-14 has no personal access (art. 21); parental access ends at 14 and returns only via a recorded art. 24 opinion after consulting the minor; whether a 14-17 can delegate is undecided (privacy officer); informal caregivers can have need-limited access (art. 22 + C.c.Q. 15); a 7-day category hold is MSSS DSQ policy, not clinic law (only individual documented art. 17 holds); art. 103 logging is not in force (art. 18 right is); the card is not photo ID so "identity confirmed at desk" cannot rest on it alone; SAG is not known to be usable by a private vendor.
- 2026-11-26 [privacy-inventory] Verified in code for the EFVP inventory: `patients.health_number_masked` (4 letters + last 2 digits, plaintext) sits beside plaintext `date_of_birth` and `gender`, and the 6 hidden digits ARE the birth date (+50 on the month for female), so a database-only reader (or any CLINICAL_READ caller of `/medical`, without the audited reveal) can rebuild the full NAM without `PHI_ENCRYPTION_KEY` → do not describe the NAM as protected at rest by field encryption until the mask is shortened or encrypted; flag it in the assessment.
- 2026-11-26 [privacy-inventory] Verified audit gaps: no audit row for `GET /api/patients` (returns every patient with email/phone/city, no paging), timeline, document list, check-ins, alerts, follow-ups, all appointment reads, emergency contacts, care team, contact preferences, notification list, message inbox, patient registration, access-code regeneration, or any patient-link read/submit except a sent message; `audit_events` is append-only only in the JPA layer (the retention purge deletes rows natively after `auditMonths`, min 12; no DB trigger, grant or hash chain) and free-text `reason:` details can hold PHI → say "application-level append-only", never "immutable", and list these reads as unlogged.
- 2026-11-26 [privacy-inventory] Other verified facts worth not re-deriving: only `health_number_enc` and `patient_access_links.code_enc` are field-encrypted (everything else incl. `response_json`, notes, messages, `document_blobs.bytes` is plaintext in Postgres); any usable link opens the WHOLE message thread of the patient; no idle/session timeout exists in the web app and token lifetime is whatever the Auth0 tenant sets; the staff API has no rate limit; `docs/specs/checkin-and-patient-access-spec.md` contained only sections 1-10 (phase 1A in detail) at 1209 lines although its contents list 30 → for phases 1B-3 only the decision table D17-D34 and the scope/identity tables exist, check the file length before citing later sections.
- 2026-11-26 [owner-facts] Told by the owner: the software company has been incorporated for about 2 years, is in Montreal, has no employees, no revenue, and has not contacted any clinic yet; the owner is open to creating a new company if that helps → grants/funding and go-to-market advice must assume a pre-revenue, owner-only Montreal corporation with no pilot clinic, and must say explicitly when a programme needs employees, revenue, matching funds or a partner clinic.
- 2026-11-26 [research] Back-office research fetch notes: quebec.ca `nouvelles/actualites/details/*` pages come back EMPTY in WebFetch but `curl -sL -A "Mozilla/5.0 ..."` + tag stripping reads them; quebec.ca `/sante/...` pages and cmq.org FAQ work in WebFetch; fasken.com 403; hal.sorbonne-universite.fr PDF link returns an HTML challenge; ramq.gouv.qc.ca still a Cloudflare "Just a moment" page for curl (all RAMQ billing facts = snippet-only); ctvnews article body is headline-only in WebFetch.
- 2026-11-26 [back-office] Verified (opened): CRDS accepts referrals ONLY via a certified DMÉ or SAFIR Web since 2024-03-31 (no fax; sender is the physician/IPSPL) → we cannot transmit referrals, only track them; CMQ allows a missed-appointment fee only if the policy was given precisely beforehand + posted in the office, 24 h cancellation allowed, amount reasonable, not force majeure, physician can show the slot was not reused, detailed invoice given; CMQ says access to/copy/transfer of the record is FREE → any no-show-fee or invoice feature must carry those conditions as clinic-configurable policy and never auto-charge, and never bill record copies.
- 2026-11-26 [back-office] Verified (opened): DSQ access is by profession + place (quebec.ca intervenants autorisés; "personne qui rend des services de soutien technique à un médecin" gets Médicaments/Labo/Imagerie only, a software vendor gets none); DSN (Epic) is two hospital pilots since 2026-05-09 with province-wide rollout undecided; Prescription Québec e-prescribing = 14 pharmacies + 8 clinics (2026-07-17); Loi 68 insurer measures start 2027-01-01 → do not plan on any government integration or on fax disappearing; build fax-agnostic document tracking instead.
- 2026-11-26 [research] Secretary task inventory: the best official Quebec source is the ministry "Analyse de profession — Secrétaire médicale" (inforoutefpt.org `AST01SecrMedicaleSecreMedical-2021.pdf`, curl + pdftotext works; 15 participants, mostly hospital, self-estimated % of time: scheduling 20,1, transcription 27,1, treating transcribed reports 16,4, file follow-up 15,1, consultation/check-in 13,8, material resources 16,4, RAMQ billing 1,3 — sums over 100, indicative only) plus the ASP 5374 evaluation framework and quebec.ca CNP 13112 page; NO time-and-motion study of Quebec (or Canadian) clinic clerical staff was found → per-task minutes in specs must be labelled as foreign/vendor/estimate and replaced by our own stopwatch pilot in a partner clinic.
- 2026-11-26 [research] Job-posting fetch notes: jobillico, simplyhired, workopolis, bebee, careerbeacon and aorn.org answer 403 (Cloudflare) to WebFetch and curl; guichetemplois.gc.ca/jobbank postings drop the proxy tunnel or return 410, though WebFetch read the guichetemplois `rapportmarche/profession/26968/QC` profile; the Indeed MCP tool only returns results for plain titles with a "City, QC" location ("secrétaire médicale", "secrétaire dentaire", "réceptionniste clinique") and rate-limits after ~25 calls → batch Indeed detail calls early, and expect private surgery-clinic (CMS), imaging and optometry postings to stay snippet-only.
