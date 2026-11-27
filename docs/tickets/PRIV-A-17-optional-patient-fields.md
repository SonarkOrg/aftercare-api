# PRIV-A-17 — Optional gender, address, e-mail and phone; clinic switch to stop collecting gender and address

| Field | Value |
|---|---|
| Source | EFVP action A-17 (`docs/compliance/README.md`, `efvp-produit.md` §4.1, §4.3, §10); non-compliance R-52 |
| Severity / gate | Critical / Prod |
| Status | implemented and lead-verified 2026-11-27 (review fixes applied, full gate green), awaiting commit |
| Type | code |
| Size | M (1-2 days for the part 1B does not deliver) |
| Depends on | Phase 1B merged (relaxed `PatientDTO`, nullable-safe patient file). [PO] the purpose of gender and address (A-17 row of §4.3) — the build ships with the most protective default below. |
| Batch | B1 |

## Why
LRSSS art. 13: only information necessary for the purpose may be collected; collecting in contravention is an offence
(art. 160 par. 2). Gender and address are used by no logic in the product (EFVP annexe A: `getGender`/`getAddress`
are only copied and compared in `PatientService`), and e-mail and phone are needed only when the patient wants
messages. Forcing them at collection is a non-compliance (R-52). Art. 104 asks for the most protective setting by
default.

## Current state (verified in code)
At HEAD `02d00e9`:
- `M/Models/PatientDTO.java:31-43`: `email` `@NotBlank @Email`, `phone` `@NotBlank`, `gender` `@NotBlank`,
  `address` `@NotNull @Valid`; `M/Models/Address.java:17-25` city/state/zip `@NotBlank`. Unused helper
  `convertGender` (`PatientDTO.java:51-60`, no caller).
- `POST /api/patients/register` (`M/controller/UserController.java:34-37`, `@Valid`) and `PUT /api/patients/{id}`
  (`M/controller/PatientFileController.java:35-40`, `@Valid`) enforce them; `PatientService.update`
  (`M/Services/PatientService.java:134-174`) copies every field.
- Database columns are all nullable already (`V1__baseline.sql:339-353`) — no migration needed for optionality.
- `PatientSummaryDTO` (`M/Models/Dto/PatientSummaryDTO.java:15-22`, `GET /api/patients`) carries email, phone,
  gender, address for every patient (A-03 shrinks the row; not this ticket).
- Web: `W/app/components/patients/patients.component.html:137-182` — every field `required`; gender is a select with
  only `male` / `female` (`:157-160`), unlike the free text the API accepts. `W/app/models/patient.model.ts:4-24`
  types them as non-null. `W/app/components/patient-detail/patient-detail.component.html:16` dereferences
  `patient.address.city` without a guard (web journal 2026-11-27). Edit drawer:
  `W/app/components/patient-file/patient-edit/patient-edit.component.html:33-38`.
- No code derives sex or gender from the NAM (`M/Services/HealthNumbers.java` only normalises, validates, masks).

**Delivered by phase 1B (spec §11.3 "Changes to existing endpoints", P1B-BE-A, P1B-FE-C) — verify, do not redo:**
- `PatientDTO`: only `firstName`/`lastName` `@NotBlank` (and not NAM-shaped); `email` keeps `@Email @Size(255)`;
  `phone`, `gender` keep `@Size`; `address` optional; `Address.city/state/zip` lose `@NotBlank`; blank strings
  stored as null; applies to `register` and `PUT /api/patients/{id}`.
- `register` accepts first + last name only (`missingAddressIsAccepted`); a patient without e-mail yields
  `NO_RECIPIENT` for e-mail.
- Web: the patient file renders a patient with only first and last name; a patient can be created with first and
  last name only; `Patient.email/phone/gender/address` nullable.

**Not delivered by 1B (this ticket):** the clinic switch to hide gender and address, the server-side refusal to
collect them when hidden, null-ing them in outputs when hidden, the gender value list, and the "never derive from
the NAM" test.

## Change
1. Migration `V{next}__collection_settings.sql` (next free V-number at build time):
   ```sql
   ALTER TABLE clinic_settings ADD COLUMN collect_gender BOOLEAN DEFAULT FALSE NOT NULL;
   ALTER TABLE clinic_settings ADD COLUMN collect_address BOOLEAN DEFAULT FALSE NOT NULL;
   ```
   Default **false** (art. 104: most protective). `LocalDataSeeder` sets both true so the demo keeps its data.
   `IntegrationTest.resetNotificationSettings` resets both to false.
2. `ClinicSettings` gains `collectGender`, `collectAddress`; `ClinicSettingsRequest` / `ClinicSettingsDTO` gain
   `Boolean collectGender`, `Boolean collectAddress` (appended, nullable in the request = unchanged);
   `ClinicSettingsService` records them in `changed` (audit `CLINIC_SETTINGS_UPDATED` detail names the fields).
   No new endpoint: `PUT /api/settings/clinic` (`SETTINGS_MANAGE`) already exists; `GET /api/settings/clinic`
   (`SETTINGS_READ`, all roles) exposes them so every form can adapt.
3. `PatientService.register` / `update` (and 1B quick create): when `collectGender` is false a non-blank `gender` →
   `400 VALIDATION_FAILED` field `gender` message `is not collected by this clinic`; same for any non-blank address
   part (field `address`). Null/blank are accepted. On `update`, when the switch is off the stored value is **kept
   untouched** (no silent erase; see open questions) and not compared.
4. Outputs when the switch is off: `PatientDTO.gender` / `address` and `PatientSummaryDTO.gender` / `address` are
   returned as null (mapper post-step in `PatientService`), so staff screens never show them.
5. Gender values when collected: keep free text server-side (`@Size(max = 255)`), but the web offers an empty choice
   « — » plus « Femme », « Homme », « X », « Préfère ne pas répondre » (values `female`, `male`, `x`,
   `undisclosed`), the stored `male`/`female` values stay valid. Remove the dead `PatientDTO.convertGender`.
6. Web:
   - `patients.component.html` (new patient) and `patient-edit.component.html`: e-mail, phone not `required`
     (labels « Courriel (facultatif) » / "E-mail (optional)", « Téléphone (facultatif) » / "Phone (optional)" if 1B
     has not added them); gender and the three address fields rendered only when `collectGender` / `collectAddress`
     from `Settings.service` `clinic()`; never `required`.
   - Settings › Clinique (`W/app/components/settings/settings.component.html:17-36`): two switches.
   - `patient-detail.component.html:16, :137`: show gender/address segments only when present.
   - Strings (`W/app/i18n/dict/pages.*.ts`, `core.*.ts` for the form labels):
     - `settings.clinic.collectGender`: « Recueillir le genre » / "Collect gender"
     - `settings.clinic.collectAddress`: « Recueillir l'adresse » / "Collect address"
     - `settings.clinic.collectHelp`: « Activez seulement si la personne responsable a documenté pourquoi la clinique en a besoin. » / "Turn on only if the privacy officer has documented why the clinic needs it."
     - `patients.form.genderNone`: « — » / "—"; `patients.form.genderX`: « X » / "X"; `patients.form.genderUndisclosed`: « Préfère ne pas répondre » / "Prefers not to say"
     - `patients.form.female`, `patients.form.male` (existing)
     - API error `gender|is not collected by this clinic` → `error.field.notCollected`: « Ce renseignement n'est pas recueilli par la clinique. » / "The clinic does not collect this information."

## Acceptance tests
1. JUnit `PatientFieldsTests`: with both switches off, `POST /api/patients/register` with first + last name → 201;
   with `"gender":"female"` → 400 field `gender` message `is not collected by this clinic`; with
   `"address":{"city":"Laval"}` → 400 field `address`; with `"address":null` and `"gender":""` → 201 and the row has
   null gender/city/state/zip.
2. JUnit: switches on → gender and address accepted and returned; switch gender off afterwards → `GET
   /api/patients/{id}` and `GET /api/patients` return `gender: null` while the column still holds the value (JDBC);
   `PUT` without gender keeps the stored value.
3. JUnit: `PUT /api/settings/clinic` with `collectGender: true` as ADMIN → 200 and audit detail contains
   `collectGender`; as NURSE → 403 (existing matrix row).
4. JUnit: e-mail and phone optional: register without both → 201; `"email":"not-an-email"` → 400 (1B test still
   green).
5. JUnit `HealthNumberNeverDerivesGenderTests`: set a NAM with month +50 on a patient with gender null → every patient
   response still has `gender: null`; `git grep` of `M/` for `substring(6, 8)`/`+ 50`/`- 50` outside
   `HealthNumbers.isValid`/`consistentWithBirthDate`/`birthDates` finds nothing (assert in a test reading sources,
   or a CI grep).
6. `MigrationTests` version list; columns default false.
7. Karma: new-patient form with `collectGender:false, collectAddress:false` shows no gender/address fields and
   submits `{firstName, lastName}` only; with both true shows them unrequired; the settings switches send the PUT;
   patient detail renders a patient without address (1B test) and without gender.
8. `npm run i18n:check` 0; FR typography (« : » with NBSP where used).

## Files likely touched
- `R/db/migration/common/V{next}__collection_settings.sql`, `M/Models/ClinicSettings.java`,
  `M/Models/Dto/ClinicSettingsRequest.java`, `ClinicSettingsDTO.java`, `M/Services/ClinicSettingsService.java`,
  `M/Services/PatientService.java`, `M/Models/PatientDTO.java`, `M/Models/Dto/PatientSummaryDTO.java`,
  `M/config/LocalDataSeeder.java`
- `T/support/IntegrationTest.java`, `T/migration/MigrationTests.java`, new `T/controller/PatientFieldsTests.java`,
  `T/PatientControllerTests.java`
- `W/app/components/patients/*`, `W/app/components/patient-file/patient-edit/*`, `W/app/components/patient-detail/*`,
  `W/app/components/settings/settings.component.*`, `W/app/models/patient.model.ts`, `W/app/models/settings*.ts`,
  `W/app/i18n/dict/*`, `W/app/i18n/api-errors.ts`
- **1B overlap: yes** — `PatientService`, `PatientDTO`, `Address` (P1B-BE-A), `IntegrationTest`, `MigrationTests`
  (P1B-BE-0), `LocalDataSeeder` (P1B-BE-D), `patients/**`, `patient-edit/**`, `patient-detail/**` (P1B-FE-C),
  models and `api-errors.ts` (P1B-FE-0). Build strictly after 1B.
- Web journal (1B FE-C, working tree, not yet at HEAD): the add-patient form moved to the standalone, lazily created
  `W/app/components/patients/add-patient-drawer/*` because the Patients page is in the initial bundle (644.66 kB of
  650 kB after 1B) — put the new-patient changes there, not in `patients.component.html`, and read the build
  warning text after the change.

## Out of scope / open questions
- [PO] Purpose of gender and address for this clinic (§4.3 row A-17); build default: not collected.
- [PO] What to do with gender/address values collected before the switch was turned off: build default keeps them
  (hidden); an explicit "erase collected values" admin action can follow once the PO decides (it is a destruction
  under art. 111 and should be logged).
- [PO] Whether "gender" should rather be "sex at birth" for a clinical purpose; values above are a placeholder list.
- Shrinking the patients list row (`PatientSummaryDTO`) is A-03.

## Wave-2 contract delivered (w2-contract, 2026-11-27)
- DONE: V9 columns `clinic_settings.collect_gender|collect_address` (default false), `ClinicSettings` fields, `ClinicSettingsDTO` (+`collectGender`, `collectAddress`, filled by `toDto`), `ClinicSettingsRequest` (+nullable `Boolean collectGender|collectAddress`, **not yet persisted**), `IntegrationTest.resetNotificationSettings` resets both; web models (`ClinicSettings.collectGender|collectAddress`), fixture `CLINIC`, keys (`settings.clinic.collect*`, `patients.form.genderNone|genderX|genderUndisclosed|emailOptional|phoneOptional`, `error.field.notCollected`) and the `FIELD_MESSAGE_KEYS` rows for `gender|` and `address|is not collected by this clinic`.
- LEFT: everything behaviour (service apply/audit, 400 on a non-collected value, null in outputs, seeder sets both true, forms, settings switches, tests).

## Implemented (w2-fields, 2026-11-27)
- `PatientService` reads `collect_gender` / `collect_address` (repository, defaults false when the row is missing); register and update refuse a non-blank gender or address with 400 `gender|address` = `is not collected by this clinic`; update neither compares nor writes a non-collected field (stored value kept, no audit entry); every output (`getPatientById`, `getPatientSummaries`, register and update answers) nulls the field. `PatientDTO.convertGender` removed. `ClinicSettingsService.update` persists the two switches (null = unchanged) and names them in the `CLINIC_SETTINGS_UPDATED` detail. `LocalDataSeeder` turns both on.
- Tests: `PatientFieldsTests` (4), `HealthNumberNeverDerivesGenderTests` (2, includes the source scan), `MigrationTests` (V9 defaults, existing). Karma: add-patient drawer, edit drawer, detail, settings specs.
- Deviations: the ticket's V{next} migration is the contract's V9 (no new migration). Existing tests that registered patients with gender/address (`IntegrationTest.newPatient`, `DeskTestBase`, 8 test classes) now omit them, because the default is off; `PatientControllerTests` switches both on in `@BeforeEach`. The web gender list is `« — », female, male, x, undisclosed` (value `x`, `undisclosed`). Patient detail hides the gender/address rows when null (instead of « — »). The settings switches sit in a fieldset under the clinic form (`#c-collect-gender`, `#c-collect-address`).

## Review fixes (lead, 2026-11-27)

- Web patient-edit: a field the form does not show (gender/address not collected, or clinic settings failed to load / changed since the tab read them) is sent back exactly as the server returned it, so a save can never erase a stored value nobody saw (spec « when the clinic settings cannot be read »). Server unchanged (null still means clear when collection is on; a partial-update contract would be a separate ticket).
- Dashboard « Appeler » on a missed check-in is shown only when the patient has a phone (no more `tel:undefined`).
