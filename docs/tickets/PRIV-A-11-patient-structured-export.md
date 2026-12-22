# PRIV-A-11 — Structured patient export (FHIR R4 Bundle + PDF)

| Field | Value |
|---|---|
| Source | EFVP action A-11 (`docs/compliance/README.md`, `efvp-produit.md` §5.4, §10); non-compliance R-46 |
| Severity / gate | Critical / Prod |
| Status | built 2026-12-22 (commit shas in docs/tickets/README.md) |
| Type | code |
| Size | L (> 2 days: FHIR mapper, PDF, endpoint, UI) |
| Depends on | Phase 1B merged (card columns, nullable questionnaire on walk-ins). A-25 (art. 265 register) for exports sent outside the clinic — this ticket ships with that destination disabled until A-25 lands. A-01 (no mask) so the export never carries a mask. |
| Batch | B2 |

## Why
LRSSS art. 106 al. 2 requires that the product can give the person's information in a structured, commonly used
technological format; art. 17/32-35 give the person access within 30 days. Today staff can only download documents
one by one, so a clinic using the product cannot answer a portability request (non-compliance R-46). The same mapper
is the basis of the clinic exit export (A-12) and of the phase-2 portal download.

## Current state (verified in code)
At HEAD `02d00e9`:
- No export endpoint and no FHIR serializer exists. `git grep -i fhir` hits only questionnaire storage
  (`M/Models/QuestionnaireDefinition.java:52` `fhirJson`) and the QuestionnaireResponse shape of answers built by
  `M/Questionnaires/ResponseBuilder.java:17-40` (`check_ins.response_json`, `appointment_intakes.response_json` are
  already FHIR `QuestionnaireResponse` bodies).
- No PDF library in `aftercare-api/pom.xml` (dependencies lines 25-92: web, security, mail, JPA, mapstruct,
  springdoc, validation, flyway, h2, postgres).
- Document download headers to copy: `M/controller/DocumentController.java:46-57` (`attachment`, `nosniff`,
  `no-store`, `CSP sandbox`).
- Patient data sources: `PatientService` (demographics), `PatientFileService.medical` (`:60-79`, four lists),
  `NoteService`, `DocumentService`, `MessageService`, `FollowUpService`, `CheckInService`, `AppointmentService`,
  `AlertService`, `PatientContactService` (emergency contacts, care team).
- `CLINICAL_READ` = ADMIN, PHYSICIAN, NURSE (`M/config/security/RolePermissions.java:21-25`).

## Change
### Endpoint
`POST /api/patients/{id}/export` (`CLINICAL_READ`), body:
```jsonc
{ "format": "FHIR" | "PDF",
  "destination": "INTERNAL" | "PATIENT" | "THIRD_PARTY",   // THIRD_PARTY → 409 REGISTER_REQUIRED until A-25
  "includeDocuments": false,                                 // true: document bytes inline (FHIR) / listed (PDF)
  "includeHealthNumber": false }                             // true needs HEALTH_NUMBER_REVEAL, else 403
```
- Streams the result (`StreamingResponseBody`), never stored on disk or in the database. Headers: `Content-Type:
  application/fhir+json` or `application/pdf`; `Content-Disposition: attachment; filename="dossier-{id}-{yyyyMMdd}.json|pdf"`;
  `Cache-Control: no-store`; `X-Content-Type-Options: nosniff`; `Content-Security-Policy: default-src 'none'; sandbox`.
- Reads in one read-only transaction; audit **after** commit (`recordAccess(actor, PATIENT_EXPORTED, id, PATIENT, id,
  "format=FHIR; destination=PATIENT; documents=false; nam=false")` — closed values only, no free text). When
  `includeHealthNumber` is true also write `HEALTH_NUMBER_REVEALED` with detail `reason=export`.
- Limit: 10 exports per staff member per hour (in-memory `TokenBucket`, `429 RATE_LIMITED` with `Retry-After` from
  the controller; journal: `ApiException` carries no headers).
- Validation errors: unknown `format`/`destination` → 400 with the field name; `{}` → 400 field `format`.

### FHIR R4 `Bundle` (`type: "collection"`, `timestamp` now), built by `M/Services/export/FhirExportMapper.java`
with Jackson `ObjectNode`s (no HAPI dependency; same approach as `ResponseBuilder`):

| Source | Resource |
|---|---|
| patient + emergency contacts | `Patient` (name, birthDate, telecom, address when present, `contact[]` for emergency contacts, `communication.language` from `preferredLanguage`); `gender` only when the stored value maps to `male`/`female`/`other` (else omitted, never derived from the NAM); `identifier` with the NAM only when `includeHealthNumber` (system to confirm at build time — Infoway naming system for Quebec health card numbers [unverified]) |
| allergies, medications, procedures, diagnoses (active only; soft-deleted excluded) | `AllergyIntolerance`, `MedicationStatement`, `Procedure`, `Condition` (ICD-10 code with `http://hl7.org/fhir/sid/icd-10`) |
| follow-ups | `EpisodeOfCare` |
| check-ins, intakes | the stored `QuestionnaireResponse` JSON, with `subject`, `authored`, `questionnaire` canonical |
| alerts | `Flag` (status, severity as code text, period) |
| appointments | `Appointment` (type, specialty, start, duration, status; arrival time as an extension-free `participant` note is NOT added) |
| notes (not deleted) | `DocumentReference` category `clinical-note`, `content.attachment` `text/plain` base64 |
| documents (not deleted) | `DocumentReference` with title, category, `contentType`, `hash` (sha-1 is FHIR's field: put the stored SHA-256 in an extension-free `description` "sha256=…" instead), and `attachment.data` only when `includeDocuments` |
| messages | `Communication` (sender PATIENT/CLINIC, sent, payload text); staff names replaced by « Équipe de soins » (same rule as A-22) |
| care team | `CareTeam` with participant display names and roles |

Excluded on purpose: audit rows, outbox rows, link codes/hashes, 1B blind index and probe hashes, duplicate flags,
timeline copies (`patient_activity`), the mask.

### PDF (`M/Services/export/PdfExportRenderer.java`, Apache PDFBox 3.0.x, Apache-2.0; add to `pom.xml`)
- Same content as the Bundle in readable sections, in the patient's preferred language (fallback clinic default),
  clinic name and date on each page, page numbers, « Document confidentiel ».
- Standard 14 fonts with WinAnsi encoding: replace U+202F/U+2009 by U+00A0 and strip characters outside WinAnsi
  (test with « œ », « ç », « É », « « » »); no images; documents listed by title/date/type (bytes not embedded).

### Web
Patient file header (`W/app/components/patient-detail/*`), `*appCan="'CLINICAL_READ'"`: « Exporter le dossier… »
→ small panel: format (FHIR / PDF), destination (« Usage interne », « Remis à la personne »; « Transmis à un tiers »
shown disabled with `export.thirdPartyLater`), « Inclure les documents » checkbox, « Inclure le NAM » checkbox (only
with `HEALTH_NUMBER_REVEAL`). Download via `HttpClient` `responseType: 'blob'` and an object URL revoked after click.
Strings (`W/app/i18n/dict/patient-file.*.ts`):
- `pd.export.action`: « Exporter le dossier… » / "Export file…"
- `pd.export.title`: « Exporter le dossier du patient » / "Export the patient's file"
- `pd.export.fhir`: « Format structuré (FHIR, JSON) » / "Structured format (FHIR, JSON)"
- `pd.export.pdf`: « PDF lisible » / "Readable PDF"
- `pd.export.destination`: « Destination » / "Destination"
- `pd.export.internal`: « Usage interne » / "Internal use"
- `pd.export.patient`: « Remis à la personne » / "Given to the person"
- `pd.export.thirdParty`: « Transmis à un tiers » / "Sent to a third party"
- `export.thirdPartyLater`: « Disponible quand le registre des communications sera en place. » / "Available once the communications register is in place."
- `pd.export.documents`: « Inclure les documents » / "Include documents"
- `pd.export.nam`: « Inclure le NAM » / "Include the health number"
- `pd.export.download`: « Télécharger » / "Download"
- `pd.export.limit`: « Limite d'exports atteinte. Réessayez dans {minutes} min. » / "Export limit reached. Try again in {minutes} min."

### AccessPolicy
| Method | Pattern | Permission | Matrix | Insert | `{}` on `999999` |
|---|---|---|---|---|---|
| POST | `/api/patients/*/export` | `CLINICAL_READ` | `CLINICAL` | after `GET /api/patients/*/medical` (`AccessPolicy.java:42`, `AccessMatrix.java:44`) | 400 |

Migration `V{next}__patient_export.sql` (next free V-number at build time): re-create `audit_events_action_check`
with all current values + `PATIENT_EXPORTED`. No table.

## Acceptance tests
1. JUnit `PatientExportTests`: a patient with one item of each kind (unique « Zzz-Test » name, `uniqueNam()`) →
   FHIR response `resourceType: Bundle`, `type: collection`; one entry per source row; every `reference` resolves to
   an entry `fullUrl` in the Bundle; soft-deleted note and allergy absent.
2. JUnit: the Bundle validates against the FHIR R4 JSON schema (`fhir.schema.json` from hl7.org, vendored under
   `src/test/resources/fhir/` with its version noted) using a JSON-schema validator test dependency.
3. JUnit: raw JSON never contains the link code, `codeHash`, `health_number_hash`, `probe_hash`, a mask, a staff
   name of a message author, or the NAM (with `includeHealthNumber=false`); with `true` as PHYSICIAN it contains the
   NAM once and two audit rows exist; as a role without `HEALTH_NUMBER_REVEAL` → 403 (service test with mocked
   context; no such clinical role exists today).
4. JUnit: PDF response starts with `%PDF-`, PDFBox text extraction contains the patient's name, « Allergies » and a
   French note with « œ » and « « » », and no `?` replacement glyph.
5. JUnit negatives: RECEPTION 403; `THIRD_PARTY` → 409 `REGISTER_REQUIRED`; `format: "XML"` → 400 field `format`;
   unknown patient 404; 11th export in an hour → 429 with `Retry-After`.
6. JUnit: response headers `Cache-Control: no-store`, `nosniff`, `attachment`; nothing written to `document_blobs`
   or any table except one `audit_events` row (count tables before/after).
7. JUnit `ConnectionPoolTests`-style: export with a pool of one connection succeeds (audit after the read
   transaction).
8. `AccessMatrixTests` row; `MigrationTests` covers `PATIENT_EXPORTED`.
9. Karma: the panel sends the body chosen, triggers one download, hides the NAM checkbox without
   `HEALTH_NUMBER_REVEAL`, hidden entirely for RECEPTION.

## Files likely touched
- `aftercare-api/pom.xml` (PDFBox; test: a JSON-schema validator)
- new `M/Services/export/FhirExportMapper.java`, `PdfExportRenderer.java`, `PatientExportService.java`,
  `M/controller/PatientExportController.java`, `M/Models/Dto/PatientExportRequest.java`
- `M/config/security/AccessPolicy.java`, `M/Enums/AuditAction.java`, `R/db/migration/common/V{next}__patient_export.sql`
- `T/controller/PatientExportTests.java`, `T/security/AccessMatrix.java`, `T/migration/MigrationTests.java`
- `W/app/components/patient-detail/*`, `W/app/Services/PatientFile.service.ts`, `W/app/i18n/dict/patient-file.*.ts`,
  `W/app/i18n/api-errors.ts`
- **1B overlap: yes** — `AccessPolicy`/`AccessMatrix`/`AuditAction`/`MigrationTests` (P1B-BE-0),
  `patient-detail/**`, `PatientFile.service.ts`, `patient-file.*.ts` (P1B-FE-C), `api-errors.ts` (P1B-FE-0).
  The mapper reads 1B columns (card expiry) only if the PO wants them exported (default: not exported).

## Out of scope / open questions
- [PO] Whether access-log entries for the patient (art. 18) and the art. 265 register entries belong in the export;
  default: not included (the register view is A-25).
- [PO] Whether the export may be sent by e-mail; default: download only, staff hand it over or upload it elsewhere.
- [CL] Whether clinical notes written by a third party are withheld (art. 20); default: all notes included, staff
  remove what must be withheld before handing it over (documented in the annexe procedure).
- The FHIR naming-system URI for Quebec health card numbers must be checked against Infoway's published list at build
  time; until confirmed use `urn:oid:` only if confirmed, else omit the identifier and keep `includeHealthNumber`
  off.
- Clinic-wide export is A-12.

## Decisions and reasons (2026-12-22)
These replace the text above where they differ.

| Decision | Why | Rests on | Alternative | Who may override |
|---|---|---|---|---|
| Third-party export is enabled and carries the art. 265 entry in the same request | A-25 exists; no double entry; the file, the audit row and the register entry commit together | art. 265 | Two separate steps | Lead / privacy officer |
| Third party needs CLINICAL_WRITE | Same rule as adding a register entry by hand | A-25 | CLINICAL_READ | Privacy officer |
| The file is built in memory, then recorded, then sent; 409 over 50 MB of documents | Never a truncated file and never an unrecorded export | engineering | Streaming | Lead |
| A restriction on ANY section refuses the export | The export holds every section | art. 7 | Export without the hidden sections (would look complete when it is not) | Privacy officer |
| Default: PDF, given to the person, no health number | Two clicks for the usual request; the health number is the most sensitive field | necessity, art. 13 | - | Clinic |
| The PDF lists documents without their contents; FHIR can embed them | Documents can be downloaded one by one | ticket | Merge files into the PDF | Lead |
| PDF in the patient's language with the exact question asked and the labels used on screen | A person must be able to read their own file; the first version printed internal codes | art. 106 | - | Lead |
| An empty list reads "Rien de consigné au dossier", never "Aucun" | "Allergies: none" would be a clinical statement nobody made | clinical safety | - | Clinician |
| Health number identifier uses the Infoway URI, which is a DRAFT entry on the Canadian registry | Best published source found | simplifier.net entry, 2017-01-06 | Omit `system` (one line) | Lead |
| Limits per hour are now real for every staff and desk limit | The refill was at least 1 per minute, so 10 per hour allowed about 60 | A-05 | - | Lead |

## Verification (2026-12-22)
- 1828 backend tests, 0 failures, 5 skipped (need a Postgres superuser), in alphabetical and reverse order; official FHIR
  R4 schema test; web 1654 tests; dependency gate pass; V1..V16 on real Postgres 16.
- Live: PDF, FHIR with documents and health number, third party with its register row, RECEPTION has no button and gets
  403, a restricted physician gets the restriction message, the 11th export answers 429 with 359 s, FHIR references all
  resolve, access log shows readable labels. PDF pages read by eye in French.

## Not verified / open
- No other system has imported the FHIR file. PDF/UA (tagged, screen-reader friendly) is not done.
- The "too large" message was tested automatically only.
- PDF labels are a copy of the web labels; nothing checks that the two stay equal.
- [PO] Access log and register entries are not in the export; all undeleted clinical notes are.
