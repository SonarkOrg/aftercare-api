# PRIV-A-01 — Remove the stored NAM mask and show « NAM au dossier »

| Field | Value |
|---|---|
| Source | EFVP action A-01 (`docs/compliance/README.md`, `efvp-produit.md` §10, §4.2, D4); risk R-01 |
| Severity / gate | Critical / Prod |
| Status | implemented and lead-verified 2026-11-27 (review fixes applied, full gate green), awaiting commit |
| Type | code |
| Size | M (1-2 days, both repos) |
| Depends on | Phase 1B merged (spec §11, V8: shortened mask, blind index, desk card endpoints). No owner decision needed: the EFVP and the README rule "No plaintext NAM mask anywhere" already decide it (P2 recommendation). |
| Batch | B1 |

## Why
LRSSS art. 13 and r.2 security duties (art. 160 par. 2 / par. 7 offences). A NAM is 3 letters of the birth surname +
1 letter of the given name + the birth date (+50 on the month for female) + 2 opaque characters
(`docs/research/health-card-and-patient-access.md`, tier A). With name, birth date and sex stored in clear, the
current mask `TREM •••• ••12` rebuilds the whole NAM; the 1B mask `•••• •••• ••12` keeps exactly the two characters
that are missing. Any `CLINICAL_READ` user, a database reader or a backup reader therefore gets every NAM without the
key and without the audited reveal. Only a removed (or encrypted) mask closes R-01.

## Current state (verified in code)
At HEAD `02d00e9` (api) / `07ec865` (web):
- `M/Services/HealthNumbers.java:34-37` `mask()` returns `first 4 letters + " •••• ••" + last 2`.
- `M/Models/Patient.java:45-47` `healthNumberMasked` (`VARCHAR(20)`, `R/db/migration/postgresql/V1__baseline.sql:342`,
  same in `R/db/migration/h2/V1__baseline.sql:342`), plaintext, next to plaintext `date_of_birth`, `gender`,
  `first_name`, `last_name` (`V1__baseline.sql:339-353`).
- Written by `M/Services/PatientFileService.java:91` (`setHealthNumber`), cleared at `:105`, and by the seeder
  `M/config/LocalDataSeeder.java:232` and `:267`.
- Returned by `PatientFileService.medical` `:78` → `PatientMedicalDTO` (`M/Models/Dto/PatientMedicalDTO.java:8`, third
  component) on `GET /api/patients/{id}/medical` (`M/controller/PatientFileController.java:42-47`); by
  `PUT /api/patients/{id}/health-number` → `HealthNumberMaskedDTO` (`PatientFileService.java:95`,
  `PatientFileController.java:51-55`); and inside the audited reveal `HealthNumberRevealDTO`
  (`PatientFileService.java:126`, `M/Models/Dto/HealthNumberRevealDTO.java:7`).
- `M/Mappers/PatientMapper.java:19` ignores `healthNumberMasked` (MapStruct will fail to compile once the property is
  gone).
- Web: `W/app/models/medical.model.ts:21` (`healthNumberMasked: string | null`), `:36` (`HealthNumberMasked`), `:38`;
  `W/app/components/patient-file/patient-medical/patient-medical.component.html:25-26` shows the mask;
  `patient-medical.component.ts:233` and `:250` patch it after save/remove; the reveal view already formats the clear
  number itself (`revealedText`, `:210-212`, `formatRamq`), so the web never needs the mask from the reveal.
- Tests that pin the mask: `T/Services/HealthNumbersTests.java`, `T/controller/PatientFileControllerTests.java`,
  `T/Services/DeskPatientsTests.java`, `T/controller/ArrivalRedactionTests.java`, `T/config/LocalProfileTests.java`;
  web `W/app/Services/PatientFile.service.spec.ts`, `patient-medical.component.spec.ts`, `W/app/testing/fixtures.ts:210`.
- Phase 1B (spec §11.1) adds V8 `UPDATE patients SET health_number_masked = '•••• •••• ••' || RIGHT(...)`, changes
  `HealthNumbers.mask` to the short form, writes the mask on desk attach / quick create / infant replacement
  (§11.3), keeps it in `PatientMedicalDTO` (§11.3 "Changes to existing endpoints"), and adds the keyed blind index
  `patients.health_number_hash` (§3.1.5) plus `card.onFile` on desk DTOs.

## Change
Backend (after 1B is merged; never edit V8):
1. Migration `R/db/migration/common/V{next}__drop_health_number_mask.sql` (next free V-number at build time; V7
   exists, 1B adds V8, 1C plans V9):
   ```sql
   UPDATE patients SET health_number_masked = NULL;
   ALTER TABLE patients DROP COLUMN health_number_masked;
   ```
   The `UPDATE` first, so the plaintext does not survive in a column that some other migration might revive.
   `MigrationTests`: extend the version list; replace the 1B case "V7 mask reads `•••• •••• ••12` after V8" by "after
   the latest migration `patients` has no `health_number_masked` column" (query `INFORMATION_SCHEMA.COLUMNS`, works on
   H2 and Postgres).
2. Remove `Patient.healthNumberMasked` and its comment; remove the `@Mapping(target = "healthNumberMasked")` line in
   `PatientMapper`; remove every `setHealthNumberMasked` call (PatientFileService, LocalDataSeeder, and the 1B writers
   in `HealthCardService` / `PatientDeskService` / `PatientService` quick create).
3. `PatientMedicalDTO`: replace the third component `String healthNumberMasked` by `boolean healthNumberOnFile`
   (`= p.getHealthNumberEnc() != null`). The 1B components appended after it (`cardExpiry`, `cardStatus`,
   `cardSeenAt`) stay as they are.
4. `PUT /api/patients/{id}/health-number` returns `HealthNumberStatusDTO(boolean healthNumberOnFile)` (rename
   `HealthNumberMaskedDTO`, delete the old record). Same status code (200).
5. `HealthNumbers.mask(normalized)` stays only for the reveal response: `HealthNumberRevealDTO.healthNumberMasked` is
   computed from the decrypted value at reveal time (`HealthNumbers.mask(plain)`) and never stored. Simpler and
   recommended: drop `healthNumberMasked` from `HealthNumberRevealDTO` too (the web does not read it) — then
   `HealthNumbers.mask` is deleted. Pick the deletion unless a caller is found at build time.
6. Blind index (1B) is unaffected: `health_number_hash` is a keyed HMAC (`PhiCrypto.blindIndex`), never returned,
   never logged; keep it. `CardDTO.onFile` (1B) already derives from `health_number_enc` — verify, do not derive it
   from the mask.
7. The 1B backfill (`HealthNumberIndexBackfill`) must not read or write the mask: check after removal (compile
   errors will show it).

Frontend:
- `medical.model.ts`: `healthNumberMasked` → `healthNumberOnFile: boolean`; `HealthNumberMasked` →
  `HealthNumberStatus { healthNumberOnFile: boolean }`; drop `healthNumberMasked` from `HealthNumberReveal` if step 5
  deletes it.
- `patient-medical.component.html:25-26`: `*ngIf="medical.healthNumberOnFile; else noHn"` and, while not revealed,
  `<span class="ramq-value">{{ 'pf.medical.hnOnFile' | t }}</span>` (not `mono`). Save/remove emit
  `healthNumberOnFile: true/false`.
- New keys in `W/app/i18n/dict/patient-file.fr.ts` / `.en.ts`:
  - `pf.medical.hnOnFile`: « NAM au dossier » / "Health number on file"
- `fixtures.ts:210`: `healthNumberOnFile: true`.

Ops (one line in `aftercare-api/README.md`, migration list): after the migration on Postgres run
`VACUUM FULL patients;` (outside Flyway; `DROP COLUMN` and `UPDATE` leave old tuple data in the table files until
rewritten), and note that existing backups and WAL archives still hold masks until they rotate out (A-08).

Docs: EFVP `efvp-produit.md` D4, §4.2 last table row and R-01 move to "done" per §12 change control (lead).

## Acceptance tests
1. JUnit `MigrationTests`: the version list ends with the new version; `patients` has no `health_number_masked`
   column after migration (H2).
2. JUnit `T/security/NamLeakTests` (new): seed a patient with `uniqueNam()` via `PUT …/health-number`; as ADMIN,
   PHYSICIAN, NURSE and RECEPTION call every GET of the patient (`/api/patients`, `/{id}`, `/medical`, `/timeline`,
   `/audit`, `/appointments`, `/api/appointments/arrivals`, the 1B desk search/quick/health-card responses) and the
   `PUT …/health-number` response; assert the raw JSON contains neither the NAM, nor its last two characters next to
   `•`, nor the 4 letters next to `•`, nor the string `healthNumberMasked`. Only `POST …/health-number/reveal`
   contains the NAM.
3. JUnit: `GET …/medical` returns `healthNumberOnFile: true` after `PUT`, `false` after `DELETE` and for a patient
   who never had one.
4. JUnit: `PUT …/health-number` response body is exactly `{"healthNumberOnFile":true}`.
5. JUnit `LocalProfileTests`: seeded Marie and Jean have `health_number_enc` non-null, `health_number_hash`
   non-null, and the reveal still returns `TREM68541212` / `GAGJ59110312`.
6. psql (integration gate): `SELECT column_name FROM information_schema.columns WHERE table_name='patients' AND
   column_name LIKE '%mask%'` returns 0 rows.
7. Karma `patient-medical.component.spec.ts`: with `healthNumberOnFile: true` the card shows « NAM au dossier » and
   no `•`; with `false` it shows « Aucun au dossier »; reveal still shows `TREM 6854 1212` and hides after 30 s.
8. Negative: `grep -rn "healthNumberMasked\|setHealthNumberMasked" aftercare-api/src fe-aftercare-web/src` returns
   nothing (CI step or test-time assertion).
9. `npm run i18n:check` 0 findings; `npm run build` budget warning text unchanged or smaller.

## Files likely touched
- `R/db/migration/common/V{next}__drop_health_number_mask.sql` (new)
- `M/Models/Patient.java`, `M/Mappers/PatientMapper.java`, `M/Services/HealthNumbers.java`,
  `M/Services/PatientFileService.java`, `M/controller/PatientFileController.java`,
  `M/Models/Dto/PatientMedicalDTO.java`, `M/Models/Dto/HealthNumberMaskedDTO.java` (→ `HealthNumberStatusDTO`),
  `M/Models/Dto/HealthNumberRevealDTO.java`, `M/config/LocalDataSeeder.java`, 1B's `M/Services/HealthCardService.java`,
  `PatientDeskService.java`, `PatientService.java`
- `T/migration/MigrationTests.java`, `T/Services/HealthNumbersTests.java`, `T/controller/PatientFileControllerTests.java`,
  `T/Services/DeskPatientsTests.java`, `T/controller/ArrivalRedactionTests.java`, `T/config/LocalProfileTests.java`,
  new `T/security/NamLeakTests.java`
- `W/app/models/medical.model.ts`, `W/app/components/patient-file/patient-medical/*`,
  `W/app/Services/PatientFile.service.ts` (+ spec), `W/app/i18n/dict/patient-file.*.ts`, `W/app/testing/fixtures.ts`
- **1B overlap: yes.** Every file above except the migration is owned by a 1B package (P1B-BE-0: `Patient.java`,
  `PatientMapper.java`, `HealthNumbers.java`, `MigrationTests`, `HealthNumbersTests`; P1B-BE-A:
  `PatientFileService.java`, `PatientMedicalDTO.java`, `UserController`, the desk services; P1B-BE-D:
  `LocalDataSeeder.java`; P1B-FE-0: models and `fixtures.ts`; P1B-FE-C: `patient-medical/**`,
  `patient-file.*.ts`). Start only after 1B is merged.

## Out of scope / open questions
- Not the blind index (keep), not the reveal flow, not A-40 desk checks.
- Spec §3.1.6 says phase 2 "shows the patient their own masked NAM at VERIFIED level": after this ticket there is no
  stored mask; phase 2 must either show « NAM au dossier » or compute a mask from the decrypted value in an audited
  portal read. Spec revision needed (lead).
- Spec §11.5 / P1B-FE-C acceptance "the Medical tab shows … the new mask" becomes « NAM au dossier »; §11.8 gate
  "`psql` shows no `health_number_masked` value with four letters" becomes "no such column".
- [PO] P1 (is the NAM needed in this product at all) is unchanged by this ticket; if P1 is "no", a follow-up
  migration clears `health_number_enc` and `health_number_hash` too.

## Wave-2 contract delivered (w2-contract, 2026-11-27)
- DONE in the contract pass (V9 `V9__wave2_privacy_contract.sql`: `UPDATE … SET health_number_masked = NULL` then `DROP COLUMN`; backend steps 1-7: entity field, mapper line, seeder, `HealthCardService`, `HealthNumbers.mask` deleted, `PatientMedicalDTO.healthNumberOnFile`, `HealthNumberStatusDTO`, reveal DTO without a mask; web model, service, component, fixture, key `pf.medical.hnOnFile`; every existing test that pinned the mask was rewritten). Verified `grep healthNumberMasked` in `src` only finds the two redaction tests that list it as a FORBIDDEN member name.
- LEFT for the A-01 package: `T/security/NamLeakTests` (acceptance 2), `LocalProfileTests` hash/reveal checks (5, partly there), the psql gate (6), the web acceptance 7 (Karma already checks « Health number on file » and no `•`; add « Aucun au dossier » for `false`), the EFVP change-control edit, the VACUUM FULL note in README is already written.

## Wave-2 package w2-nam result (2026-11-27)
- Added `T/security/NamLeakTests` (acceptance 2, 3, 4: every GET of the patient, search, health-card and PUT health-number for the four roles; only the reveal carries the NAM; `healthNumberOnFile` true/false/false-after-delete; PUT body exactly `{"healthNumberOnFile":true}`), and in `LocalProfileTests` the seeded Marie and Jean checks (enc and hash non-null, enc decrypts to `TREM68541212` / `GAGJ59110312`) (acceptance 5).
- psql gate (6) run on a throwaway Postgres database with V1 postgresql + V2..V9: 0 `%mask%` columns on `patients`.
- EFVP `efvp-produit.md`: D4 row, action A-01 row and a version-history line updated (R-01 score left for the privacy officer until `VACUUM FULL` and backup rotation are done in an environment).
- Ops note (VACUUM FULL, backup/WAL rotation) was already in the API README.

## Review fixes (lead, 2026-11-27)

- Reveal reason: `POST …/health-number/reveal` refuses a reason that holds a structurally valid number (400 `reason` « must not contain a health number », no audit row), because the reason is stored in the `HEALTH_NUMBER_REVEALED` detail and shown on /privacy. Helper `HealthNumbers.containsValidHealthNumber` (raw text, every overlapping NAM-shaped candidate, `isValid` after stripping separators). Test `NamLeakTests.aRevealReasonHoldingANumberIs400AndWritesNoAuditRow`.
