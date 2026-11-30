# Compliance documents: privacy impact assessment (EFVP)

**This is not legal advice.** These documents were prepared by the product team as support material. They describe
the product truthfully as of 2026-11-27 and point to the law, but they do not replace a lawyer's opinion or the
clinic's own decisions.

Version 1.1 (2026-11-27) was revised after a CAI-inspector-style review (46 points) and a red-team pass on the code
(33 points). Every point was integrated except those listed in appendix E of `efvp-produit.md` ("Critiques rejetées
ou acceptées en partie").

## What is here

| File | Language | What it is | Who uses it |
|---|---|---|---|
| `efvp-produit.md` | French | The product part of the privacy impact assessment (*évaluation des facteurs relatifs à la vie privée*): description, purposes, deployment model, data inventory, data flows, roles and access, necessity and proportionality per data element (the health-card number in particular), legal frame, legal basis per use, patient rights, retention, hosting and transfers outside Quebec, subcontractors, security measures that exist and those that do not, a list of non-compliances that block production, a scored risk register for phases 0, 1A, 1B, 2 and 3, action plan, incident response, change control, sign-off, code evidence, rejected critiques | The vendor maintains it; each clinic adopts it |
| `efvp-annexe-clinique.md` | French | A template the clinic's *personne responsable de la protection des renseignements* fills in and signs: who is responsible (including the art. 105 governance policy and the r.2 art. 4 restriction contact), which modules are switched on, automated actions, staff and roles, which vendor subcontractors it authorises, necessity decisions, notice and consent wording, retention periods with their legal basis, incident contacts, local devices, local procedures (art. 265 register, art. 7 restrictions, outage fallback), acceptance of residual risks, public register entries | Each clinic |
| `README.md` | English | This file, plus the engineering actions the assessment requires | The build team |

## Why they exist

- A private clinic (*cabinet privé de professionnel*, LRSSS Annex II) is an *organisme* under the Act respecting
  health and social services information (LRSSS, R-22.1). Art. 106 requires the clinic to assess "tout projet
  d'acquisition" of a technology product that handles the information it holds, i.e. at the project stage, before the
  decision to acquire (interpretation). **The clinic itself must carry out the EFVP.**
- Offences that this product actually exposes a clinic to: keeping information in contravention (art. 159 par. 1,
  3 000-30 000 $), failing to report an incident (art. 159 par. 4), breaching an art. 77 agreement (art. 159 par. 5,
  art. 160 par. 5), collecting, accessing or using in contravention (art. 160 par. 2, 15 000-150 000 $), holding
  information without meeting art. 99-111 (art. 160 par. 7). Doubled for directors and officers (art. 162), doubled
  on a first repeat and tripled after that (art. 161), each day a separate offence (art. 163).
- **No outside assessor, approval, filing or named signatory is required by law.** What matters is that it is real,
  proportionate and kept up to date, because the CAI can inspect (art. 115-116).
- **A vendor kit never replaces the clinic's EFVP.** The only legal substitute is an EFVP done during a product
  certification (art. 106 al. 4); the product is not certified. The vendor cannot take on the clinic's obligations:
  the art. 101 agreement works only between *organismes*.
- The CAI guide and template are used **by analogy only** (the guide covers the public-sector and private-sector Acts,
  not the LRSSS). The LRSSS-specific text is the MSSS guide 24-522-03W s. 9.3.5.
- Risks are rated **for the people concerned** on a 4 × 4 grid. Scores are **proposed by the vendor and rated by the
  clinic**; the vendor accepts no residual risk. Non-compliance is never scored: it is listed separately and must be
  eliminated.

## The honest state of the product

The assessment concludes that the product **must not be used with real patient data yet**.

**A. Non-compliances and non-acceptable items** (cannot be accepted, must be eliminated before production):

| ID | What | Law | Action |
|---|---|---|---|
| R-11 | Unlimited retention by default; no way to destroy a whole file or soft-deleted items | art. 16, 111; art. 159 par. 1 | A-10 |
| R-13 | Transfer or storage outside Quebec without an art. 78 assessment and an art. 77 agreement reflecting it (where each subcontractor processes must come from the subcontractor, not from our README) | art. 77, 78 | A-08, A-13, A-14, A-50 |
| R-14 | No art. 77 contract | art. 77 (void otherwise) | A-14 |
| R-46 | No structured export | art. 106 al. 2 | A-11 |
| R-49 | Clinic training, confidentiality undertakings, annual reviews | r.2 art. 1-2, 6-7 | clinic annex |
| R-51 | No art. 265 communications register: today the art. 18 right ("who received my information") is served by that register, not by our audit log | art. 265, 18 | A-25 |
| R-52 | Unneeded data forced at collection: free-text gender, address, mandatory e-mail and phone | art. 13; art. 160 par. 2 | A-17 |
| R-53 | A patient's art. 7 restriction ("this clinician must not see my file") cannot be applied | art. 7; r.1 art. 3; r.2 art. 4, 11 | A-07 |
| R-54 | Patients answer and write through `/q/` links with no art. 14 notice in phase 0 | art. 14 | A-54 |
| R-25 | Placeholder questionnaires and alert thresholds active on real patients (safety) | — | A-53 |
| R-72 | (1B) Notice step switched on without validated text | art. 14 | A-41 |

**B. Technical blockers (scored "very high")**, all verified in code (paths in appendix A of `efvp-produit.md`):

1. The NAM can be rebuilt without the key from the plaintext mask, birth date and sex, by any `CLINICAL_READ` user
   through `/medical`, with no audit trail. The shortened mask of spec r3 (`•••• •••• ••12`) does **not** fix this.
2. Nothing defines hosting, encryption at rest, backups, database TLS or key management; all other health data is
   plaintext; the app connects as the `postgres` superuser by default.
3. Most reads are not audited (including a clinician's `GET /api/patients/{id}`, thread pages fetched with
   `before`, all link reads, `NOT_STAFF` denials); the audit log is append-only at the application level only.
4. The patient link is a bearer secret in a URL (≤ 31 days for a follow-up) that opens the whole message thread, and
   **reception receives it in clear** with a Copy button, so reception can read clinical messages unaudited and post
   answers as the patient.
5. Reception can redirect a patient's links: change the e-mail, re-grant consent at once, send the link.
6. The staff session does not really end: the Auth0 session mints a new token after a reload; MFA is not enforced.
7. Spring Boot 3.2.3 (out of open-source support, interpretation), SMTP STARTTLS not required, `log` notification
   providers by default that mark messages "sent" without sending, and a one-person vendor with no separation of duties.

## Top 10 scored risks (vendor proposal; the clinic rates them)

| Rank | ID | Risk | Now | Target |
|---|---|---|---|---|
| 1 | R-07 | Staff account taken over; no enforced MFA; Auth0 session survives closing the tab | 12 | 4 |
| 2 | R-02 | Database or backup stolen; plaintext health data; superuser DB role | 12 | 4 |
| 3 | R-43 | Links and thread redirected by a contact change followed by consent re-grant | 12 | 6 |
| 4 | R-01 | NAM rebuilt from mask + birth date + sex, unaudited | 12 | 2 |
| 5 | R-41 | 14-17-year-old: links and messages reach a parent; parent's consent has no effect | 12 | 8 (written acceptance) |
| 6 | R-24 | Wrong file or duplicate: care given on another patient's data | 12 | 8 until measured in a pilot |
| 7 | R-15 | One-person vendor fails (departure, bankruptcy, key loss) | 12 | 4 |
| 8 | R-48 | Known or unknown vulnerabilities (unsupported framework, no pen test) | 12 | 6 |
| 9 | R-27 | Staff (reception included) open a link they issued: read the clinical thread unaudited, forge answers | 9 | 2 |
| 10 | R-05 | Curious staff browse files; most reads leave no trace | 9 | 4 |

## What is still the privacy officer's (or the clinic's) decision

The documents flag these and never decide them:

- Whether each clinic really is an Annex II *cabinet privé de professionnel*.
- Whether the NAM is necessary **in this product** at all (P1; billing happens elsewhere; the alternative is name +
  birth date search), and for care that is not publicly funded. Product default: not collected.
- Whether reception may look up and record the NAM without seeing it (Q1, `HEALTH_CARD_CAPTURE`). Product default:
  granted to no role. Same for reception inviting patients to the portal (Q8, `PORTAL_INVITE`).
- Removing the NAM mask (recommended; shortening it is not enough).
- The clinic's conclusion on each data element (necessity table §4.1 and re-assessment §9.7): gender, address,
  history, emergency contacts, documents kept in this product.
- Which questionnaires and thresholds are clinically validated (clinician, A-53).
- Retention periods for every category, each with the legal minimum it rests on (the professional-records regulation
  under the Code des professions, any art. 16 al. 2 regulation) and the reason for anything longer.
- The art. 14 collection notice (six elements, per episode of care), how it is given in phase 0, consent wording
  (art. 6), the legal basis of each use (necessity or consent), message wording (including "après votre
  intervention").
- Whether rule-based alerts are profiling (art. 15) and need an extra notice.
- Whether art. 77 sends to the host, SMTP relay and SMS provider must be entered in the art. 265 register; where the
  register is kept and by whom.
- The art. 7 restriction procedure and the designated person (r.2 art. 4).
- Which vendor-proposed subcontractors are authorised; the art. 78 conclusion of "adequate protection"; Auth0 under
  P-39.1 art. 17 (staff HR data).
- Who receives links and messages for a 14-17-year-old, the 14th-birthday transition, any delegation by or to
  minors, the art. 24 procedure.
- Identity methods that count for a verified patient account; what the patient access journal shows.
- Every residual risk above the tolerance threshold, the clinic's own approval conditions, and the signature.

## Open legal points (interpretation, not settled)

- Hosting in a Canadian region outside Quebec (e.g. Toronto) likely triggers art. 78.
- Certification looks optional for a stand-alone clinic tool with no DSQ link; ask the Bureau de certification in
  writing before relying on it.
- Whether a vendor release counts as a "refonte" that re-triggers art. 106 for each clinic; the documents ship a
  delta EFVP per release anyway.
- DRI particular rules (art. 97) can bind Annex II clinics without certification; which current rules do was not
  identified.
- Art. 73 was read: it covers communications under art. 72 (expressly provided by law), not service contracts, which
  fall under art. 78.
- R-22.1 r.2 art. 17 (every 2 years) is a technology-standards evaluation, **not** an EFVP refresh.

## Cost note for the owner

The cheapest robust path: one instance, database, key and backup set per clinic in a Quebec region; Quebec or
Canadian e-mail/SMS providers with body retention turned off, which removes most of the art. 78 work; ship the art. 77
contract annex (clauses quoted word for word) and this kit with the product; do the Critical engineering actions
below before the first clinic. The one item that costs money and is worth budgeting before the first production
clinic and again before the patient portal is an independent penetration test.

---

## Rules every implementer must respect (from this assessment)

- A link code is a grant to read the patient's messages. Never return a plaintext code to a role without
  `CLINICAL_READ`, never widen what a link opens, and audit every link read (A-44, A-02).
- Every read of patient data writes an audit row, whatever the role and whatever the paging cursor (A-02). The audit
  log is a security measure; the art. 18 right goes through the art. 265 register (A-25).
- Re-granting contact consent after a contact change must never be possible for the same person in the same flow
  (A-45); this covers `PUT …/contact-preferences` and spec r3's `PUT …/contact-consent`.
- No plaintext NAM mask anywhere: not the old one, not the shortened one (A-01).
- New data fields are optional unless a documented purpose makes them necessary (art. 13); any new collection from
  the patient needs the art. 14 notice in front of it (A-54).
- No questionnaire or threshold goes live in production without a signed, versioned clinical validation (A-53).
- No retention category without a purge path (A-10).
- One instance, database, key and backup set per clinic; never add shared tenancy without an EFVP update (A-50). Model and checklist: `docs/deployment/per-clinic-model.md`; guard: `TenancyModelTests`.
- No production data in development, tests, or any third-party or AI tool (A-28).
- Fail startup outside `local` on unsafe defaults: superuser DB role, `log` notification providers, STARTTLS off
  (A-52, A-49, A-46).

## Engineering actions the EFVP requires

Each item is a concrete code or configuration change. IDs match the action plan in `efvp-produit.md` §10.
Severity: **Critical** = blocks any production use with real data; **High** = before production unless the clinic
accepts the residual risk in writing; **Medium** / **Low** = scheduled. "Gate" = the latest phase it must ship
before. Paths: `M/` = `aftercare-api/src/main/java/com/aftercare/aftercareapi/`, `R/` = `aftercare-api/src/main/resources/`,
`W/` = `fe-aftercare-web/src/`. Every new endpoint still needs its `AccessPolicy` row, the matching `AccessMatrix`
row at the same index, and a test (see the API journal). Phase labels follow the EFVP (1A = spec r3 1A + 1B, 1B =
spec r3 1C).

| ID | Severity | Gate | Change |
|---|---|---|---|
| A-01 | Critical | Prod | **Remove the reconstructable NAM mask.** New migration (next free V-number, never edit a pushed one) that sets `patients.health_number_masked` to NULL for all rows and stops writing it (`HealthNumbers.mask` used only inside the audited reveal response). Replace `healthNumberMasked` in `PatientMedicalDTO` with `healthNumberOnFile: boolean`; update the web medical card to show « NAM au dossier ». Spec r3's `•••• •••• ••12` stored mask is **not** acceptable: with name, birth date and sex in clear, the last two characters are exactly what is missing. Test: no endpoint response other than `POST /api/patients/{id}/health-number/reveal` contains any NAM character. |
| A-02 | Critical | Prod | **Audit every read of patient data, whatever the role.** Add audit rows (batched `recordListView` / `recordAccessBatch` pattern, one transaction, never REQUIRES_NEW per row) to: `GET /api/patients`, `GET /api/patients/{id}` for **all** roles (`UserController.getPatient` today audits reception only), **every** thread page in `MessageController.thread` (today skipped whenever `before` is set; de-duplicate per actor/patient/day), timeline, document list, check-ins, alerts, follow-ups, every appointment read, emergency contacts, care team, contact preferences, notification list, message inbox and unread count, reports (aggregate row). Add `PATIENT_CREATED`, link regeneration, follow-up/appointment create/close/status and alert acknowledge/resolve as audit actions (re-create the CHECK constraints). Audit patient-link reads, submits and thread reads with actor `patient:link:{linkId}`; count failed link lookups per IP (aggregate, no code). Add `actor_role`. |
| A-03 | High | Prod | **Patients list**: server-side paging and search for `GET /api/patients` (default page size ≤ 50), a minimal row DTO (`PatientSummaryDTO` today carries email, phone, gender, address), an audit row per patient returned (de-duplicated per actor/patient/day). Update the patients page and the appointment form's patient select. |
| A-04 | Critical | Prod | **Staff session hardening.** (a) After N idle minutes (setting, default 10): a **full Auth0 logout** that ends the tenant session, or force re-authentication with `max_age` / `prompt=login` and check `auth_time` in the API; set the Auth0 session idle timeout to the same value. `logout({ openUrl: false })` alone is **not** enough: `getAccessTokenSilently()` (`W/app/auth/auth0-staff-auth.ts`) would mint a new token from the Auth0 session cookie on reload. (b) MFA: an Auth0 post-login Action copies `amr` into the access token (Auth0 does not by default); the API rejects tokens without `mfa` with `MFA_REQUIRED` when `AUTH_REQUIRE_MFA=true` (default true outside `local`); test that a non-MFA login is refused. (c) Deployment doc: access-token lifetime ≤ 1 h, refresh rotation, brute-force protection. |
| A-05 | High | Prod | **Staff API limits and anomaly signals**: per-staff token bucket on `POST /api/patients/*/health-number/reveal` (e.g. 20/h), on list/search endpoints and on **denied requests** (so `audit_events` cannot be flooded with unique-path denials); a daily job that writes an admin-visible summary of unusual volumes. Return 429 with `Retry-After` from the controller. **Status 2026-11-30: API built, not yet verified live by the lead** (`aftercare.staff-limits.reveals-per-hour` 20, `lists-per-hour` 600, `denials-per-hour` 30, 0 disables; in memory per instance, so the effective limit is the value x the number of instances; refill is value/60 per minute, at least 1, so 20/h refills 1 per minute; V12 `security_signals`; daily job 02:40; `GET /api/reports/security-signals` + acknowledge). Web card (Settings, lazy PagesModule) and reveal 429 text built; live check pending. |
| A-06 | High | Prod | **Patient-link hardening.** (a) Ops: reverse-proxy/CDN/Tomcat access-log rule that rewrites `/q/*` and `/api/public/q/*` to `/q/[redacted]`, plus a startup warning when Tomcat access logs are on. (b) Staff actions "revoke link without reissue" and "revoke all links of a patient", audited. (c) Follow-up link lifetime is already ≤ 31 days (`@Max(30)` + 1 grace day): keep it. (d) Link scope: see A-44. |
| A-07 | Critical | Prod | **Art. 7 restriction.** Per-patient restriction by staff member or role category on one or more sections (`patient_access_restrictions`, new migration); enforced in every clinical read path; override only under art. 7 al. 2 (life or integrity at risk, consent not obtainable in time) with a mandatory reason and a distinct audit action; restricted data kept so the restriction holds (r.2 art. 11); ADMIN screen to record the written notice (r.1 art. 3 fields). Optional care-team mode with break-glass on top. |
| A-08 | Critical | Prod | **Deployment baseline** (infra-as-code or a written runbook in `docs/`): Quebec region for database, document storage and backups/DR; encrypted volumes and backups; `DB_URL` with `sslmode=verify-full` (fail startup in non-local profiles when TLS is absent); backup retention aligned with the clinic's retention; quarterly restore test; written RTO/RPO; HTTPS only with HSTS. Fill `application-prod.yml` with the safe defaults. |
| A-09 | High | Prod | **Key management**: one `PHI_ENCRYPTION_KEY` per clinic from a secret manager; several keys by id (`v1:`, `v2:` prefixes) with a re-encryption job (`JobLockService`) and a documented rotation procedure; optional separate index key for the blind index; key custody shared with the clinic. |
| A-10 | Critical | Prod | **Retention completeness** (art. 16, 111): purge categories for soft-deleted notes and medical items, appointments + intakes + appointment links + flags, emergency contacts of deleted patients, and (when built) previsit rows, change requests, portal sessions/challenges/invites; an ADMIN "destroy patient file" flow (two-step, reason, audited, destruction record with counts and date, r.2 art. 12-14) that deletes every row and blob of the patient. |
| A-11 | Critical | Prod | **Structured export now** (art. 106 al. 2): `POST /api/patients/{id}/export` (`CLINICAL_READ`, new `AccessPolicy` row) streaming a FHIR R4 `Bundle` and a PDF; never stored; audited `PATIENT_EXPORTED`; entered in the art. 265 register when sent outside the clinic (A-25). |
| A-12 | High | Prod | **Clinic exit and vendor failure**: ADMIN-triggered full export of the clinic (FHIR NDJSON + document files + audit log CSV) **available at any time on request** (art. 77 3° e), encrypted archive, audited; documented destruction of the instance, database, key and backups with a signed attestation (3° f); escrowed deployment runbook and key-recovery procedure. |
| A-15 | High | Prod | **Tamper-evident audit log** (needs A-52): application DB role with INSERT/SELECT only on `audit_events`; deletion only through a SECURITY DEFINER purge function; trigger rejecting UPDATE; hash chain column or daily signed export to write-once storage. Replace free-text `reason:` with a closed list plus an optional note stored outside the audit row. |
| A-16 | Medium | Prod | **Upload scanning** with ClamAV (or the host's scanner) before storing in `document_blobs`; reject and audit on detection; keep the first-bytes type check. |
| A-17 | Critical | Prod | **Optional fields** (art. 13): make gender, address, e-mail and phone optional in `PatientDTO`, the register endpoint and the web forms; clinic setting to hide gender and address entirely. Never derive sex/gender from the NAM. |
| A-17b | Medium | Prod | Clinic-selectable **neutral message wording** (no "intervention", no appointment type) in `NotificationTemplates`, FR + EN, whitelisted placeholders; default chosen by the privacy officer. |
| A-18 | Medium | Prod | **Web security headers** from the host config, tested in a smoke check: CSP (self only; `connect-src` API and Auth0; no inline scripts), HSTS, `X-Content-Type-Options`, `frame-ancestors 'none'`, `Referrer-Policy: no-referrer`. |
| A-19 | Medium | Prod | `M/config/DevAuthGuard.java`: also refuse profile `dev`; at runtime refuse `local` when the bound address is not loopback (today only `server.address` in `application-local.yml`, overridable by `SERVER_ADDRESS`); restrict `/dev/token?sub=` to seeded subjects; CI check that no deployment manifest enables `local`/`dev`. |
| A-20 | Medium | Prod | **Inbound SMS and bounces**: Twilio inbound webhook for STOP/ARRÊT (consent `WITHDRAWN`, audited, system actor) and for any other reply, with an auto-reply « Ne répondez pas par texto; en cas d'urgence, 911 ou 811 » (FR/EN) and no storage of the reply body; status callbacks; SMTP bounce handling; undeliverable contacts show « Coordonnée à vérifier ». |
| A-21 | Low | 1B | Rate-limit buckets in a shared store for multi-instance deployments; **fail startup** in non-local profiles behind a proxy when `RATE_LIMIT_TRUSTED_PROXIES` is empty. |
| A-22 | Low | 1B | `M/Services/PublicMessageService.java` `toDto`: role label (« Équipe de soins ») instead of `staffName`, or a clinic setting; fix the class comments of `PublicMessageService` ("Exposes no names") and `AccessLinkService` ("never stored", while `code_enc` stores it reversibly). |
| A-23 | High | Prod | **Auditor role**: `AUDIT_READ` grantable to a non-admin staff member (the privacy officer) without the other ADMIN permissions; update `RolePermissions`, `MeControllerTests`, web union and role grid. |
| A-24 | Medium | Prod | **Annual access review report** (r.2 art. 6-7), **after A-02**: accesses per staff member, NAM reveals with reason counts, NAM lookups, duplicate overrides, access denials (incl. `NOT_STAFF`), staff created/deactivated, role changes; CSV export. |
| A-25 | Critical | Prod | **Art. 265 communications register**: record every communication of information outside the clinic made through the product (exports, documents sent, delegate access; optionally art. 77 sends if the privacy officer decides so) with nature of the information, recipient, purpose and justification; ADMIN/auditor list and CSV; a patient-facing view later in the portal. |
| A-26 | High | Prod | **Minors 14-17**: compute age from date of birth; `contact_holder` (`PATIENT` / `PARENT_OR_GUARDIAN` / `OTHER`) on e-mail and phone; `consent_given_by` (`PATIENT` / `PARENT` / `OTHER`) on contact consent, and refuse a parent's consent for a patient aged 14+ (art. 6 al. 4); automated sends held and « Coordonnée d'un parent ? » shown before any link for a 14-17 patient whose holder is not `PATIENT`; a daily job flags files of patients turning 14 whose contact holder is a parent (phase 0 contacts, not only phase-3 delegations). |
| A-27 | High | Prod | **Security alerting and incident tooling**: metrics/alerts on access-denied spikes, `NOT_STAFF` denials counted per subject and IP (today `StaffAccessDeniedHandler` writes nothing for them), failed link lookups, 429 bursts, reveal spikes, failed sign-ins (Auth0 log stream); written incident runbook in `docs/`. |
| A-28 | High | Prod | **Vendor access**: production reachable only through a logged bastion, named, MFA, time-boxed; break-glass needs the clinic's approval; no production data in development, tests or any third-party or AI tool (CI check that seed data is synthetic); key custody split with the clinic. |
| A-29 | High | Prod, 2 | Independent white-box penetration test before the first production clinic and again before `portal_enabled`. |
| A-40 | High | 1A | When the desk phases ship, verify in code and tests: no desk DTO carries a NAM or mask (D10); NAM lookups are `POST` only with `no-store`; every request record carrying a NAM overrides `toString`; 120 lookups per staff member per hour; list-view audit is batched; the box is cleared on send; `?q=` never receives a NAM-shaped term; `HEALTH_CARD_CAPTURE` granted to no role until Q1 is recorded; NAM not collected until P1 is recorded. |
| A-41 | High | 1B | Before `previsit_enabled` in production: `RATE_LIMIT_TRUSTED_PROXIES` configured; `X-Previsit-Session` in CORS allowed headers; constant-time birth-date comparison; notice step hidden until a text + version exist; consent shown separately (art. 6); notify the patient (other channel) when consent is withdrawn through a link. |
| A-42 | Critical | 2 | Before `portal_enabled`: A-02 done, A-29 passed, tests for 15-minute idle / 12-hour absolute sessions and CSRF, passkey offered after first sign-in, list of patient-facing privacy settings each defaulting to the most protective value (art. 104), `PORTAL_INVITE` not granted to reception until Q8, and the privacy officer's §16.3 decisions recorded. |
| A-43 | Critical | 3 | Before `delegation_enabled`: the privacy officer's §22.2 decisions recorded; the 14th-birthday rule enforced at request time and by the job, with clock tests. |
| A-44 | Critical | Prod | **Link scope.** A link opens only messages tied to its follow-up or appointment, and none when issued by a role without `CLINICAL_READ` (`PublicMessageService.thread` today returns the patient's whole thread). `POST /api/appointments` and `POST /api/appointments/*/access-code` stop returning the plaintext code (`AppointmentWithCodeDTO`) to roles without `CLINICAL_READ`; the desk uses « Envoyer le lien » (one click, same as today). Any display or copy of a code by staff writes an audit row. Do not credit the reception redaction as a control until this ships. |
| A-45 | Critical | Prod | **Consent re-grant after a contact change.** After `PUT /api/patients/{id}` changes e-mail or phone, setting consent back to `GRANTED` (via `ContactPreferencesService.update` or spec r3's `setConsent` / `PUT …/contact-consent`) requires a different staff member, or the patient (code sent to the **old** contact), or at minimum a second confirmation with a reason, audited; a notice goes to the old contact. Test the three-call redirection path. | **Status 2026-11-30:** backend built, uncommitted (second person or basis + confirmation per clinic policy, `CONTACT_CONSENT_REGRANTED` audit row, notice to the old contact via `CONTACT_CHANGED_NOTICE`); the web part and the privacy officer's wording/policy decisions are still open (ticket PRIV-A-45).
| A-46 | High | Prod | **SMTP TLS**: `mail.smtp.starttls.required=true` and `mail.smtp.ssl.checkserveridentity=true` in `R/application.yml`; refuse to start outside `local` when `SMTP_STARTTLS=false`. |
| A-47 | High | Prod | **Supported framework**: move off Spring Boot 3.2.3 (`aftercare-api/pom.xml`) to a supported line; remove unused starters (`spring-boot-starter-web-services`); Maven and npm dependency scanning in CI that fails the build on known high/critical issues, with a fix SLA. Separate from A-29. |
| A-48 | Medium | Prod | **Catch-all exception handler** in `M/Exceptions/GlobalExceptionHandler.java`: log the exception class name only (no message, no stack with values), return the standard error body; test that an unexpected exception carrying a marker string never reaches the log. |
| A-49 | High | Prod | **No silent "sent"**: refuse to start outside `local`/`dev` when e-mail or SMS sending is enabled with provider `log` (`EMAIL_PROVIDER` / `SMS_PROVIDER` default to `log`), or record a `SKIPPED` status shown to staff instead of `SENT`. |
| A-50 | Critical | Prod | **Per-clinic deployment model** written into the deployment baseline: one instance, database, key, backup set and Auth0 tenant or organisation per clinic; any shared tenancy is a change-control item (EFVP §12.2 point 12, risk R-55) needing isolation tests first. |
| A-51 | Medium | Prod | **Patient page**: do not fetch the thread on load (`W/app/components/patient-questionnaire/patient-questionnaire.component.ts` calls `messages.thread` only to count unread); add a count-only public endpoint (rate-limited, no content) and load the thread only when the user opens Messages, so link scanners and preview bots do not receive it. |
| A-52 | High | Prod | **Database roles**: no default `DB_USERNAME` (today `postgres`); refuse to start outside `local` when the runtime role is a superuser or owns the schema; separate Flyway migration role from the runtime role; document grants. |
| A-53 | Critical | Prod | **Clinical gate**: a questionnaire definition or threshold set cannot be active in a non-local profile unless it carries a clinical validation record (version, validator, date, signature reference); activation refused otherwise; the seeded placeholders stay local-only. |
| A-54 | Critical | Prod | **Phase-0 collection notice**: clinic notice text + version per language (setting); the `/q/{code}` page shows it before the first answer or message (six art. 14 elements, participation optional, refusal has no effect on care) and records the acknowledgement; no link is sent while no notice text exists. |
| A-55 | High | Prod | **Subcontractor retention**: turn off or minimise message-body retention at the SMS provider (body redaction if offered) and the SMTP relay, purge sent bodies through the provider API after delivery, and record these settings in the art. 77 contract and the subcontractor list. |

Vendor (non-code) actions that also gate production: **A-13** art. 78 analysis per subcontractor with its contract,
processing agreement, region, sub-processors, body and log retention and government-access regime attached (Critical);
**A-14** art. 77 contract template quoting obligations 1°, 2° a-c, 3° a-f and the last paragraph word for word, the
subcontractor list, a register of confidentiality undertakings sent to the clinic, and the no-development/no-AI-tool
clause (Critical); **A-30** the vendor's own P-39.1 privacy officer and published policy (High); **A-31** written
question to the Bureau de certification (Medium); **A-32** identify DRI art. 97 rules that apply to Annex II clinics
(Medium).
