# PRIV-A-03 — Page, search and minimise the patient list

| Field | Value |
|---|---|
| Source | EFVP action A-03 (`docs/compliance/README.md`, `efvp-produit.md` §10); risk R-06 |
| Severity / gate | High / Prod |
| Status | todo |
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
6. Statement count (Hibernate statistics) for one page of 50 is ≤ 4 (page, follow-ups, alert counts, audit lookup).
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
