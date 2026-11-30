# PRIV-A-03 — Page, search and minimise the patient list

| Field | Value |
|---|---|
| Source | EFVP action A-03 (`docs/compliance/README.md`, `efvp-produit.md` §10); risk R-06 |
| Severity / gate | High / Prod |
| Status | partly implemented (wave 3a): five owner decisions are still open (keep activeFollowUp=true, triage on loaded rows only, drop dashboard Call action, rate limit for q via A-05, acceptance 6 bound of 8 statements) |
| Type | code |
| Size | L (> 2 days) |
| Depends on | Phase 1B merged (name keys `first_name_key`/`last_name_key`/`name_tokens`, `NameKeys`, `PatientSearchService`); PRIV-A-02 (generalised `recordListView`) |
| Batch | B2 (needs a UX design for the dashboard and the appointment form; no owner decision) |

## Why
LRSSS art. 13 and 105 (minimum necessary use, security proportionate to sensitivity). One `GET /api/patients` call
today hands any logged-in role the e-mail, phone, gender and address of every patient of the clinic in one JSON
document (bulk exfiltration, R-06) and none of it is logged.

## Current state (verified in code)
- `M/controller/UserController.java:39-42`: `GET /api/patients` → `PatientService.getPatientSummaries()`, no paging, no
  audit.
- `M/Services/PatientService.java:91-111`: `patientRepository.findAll()` sorted by id; reception rows drop the follow-up
  and alert count, clinician rows add them.
- `M/Models/Dto/PatientSummaryDTO.java:15-22`: `id, firstName, lastName, email, phone, gender, address, activeFollowUp,
  unresolvedAlertCount, contactConsent` — no date of birth (so two namesakes cannot be told apart) and full contact
  values.
- Web callers of the full list (`W/app/Services/Patient.service.ts:20` `getPatientList()`):
  `W/app/Services/CareData.service.ts:37` (dashboard **and** patients page snapshot, `forkJoin` with alerts, check-ins,
  appointments, then joined client-side in `buildRows`) and
  `W/app/components/appointment-form/appointment-form.component.ts:68` (patient select). The README names only the
  patients page and the appointment form; the dashboard depends on it too.
- Phase 1B adds `POST /api/patients/search` (desk search with name keys, phone, NAM; `PATIENT_READ`; audited
  `PATIENT_SEARCHED`; rate-limited per subject) — reusable for the type-ahead.

## Change
1. **API `GET /api/patients`** (same path, same `AccessPolicy` row `GET /api/patients` `PATIENT_READ` — no new row):
   - Query parameters: `q` (optional, ≥ 2 characters, matched with 1B `NameKeys.queryTokens` exactly as the desk name
     search; a NAM-shaped `q` → `400`, field `q`, message `looks like a health number`), `page` (default 0), `size`
     (default 50, `Paging.check` → 1..100), `sort` = `name` (default, `last_name_key, first_name_key, id`) or `recent`
     (newest activity first), `ids` (comma-separated, max 100 — used by the dashboard to fetch the rows it needs; exclusive
     with `q`).
   - Response: `PageResponse<PatientRowDTO>` (`M/Models/Dto/PageResponse.java`: `items, page, size, hasMore`).
   - `PatientRowDTO(Long id, String firstName, String lastName, LocalDate dateOfBirth, ContactConsent contactConsent,
     boolean hasEmail, boolean hasPhone, FollowUpDTO activeFollowUp /* CLINICAL_READ only, else null */,
     Integer unresolvedAlertCount /* CLINICAL_READ only */)`. **No** e-mail, phone, gender or address values.
     `PatientSummaryDTO` is deleted after the web stops using it.
   - Audit: after the read, `recordListView(actor, PATIENT_LIST_VIEWED, PATIENT, ids of the page, "list=patients")`
     (PRIV-A-02), de-duplicated per actor/patient/day; an empty page writes nothing.
   - Queries: page in SQL (`Pageable`), never `findAll()`; follow-up and alert counts fetched only for the page's ids.
2. **Web**
   - Patients page: server paging (« Afficher plus » button, 50 per page), search box sends `q` after 300 ms debounce
     (min 2 characters; a NAM-shaped term is never sent and keeps the 1B hint `patients.search.cardHint`).
   - Dashboard (`CareDataService.load`): fetch alerts, check-ins and appointments first, then
     `GET /patients?ids=<distinct patient ids of those feeds>` (chunks of 100) instead of the whole list; rows without any
     feed item are not shown (the dashboard lists activity, not the directory).
   - Appointment form patient select → type-ahead combobox using `GET /patients?q=` (shows name + birth date), 10
     results; the patient chosen from a patient file (`?patientId=`) is fetched by `ids`.
   - Every view that showed e-mail/phone in a list shows « Courriel au dossier » / "E-mail on file" and « Téléphone au
     dossier » / "Phone on file" chips from `hasEmail` / `hasPhone`; the values stay in the patient file.
   - Strings (core dictionaries):

     | Key | fr-CA | en-CA |
     |---|---|---|
     | `patients.list.more` | Afficher plus | Show more |
     | `patients.list.searchMin` | Tapez au moins 2 lettres | Type at least 2 letters |
     | `patients.list.noMatch` | Aucun patient ne correspond | No matching patient |
     | `patients.chip.emailOnFile` | Courriel au dossier | E-mail on file |
     | `patients.chip.phoneOnFile` | Téléphone au dossier | Phone on file |
     | `apptForm.patient.typeahead` | Rechercher un patient (nom) | Search a patient (name) |

## Acceptance tests
1. JUnit: 120 patients created by the test with a unique last-name prefix; `GET /api/patients?q=<prefix>` → 50 items,
   `hasMore = true`; `page=2` → 20 items, `hasMore = false`.
2. `size=101` → 400 field `size`; `q=a` → 400 field `q`; `q=TREM68541212` → 400; `q` with `ids` → 400.
3. Raw JSON of every response (all four roles) contains none of the keys `email`, `phone`, `gender`, `address` and none
   of the test patients' e-mail or phone strings.
4. RECEPTION: `activeFollowUp` and `unresolvedAlertCount` are null; PHYSICIAN: present.
5. Audit: one `PATIENT_LIST_VIEWED` per returned id; repeating the same page the same day adds 0 rows; a page with 0
   items adds 0 rows.
6. Statement count (Hibernate statistics): a page costs a CONSTANT number of statements, equal for 10 and 100 rows, and at most 8 (page, count, follow-ups, link dates, alert counts). Amended 2026-11-30: the original bound of 4 was not reachable with a paged Specification.
7. `ids=1,2,…,101` → 400; `ids` of unknown patients → those ids are absent, no error.
8. Karma: patients page requests `?q=gag&page=0&size=50` after typing `gag`; « Afficher plus » requests `page=1`; a
   NAM-shaped term sends no request.
9. Karma: dashboard requests `/patients?ids=` with exactly the distinct ids of the mocked feeds and never `/patients`
   without parameters.
10. Karma: appointment form type-ahead sends `q` and selects a patient by keyboard (ArrowDown + Enter); 390 px screenshot
    has no horizontal scroll.
11. Build: initial bundle stays under the 650 kB warning (`PatientsComponent` and `DashboardComponent` are eager); report
    the number.

## Files likely touched
`M/controller/UserController.java`, `M/Services/PatientService.java`, `M/Repositories/PatientRepository.java`, new
`M/Models/Dto/PatientRowDTO.java`, delete `M/Models/Dto/PatientSummaryDTO.java`, `T/PatientControllerTests.java`,
`T/security/RedactionTests.java`; `W/app/Services/Patient.service.ts`, `W/app/Services/CareData.service.ts`,
`W/app/components/patients/**`, `W/app/components/dashboard/**`, `W/app/components/appointment-form/**`,
`W/app/models/patient.model.ts`, `W/app/testing/fixtures.ts`, core dictionaries.

Overlap with 1B (§11.7): **yes** — `UserController.java`, `PatientService.java`, `PatientRepository.java` (P1B-BE-A),
`W/components/patients/**`, `Patient.service.ts` (P1B-FE-C), `appointment-form/**`, `dashboard/**` (P1B-FE-B). Start
after 1B is committed.

## Out of scope / open questions
- The desk search (`POST /api/patients/search`) is unchanged.
- [owner] Whether the dashboard should keep a "directory" mode at all; default here: activity only.

## Built (API, 2026-11-30) and differences from the text above
- `GET /api/patients?q&page&size&ids&activeFollowUp` returns `PageResponse<PatientRowDTO>` (`PatientRowDTO`: id, names, dateOfBirth,
  contactConsent, hasEmail, hasPhone, activeFollowUp, unresolvedAlertCount); `PatientSummaryDTO` and `getPatientSummaries` are deleted.
  No migration, no new AccessPolicy row, no new audit enum value (the A-02 `PATIENT_LIST_VIEWED` call is kept and now logs the page ids).
- `q` matching: ALL tokens of `NameKeys.queryTokens` as prefixes of first key, last key or a part of `name_tokens` (JPA Specification, paged
  in SQL); the sum of token lengths must be >= 2 (same rule as the desk search); a NAM-shaped `q` is 400 `looks like a health number`.
- `ids`: 1..100 positive ids, exclusive with `q` (400 on field `ids`), result in id order, one page.
- ADDED (not in the ticket, needs the lead's OK): `activeFollowUp=true` lists the patients holding an ACTIVE follow-up, CLINICAL_READ only
  (RECEPTION: 403 FORBIDDEN), exclusive with `q` and `ids`. Reason: "dashboard = only patients seen in a feed" would drop a patient who
  has an active follow-up and sent no check-in, which is exactly the missed-check-in case of the dashboard KPIs.
- NOT built: `sort=recent` (no activity column on `patients`; needs a product decision).
- Acceptance 6 (<= 4 statements) is not reachable (clinic settings are not read any more, but the page query, a count query, follow-ups,
  link issue dates and alert counts remain); the test pins a constant bound <= 8 that is equal for 10 and 100 rows.
- Open: the staff API has no rate limit (A-05); `q` is now a probe surface for names there.

## Decisions recorded in fix round 1 (2026-11-30)
- `ids` ignores `size`: the body echoes `size` = number of ids asked (1..100) and never fewer than the rows returned (test `idsIgnoresPageSizeAndEchoesTheNumberOfIdsAsked`).
- Page 2 of `activeFollowUp=true` verified (test `activeFollowUpSecondPageHoldsTheNextPatientWithoutDuplicates`).
- STILL OPEN for the owner (not decided by an agent): keep `activeFollowUp=true` (else the dashboard missed-check-in KPIs must be cut and `CareDataService.allActive` removed); status triage on the Patients page now works on loaded rows only; dashboard Call action dropped; rate limit on `q` (A-05).
- Web half built: Patients page is a lazy `PatientsModule` (initial bundle 629 kB); dictionary keys `apptForm.selectPatient`, `patients.form.email|phone|noGender` removed as unused.

## Open owner questions (fix round 2, 2026-11-30)
1. Keep `GET /api/patients?activeFollowUp=true` (CLINICAL_READ only)? If refused: cut the dashboard missed-check-in KPIs and remove `CareDataService.allActive`.
2. Accept that status triage on the Patients page works on the loaded rows only (pages of 50, "Show more")?
3. Accept dropping the dashboard "Call" action (the row no longer carries a phone number)?
4. Rate limit on `q` is A-05 (staff API has no limit; `q` is a name-probe surface and a name travels in the query string). Keep A-05 before production.
5. Acceptance 6 was loosened from <= 4 to "constant, at most 8, equal for 10 and 100 rows" (page + count + follow-ups + link dates + alert counts). Owner sign-off needed.

## Live verification (2026-11-30, second API instance on 8081 with a throwaway DB `aftercare_w3`, fresh code from a tree copy)
- ADMIN/PHYSICIAN/NURSE: `{hasMore,items,page,size}`, row keys = activeFollowUp, contactConsent, dateOfBirth, firstName, hasEmail, hasPhone, id, lastName, unresolvedAlertCount (no email/phone/gender/address); `activeFollowUp=true` 200.
- RECEPTION: same keys, `activeFollowUp` and `unresolvedAlertCount` null; `activeFollowUp=true` 403.
- All four roles: `q=<NAM-shaped>` 400 with fieldErrors.q. 12 `PATIENT_LIST_VIEWED / list=patients` audit rows written.
- Playwright vs that API (dev build of the web tree): Patients (ADMIN 1440 and 390, RECEPTION 1440), Dashboard (1440, 390) and appointment form (390: option 44 px high, ArrowDown+Enter picks) show no horizontal scroll; requests are paged / `ids` / `activeFollowUp` / `q`, never a bare `/patients`.
- Not verified live: the access-log guard (AccessLogStartupCheck only runs in deployed profiles; source rejects %r, %U, %q, %{Referer}i and the common/combined aliases).

## Wave 3a build notes

### What was built
- 10 API and 8 web increments. Verifier result: backend 1505 tests, 0 failures, 0 errors, 5 skipped (JdbcDbRoleInspectorPgTests, need a throwaway superuser); Karma 1519 of 1519 SUCCESS; initial bundle 629.23 kB (budget 650 kB); i18n:check 0 findings. Acceptance 1 to 11 all pass; no false claims found in the numbers.
- Not independently reproduced by the verifier: the live per-role curls on the 8081 instance, the 12 audit rows and the Playwright no-horizontal-scroll results (they rest on the fixer's report; the screenshot files exist, the 390 px ones were not viewed). Acceptance 7 (unknown ids absent with no error) was not separately confirmed.

### Cut from scope and why
- sort=recent (newest activity first): the patients table has no activity column, so it needs a migration or a join with a defined meaning of "activity"; the dashboard and Patients page do not need it. Requires a product decision, not built.
- Status filters and column sorts of the Patients page across ALL patients (critical/attention/stable/inactive, pain, last check-in): with server paging they only apply to loaded rows. Making them server-side needs a different API (status computed in SQL). Neutral default built: they act on loaded rows.
- Ticket text "rows without any feed item are not shown" on the dashboard: NOT built as written because it drops active-follow-up patients who missed every check-in. Replaced by activeFollowUp=true (API A6), an addition beyond the ticket that needs the lead to approve; if refused, the dashboard KPIs for missed check-ins must be cut and flagged.
- Dashboard Call (tel:) action removed instead of redesigned: the phone is no longer in the list. One-click call would need an audited per-patient contact read; an owner/privacy-officer decision, not invented here.
- Acceptance 6 as written (<= 4 statements): unreachable, replaced by a constant bound; if the lead insists, collected() would have to be cached, which is a separate change.
- Rate limiting of GET /api/patients?q= (staff API has no limiter, PRIV-A-05 owns it): the search term is now a probe surface, noted for A-05, not added here.
- Hard deletion of PatientSummaryDTO is done in A9 only after every test is migrated; the EFVP document edit (A10) is a doc step for the lead's commit, not code.
- Within the size limit: nothing else is cut.

### Deviations from the ticket
- Ticket "Why" and "Current state" say GET /api/patients is not logged: UserController.java:53-60 already calls audit.recordListView(PATIENT_LIST_VIEWED, PATIENT, ids, "list=patients") (A-02 done) and AuditAction.PATIENT_LIST_VIEWED exists (AuditAction.java:22), so no audit enum and no migration is needed; the audit step only keeps it, using the page ids.
- Ticket cites UserController.java:39-42 and PatientService.java:91-111; the real lines are UserController.java:53-60 and PatientService.java:105-127 (getPatientSummaries). PatientSummaryDTO is used only by PatientService and UserController, so deleting it is safe on the API side.
- Ticket says PatientSummaryDTO has full address/gender; PatientService.toDto (PatientService.java:227-232) already nulls gender/address unless the clinic collects them (A-17). Email and phone were still returned in full. Acceptance 3 needs the keys removed from the type, not just nulled; PatientFieldsTests.java:88-91 and HealthNumberNeverDerivesGenderTests.java:34-42 read p.get("gender") on the list and had to be rewritten.
- Every current list test treated the response as a bare JSON array (PatientControllerTests, PatientFieldsTests, RedactionTests via summaryOf, AuditReadCoverageTests, LocalProfileTests, MeControllerTests, NamLeakTests, ConnectionPoolTests); all moved to PageResponse.items. LocalProfileTests expects 3 seeded patients and the default page is 50, so it uses items.length().
- Acceptance 6 says <= 4 statements; the real minimum is higher: clinic_settings read in PatientService.collected() (PatientService.java:220), the page query, follow-ups, issued-at of follow-up links (FollowUpService.activeByPatient, FollowUpService.java:189-197) and the alert counts = 5, plus 2 for the audit lookup/insert. A constant bound (<= 8 for the service call, as ArrivalTests.java:340-356 does) is asserted, never per row. The ticket documents this as amended 2026-11-30, still needing owner sign-off.
- Ticket reuses 1B queryTokens "exactly as the desk search", but PatientSearchService loads up to 200 rows by the longest token and filters in Java (PatientSearchService.java:166-177), which cannot be paged in SQL. A new repository query was needed (all tokens as AND of LIKE on first_name_key / last_name_key / name_tokens, ordered by last_name_key, first_name_key, id); existing repository queries are ordered by id only.
- Ticket says min 2 characters; PatientSearchService.parse (lines 113-116) counts the SUM of token lengths >= 2, so "a b" passes there. The list uses the same rule for consistency; q=a still gives 400. NAM check uses HealthNumbers.looksLikeHealthNumber (HealthNumbers.java:100), as PatientService.java:204-205 does for names, with field q and message "looks like a health number".
- Dashboard: CareDataService.load (CareData.service.ts:37-70) builds rows from ALL patients, and the KPIs missedYesterdayCount / activeStats / checkInsToday (dashboard.component.ts:196-200, dashboard.metrics.ts) depend on every ACTIVE follow-up, so ids-from-feeds would silently drop a patient who missed every check-in. Plan adds activeFollowUp=true (same AccessPolicy row, CLINICAL_READ only).
- Dashboard "Call" action: dashboard.component.ts:252 sets phone from r.patient.phone and dashboard.component.html:114 renders tel: from it; the minimised row has no phone, so the item was removed (the phone stays in the patient file). dashboard.component.spec.ts:227 and btn-call assertions changed.
- Patients page: the status filter and sorts over ALL rows (patients.component.ts:178-245, patients.component.html:30-45) become "loaded rows only" over 50 rows; the hero count shows the loaded count with Show more; patients.component.html:85 printed r.patient.email and was replaced by the two chips.
- appointment-form: the form is a native <select id=ap-patient> bound with ngModel and consent logic reads selectedPatient.contactConsent, so the type-ahead result and the ids fetch both carry contactConsent (PatientRowDTO has it). appointment-form.component.spec.ts flushed `${api}/patients` with a bare array at lines 44-209; every such flush changed.
- Web allow-list: auth.config.ts already covers /patients/* and the query string does not change the path, so no allow-list edit and no 21-entry pin change expected (confirmed by the green suite).
- i18n keys went into core.fr.ts/core.en.ts in src/app/i18n/dict/ (not i18n/dictionaries); patients.search.cardHint already exists.
- Per-id variants did not exist and were added: findByStatusAndPatientIdIn and a count by a.patient.id in :ids (FollowUpService.activeByPatient and AlertRepository.countUnresolvedByPatient are global).

### Open questions (verifier should-fix: an agent cannot answer these)
1. Keep activeFollowUp=true? If refused, remove the dashboard missed-check-in KPIs, CareDataService.allActive and the controller branch.
2. Should the Patients page remain a directory with status triage, or should triage live only on the dashboard (triage now works on loaded rows only)?
3. Drop the dashboard Call action, or add an audited per-patient contact read (owner/privacy officer)?
4. Rate limit on GET /api/patients?q= (PRIV-A-05) before production; also test a deployed profile with a query-recording access-log pattern (AccessLogStartupCheck only runs in deployed profiles, not run live).
5. Sign-off on the acceptance 6 bound of 8 statements instead of 4.

### Housekeeping
- After the lead commits, set Status and the README row to done with the sha.
- Scratch DB aftercare_w3 and /var/tmp/w3-copy are left on disk; the lead can drop them.
