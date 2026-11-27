# Compliance documents: privacy impact assessment (EFVP)

**This is not legal advice.** These documents were prepared by the product team as support material. They describe
the product truthfully as of 2026-11-27 and point to the law, but they do not replace a lawyer's opinion or the
clinic's own decisions.

## What is here

| File | Language | What it is | Who uses it |
|---|---|---|---|
| `efvp-produit.md` | French | The product part of the privacy impact assessment (*évaluation des facteurs relatifs à la vie privée*): description, purposes, data inventory, data flows, roles and access, necessity and proportionality per data element (the health-card number in particular), legal frame, patient rights, retention, hosting and transfers outside Quebec, subcontractors, security measures that exist and those that do not, a scored risk register for phases 0, 1A, 1B, 2 and 3, action plan, incident response, change control, sign-off, and an appendix of code evidence | The vendor maintains it; each clinic adopts it |
| `efvp-annexe-clinique.md` | French | A template the clinic's *personne responsable de la protection des renseignements* fills in and signs: who is responsible, which modules are switched on, staff and roles, hosting and subcontractor choices, necessity decisions, notice and consent wording, retention periods, incident contacts, local devices, local procedures, acceptance of residual risks, the public register entry | Each clinic |
| `README.md` | English | This file, plus the engineering actions the assessment requires | The build team |

## Why they exist

- A private clinic (*cabinet privé de professionnel*, LRSSS Annex II) is an *organisme* under the Act respecting
  health and social services information (LRSSS, R-22.1). Before acquiring a technology product that handles the
  information it holds, **the clinic itself must carry out an EFVP** (art. 106). Holding information without meeting
  art. 99-111 is an offence: 15 000 $ to 150 000 $ for a company (art. 160 par. 7), doubled for its directors and
  officers (art. 162), doubled on a first repeat and tripled after that (art. 161), each day a separate offence
  (art. 163).
- **No outside assessor, approval, filing or named signatory is required by law.** The EFVP costs nothing in fees.
  What matters is that it is real, proportionate and kept up to date, because the CAI can inspect (art. 115-116).
- **A vendor kit never replaces the clinic's EFVP.** The only legal substitute is an EFVP done during a product
  certification (art. 106 al. 4); the product is not certified. The vendor cannot take on the clinic's obligations
  either: the art. 101 agreement works only between *organismes* and must be sent to the Minister and the CAI.
- The CAI guide and template are used **by analogy only**: the guide itself says it covers the public-sector Act and
  the private-sector Act, not the LRSSS. The LRSSS-specific text is the MSSS guide 24-522-03W s. 9.3.5.
- The structure follows the CAI template (summary; project; roles; information and data flows; compliance; risks and
  mitigation; action plan; approval), with risks rated **for the people concerned** on a 4 × 4 likelihood × severity
  grid, and non-compliance treated as unacceptable rather than as a risk to mitigate.

## The honest state of the product

The assessment concludes that the product **must not be used with real patient data yet**. The blocking findings
(all verified in code, file paths in appendix A of `efvp-produit.md`):

1. The health-card number (NAM) can be rebuilt without the key from the plaintext mask, birth date and sex.
2. Nothing defines hosting, encryption at rest, backups, database TLS or key management; all other health data is
   plaintext in PostgreSQL.
3. Most reads of patient data are not audited; the audit log is append-only at the application level only.
4. The patient link is a long-lived bearer secret in a URL that opens the whole message thread.
5. No art. 77 contract and no art. 78 cross-border analysis exist (Twilio processes in the United States).
6. There is no structured export (art. 106 al. 2).

## What is still the privacy officer's (or the clinic's) decision

The documents flag these and never decide them:

- Whether each clinic really is an Annex II *cabinet privé de professionnel*.
- Recording the NAM for care that is not publicly funded (LRSSS art. 13; A-29 art. 9.0.0.1 and 9.1).
- Whether reception may look up and record the NAM without seeing it (phase 1A, `HEALTH_CARD_CAPTURE`).
- Removing the existing NAM mask (recommended).
- Retention periods for every category, including the new tables of phases 1B-3.
- The collection notice (art. 14), consent wording, message wording (including whether to drop "après votre
  intervention").
- Hosting location and every subcontractor outside Quebec; the art. 78 conclusion of "adequate protection".
- Who receives links and messages for a 14-17-year-old; any delegation by or to minors; the art. 24 procedure.
- Identity methods that count for a verified patient account; what the patient access journal shows.
- Acceptance of each residual risk above the tolerance threshold, and the signature.

## Open legal points (interpretation, not settled)

- Hosting in a Canadian region outside Quebec (e.g. Toronto) likely triggers art. 78; no decision was checked.
- Certification looks optional for a stand-alone clinic tool with no DSQ link, but the quebec.ca trigger "deployed in
  more than one establishment" is ambiguous: ask the Bureau de certification in writing before relying on it.
- Whether a vendor release counts as a "refonte" that re-triggers art. 106 for each clinic is undefined; the
  documents ship a delta EFVP per release anyway.
- DRI particular rules (art. 97) can bind Annex II clinics without certification; which current rules do was not
  identified.
- R-22.1 r.2 art. 17 (every 2 years) is a technology-standards evaluation, **not** an EFVP refresh.

## Cost note for the owner

The cheapest robust path: host in a Quebec region (backups included) and choose Quebec or Canadian email/SMS providers,
which removes most of the art. 78 work for every clinic; ship the art. 77 contract annex and this kit with the product
so each clinic needs a few hours of decisions, not a consultant; do the engineering actions below before the first
clinic. The one item that costs money and is worth budgeting before the patient portal (phase 2) is an independent
penetration test.

---

## Engineering actions the EFVP requires

Each item is a concrete code or configuration change. IDs match the action plan in `efvp-produit.md` §10.
Severity: **Critical** = blocks any production use with real data; **High** = before production unless the clinic
accepts the residual risk in writing; **Medium** / **Low** = scheduled. "Gate" = the latest phase it must ship
before. Paths: `M/` = `aftercare-api/src/main/java/com/aftercare/aftercareapi/`, `R/` = `aftercare-api/src/main/resources/`,
`W/` = `fe-aftercare-web/src/`. Every new endpoint still needs its `AccessPolicy` row, the matching `AccessMatrix`
row at the same index, and a test (see the API journal).

| ID | Severity | Gate | Change |
|---|---|---|---|
| A-01 | Critical | Prod | **Remove the reconstructable NAM mask.** New migration (next free V-number, never edit a pushed one) that sets `patients.health_number_masked` to NULL for all rows and stops writing it (`HealthNumbers.mask` used only inside the audited reveal response). Replace `healthNumberMasked` in `PatientMedicalDTO` with `healthNumberOnFile: boolean`; update the web medical card to show « NAM au dossier ». Test: no endpoint response other than `POST /api/patients/{id}/health-number/reveal` contains any NAM digit. |
| A-02 | Critical | Prod | **Audit every read of patient data.** Add audit rows (via the batched `recordListView` / `recordAccessBatch` pattern of the arrivals spec, one transaction, never REQUIRES_NEW per row) to: `GET /api/patients`, timeline, document list, check-ins (per patient and feed), alerts, follow-ups, every appointment read (list, detail with intake, per patient, metrics), emergency contacts, care team, contact preferences, notification list, message inbox and unread count, reports (aggregate row). Add `PATIENT_CREATED`, link regeneration, follow-up/appointment create/close/status and alert acknowledge/resolve as audit actions (re-create the CHECK constraints). Audit patient-link reads, submits and thread reads with actor `patient:link:{linkId}`; count failed link lookups per IP (aggregate, no code). Add `actor_role` (spec 1A). |
| A-03 | High | Prod | **Patients list**: server-side paging and search for `GET /api/patients` (default page size ≤ 50), a minimal row DTO (no email/phone in list rows unless the screen needs them), an audit row per patient returned (de-duplicated per actor/patient/day). Update the patients page and the appointment form's patient select to use search. |
| A-04 | Critical | Prod | **Staff session hardening.** (a) Web idle lock: after N minutes without input (setting, default 10), clear the in-memory token and require re-login (Auth0 `logout({ openUrl: false })` + route to sign-in); never persist tokens (`cacheLocation` stays memory). (b) API: optional check that the access token's `amr` claim contains `mfa` when `AUTH_REQUIRE_MFA=true` (default true outside `local`), error `MFA_REQUIRED`. (c) Deployment doc: Auth0 tenant MFA required, access-token lifetime ≤ 1 h, refresh rotation, brute-force protection. |
| A-05 | High | Prod | **Staff API limits and anomaly signals**: per-staff token bucket on `POST /api/patients/*/health-number/reveal` (e.g. 20/h) and on list/search endpoints; a daily job that writes an admin-visible summary of unusual volumes (reveals, lookups, list reads per staff member). Return 429 with `Retry-After` from the controller. |
| A-06 | High | Prod | **Patient-link hardening.** (a) Ops: reverse-proxy/CDN/Tomcat access-log rule that rewrites `/q/*` and `/api/public/q/*` paths to `/q/[redacted]` (document it and add a startup warning when Tomcat access logs are enabled). (b) New staff action "revoke link without reissue" (follow-up and appointment) and "revoke all links of a patient", audited. (c) Hard cap on follow-up link lifetime (setting, e.g. 30 days, re-issued automatically by reminders). (d) Product decision recorded: whether a link opens only messages tied to its follow-up/appointment instead of the whole thread. |
| A-07 | Medium | 2 | Optional **care-team restriction**: clinic setting; when on, clinical reads of a patient not on the reader's care team require a reason (break-glass) and write a distinct audit action. |
| A-08 | Critical | Prod | **Deployment baseline** (infra-as-code or a written runbook kept in `docs/`): Quebec region for database, document storage and **backups/DR**; encrypted volumes and backups; `DB_URL` with `sslmode=verify-full` (fail startup in non-local profiles when TLS is absent); backup retention aligned with the clinic's retention; quarterly restore test; HTTPS only with HSTS. Fill `application-prod.yml` with the safe defaults. |
| A-09 | High | Prod | **Key management**: `PHI_ENCRYPTION_KEY` from a secret manager; support several keys by id (`v1:`, `v2:` prefixes already reserve this) with a re-encryption job (`JobLockService`) and a documented rotation procedure; optional separate `PHI_INDEX_KEY` for the 1A blind index (spec Q4). |
| A-10 | High | Prod | **Retention completeness**: purge categories for soft-deleted notes and medical items, appointments + intakes + appointment links + flags, emergency contacts of deleted patients, and (when built) previsit rows, change requests, portal sessions/challenges/invites; an ADMIN "destroy patient file" flow (two-step, reason, audited, produces a destruction record with counts and date, r.2 art. 12-14) that deletes every row and blob of the patient. |
| A-11 | Critical | Prod | **Structured export now** (art. 106 al. 2): staff endpoint `POST /api/patients/{id}/export` (`CLINICAL_READ`, new `AccessPolicy` row) streaming a FHIR R4 `Bundle` (`Patient`, `Appointment`, `QuestionnaireResponse`, `Communication`, `AllergyIntolerance`, `MedicationStatement`, `Procedure`, `Condition`, `DocumentReference`) and a PDF; never stored; audited `PATIENT_EXPORTED`. Reuse the builder later for the phase-2 portal export. |
| A-12 | High | Prod | **Clinic exit and vendor failure**: ADMIN-triggered full export of the clinic (all patients as FHIR NDJSON + document files + audit log CSV), encrypted archive, audited; a documented tenant-destruction procedure with a signed attestation; an escrowed copy of the deployment runbook and key-recovery procedure. |
| A-15 | High | Prod | **Tamper-evident audit log**: separate DB role for the application with INSERT/SELECT only on `audit_events`; deletion only through a SECURITY DEFINER purge function used by the retention job; trigger rejecting UPDATE; hash chain column (`prev_hash`, `row_hash`) or a daily signed export to write-once storage. Replace free-text `reason:` in audit `detail` with a closed list plus an optional note stored outside the audit row (or encrypted). |
| A-16 | Medium | Prod | **Upload scanning**: scan uploads with ClamAV (or the host's scanner) before storing in `document_blobs`; reject and audit on detection; keep the first-bytes type check. |
| A-17 | Medium | 1A | Make gender and address optional in `PatientDTO` and the web form (spec D11); add a clinic setting to hide them entirely if the clinic decides they have no purpose. |
| A-17b | Medium | Prod | Clinic-selectable **neutral message wording** set (no "intervention", no "rendez-vous" type) in `NotificationTemplates`, still FR + EN, still whitelisted placeholders; default chosen by the privacy officer. |
| A-18 | Medium | Prod | **Web security headers** from the host config (documented, tested in a smoke check): `Content-Security-Policy` (self only; `connect-src` the API and Auth0 domains; no inline scripts), `Strict-Transport-Security`, `X-Content-Type-Options`, `frame-ancestors 'none'`, `Referrer-Policy: no-referrer`. |
| A-19 | Low | Prod | `M/config/DevAuthGuard.java`: also refuse profile `dev` with dev tokens, refuse `local` when the server address is not loopback; CI check that no deployment manifest enables `local`/`dev`. |
| A-20 | Medium | Prod | **Inbound SMS STOP and bounces**: Twilio inbound webhook for STOP/ARRÊT (sets consent `WITHDRAWN`, audited, system actor) and status callbacks; SMTP bounce handling; a bounced or undeliverable contact shows « Coordonnée à vérifier » to staff. |
| A-21 | Low | 1B | Rate-limit buckets in a shared store (DB or Redis) for multi-instance deployments; **fail startup** (not warn) in non-local profiles when requests arrive via a proxy and `RATE_LIMIT_TRUSTED_PROXIES` is empty. |
| A-22 | Low | 1B | `M/Services/PublicMessageService.java` `toDto`: return a role label (« Équipe de soins ») instead of `staffName`, or make it a clinic setting; fix the class comment either way. |
| A-23 | Medium | Prod | **Auditor role**: make `AUDIT_READ` grantable to a non-admin staff member (privacy officer) without the other ADMIN permissions; update `RolePermissions`, `MeControllerTests`, web union and role grid. |
| A-24 | Medium | Prod | **Annual access review report** (r.2 art. 6-7): ADMIN/auditor report over a date range: accesses per staff member, NAM reveals with reasons count, NAM lookups, duplicate overrides, access denials, staff created/deactivated, role changes; CSV export. |
| A-25 | Medium | 2 | **Communications register support** (art. 265): record every communication of information outside the clinic made through the product (exports, documents sent, delegate access) with type of information, recipient, purpose; ADMIN list and CSV. |
| A-26 | High | Prod | **Minors 14-17**: compute age from date of birth; add `contact_holder` (`PATIENT` / `PARENT_OR_GUARDIAN` / `OTHER`) on email and phone; for a 14-17 patient whose contact holder is not `PATIENT` (or unknown), automated sends are held and staff see « Coordonnée d'un parent ? » before sending a link; no portal or pre-visit for that contact until the privacy officer's rule is set. |
| A-27 | High | Prod | **Security alerting and incident tooling**: metrics/alerts on access-denied spikes, failed link lookups, 429 bursts, reveal spikes, failed sign-ins (Auth0 log stream); a written incident runbook in `docs/` (detect, contain: disable staff, revoke links, rotate key; preserve evidence; notify the clinic's officer "sans retard"). |
| A-28 | Medium | Prod | No production data in development or tests: CI check that seed data is synthetic; vendor support access to production is named, MFA, time-boxed and logged. |
| A-29 | High | Prod, 2 | Independent white-box penetration test before the first production clinic and again before `portal_enabled`; dependency vulnerability scanning in CI (Maven and npm) with a fix SLA. |
| A-40 | High | 1A | When phase 1A ships, verify in code and tests: no desk DTO carries a NAM or mask (D10); NAM lookups are `POST` only with `no-store`; every request record carrying a NAM overrides `toString`; 120 lookups per staff member per hour; list-view audit is batched; the box is cleared on send; `?q=` never receives a NAM-shaped term. |
| A-41 | High | 1B | Before `previsit_enabled` can be switched on in production: `RATE_LIMIT_TRUSTED_PROXIES` configured; `X-Previsit-Session` in CORS allowed headers; constant-time birth-date comparison; notice step hidden until a text + version exist; notify the patient (other channel) when consent is withdrawn through a link. |
| A-42 | Critical | 2 | Before `portal_enabled`: A-02 done (the journal must not be shown on an incomplete log), A-29 test passed, tests for 15-minute idle / 12-hour absolute sessions and CSRF, passkey offered after first sign-in, and the privacy officer's §16.3 decisions recorded in the clinic annex. |
| A-43 | Critical | 3 | Before `delegation_enabled`: the privacy officer's §22.2 decisions recorded; the 14th-birthday rule enforced at request time (resolver) and by the job, with clock tests. |

Vendor (non-code) actions that also gate production: A-13 art. 78 analysis per subcontractor, A-14 art. 77 contract
template with every "sous peine de nullité" clause, A-30 the vendor's own P-39.1 privacy officer and published policy,
A-31 written question to the Bureau de certification (certification@sante.quebec), A-32 identify DRI art. 97 rules that
apply to Annex II clinics.
