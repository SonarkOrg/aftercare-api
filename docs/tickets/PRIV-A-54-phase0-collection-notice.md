# PRIV-A-54 — Show the clinic's art. 14 collection notice on `/q/` before any answer or message

| Field | Value |
|---|---|
| Source | EFVP action A-54 (`docs/compliance/README.md`, `efvp-produit.md` §5.3, §5.4, §10); non-compliance R-54 |
| Severity / gate | Critical / Prod |
| Status | todo |
| Type | code |
| Size | M-L (about 2 days, both repos) |
| Depends on | Phase 1B merged. **Shares columns with phase 1C** (spec §12 V9: `clinic_settings.privacy_notice_version/_fr/_en`, `patients.notice_version`, `notice_ack_at`, `PUT /api/settings/previsit`): this ticket creates the notice columns and its own settings endpoint first; 1C reuses them (spec revision, lead). [PO] writes the notice text (annexe clinique §6); build default: no text → no link is sent and `/q/` shows "not available yet". |
| Batch | B2 |

## Why
LRSSS art. 14: when information is collected from the person, they must be told who collects it, for what purpose,
how it is used, who has access, how long it is kept, their rights, and that answering is optional. Today a patient
answers daily check-ins, pre-visit questionnaires and writes messages through `/q/{code}` and the product shows
nothing (R-54, a non-compliance); the notice step exists only in the 1C design.

## Current state (verified in code)
At HEAD `02d00e9`:
- Public endpoints: `GET`/`POST /api/public/q/{code}` (`M/controller/PublicQuestionnaireController.java:26,31`),
  `GET`/`POST /api/public/q/{code}/messages`, `POST …/messages/read` (`M/controller/PublicMessageController.java:23,29,34`);
  rate-limited by `PublicRateLimitFilter` (`/api/public/q/` prefix, `:30,76`); uniform 404 for bad codes
  (`AccessLinkService.usableLink`).
- `M/Services/PublicQuestionnaireService.java:43-56` builds `PublicSessionDTO` (`M/Models/Dto/PublicSessionDTO.java:15-16`:
  `kind, submitted, questionnaire, checkIn, appointment`); `:58-67` submit.
- `M/Models/PatientAccessLink.java:29-48` (`kind`, `followUp`, `appointment`, `codeHash`, `createdAt`, `createdBy`,
  `revokedAt`, `codeEnc`) — no notice fields. `M/Models/ClinicSettings.java` has no notice text.
- Links go out through `M/Services/notifications/NotificationService.java:149-168` (`enqueue`: consent, channel,
  recipient, link checks) and are also shown to clinicians with a Copy button (`W/app/shared/access-link/*`).
- Web public page: `W/app/components/patient-questionnaire/patient-questionnaire.component.ts:62-110` loads the
  session then the thread; texts in `patient-questionnaire.i18n.ts` (own records; the `t` pipe is not booted on
  `/q/`, web journal 2026-11-26); messages sub-view `patient-messages/*`.

## Change
1. Migration `V{next}__collection_notice.sql` (next free V-number at build time):
   ```sql
   ALTER TABLE clinic_settings ADD COLUMN privacy_notice_version VARCHAR(20);
   ALTER TABLE clinic_settings ADD COLUMN privacy_notice_fr VARCHAR(4000);
   ALTER TABLE clinic_settings ADD COLUMN privacy_notice_en VARCHAR(4000);
   ALTER TABLE clinic_settings ADD COLUMN privacy_notice_updated_at TIMESTAMP(6) WITH TIME ZONE;
   ALTER TABLE clinic_settings ADD COLUMN privacy_notice_updated_by_sub VARCHAR(255);
   ALTER TABLE clinic_settings ADD COLUMN privacy_notice_updated_by_name VARCHAR(255);
   ALTER TABLE patient_access_links ADD COLUMN notice_version VARCHAR(20);
   ALTER TABLE patient_access_links ADD COLUMN notice_ack_at TIMESTAMP(6) WITH TIME ZONE;
   ALTER TABLE patients ADD COLUMN notice_version VARCHAR(20);
   ALTER TABLE patients ADD COLUMN notice_ack_at TIMESTAMP(6) WITH TIME ZONE;
   ```
   (the `clinic_settings` and `patients` columns use 1C's names and sizes so 1C drops them from V9). Plus
   `audit_events_action_check` (+ `PRIVACY_NOTICE_UPDATED`, `PRIVACY_NOTICE_ACKNOWLEDGED`) re-created with all
   current values. `IntegrationTest.resetNotificationSettings` resets the notice columns to null.
2. **Settings** `GET`/`PUT /api/settings/privacy-notice` (`SETTINGS_READ` / `SETTINGS_MANAGE`):
   `{ "version": "2026-12", "textFr": "…", "textEn": "…", "updatedAt", "updatedByName" }`. Validation: version
   1-20 chars `[A-Za-z0-9._-]`; both texts required when a version is set, plain text, 50-4000 chars; a new text with
   an unchanged version → 400 field `version` message `must change when the text changes`. Audit
   `PRIVACY_NOTICE_UPDATED` detail `version=<v>`. Clearing (all null) is allowed (links then stop, step 5).
3. **Public session** (`PublicSessionDTO`, appended): `notice: { "version", "textFr", "textEn", "acknowledged" }` or
   `null` when the clinic has none; `available: false` when none. `questionnaire` is still returned (showing
   questions collects nothing).
4. **Acknowledge** `POST /api/public/q/{code}/notice` `{ "version": "2026-12" }` → `204`; writes the link's and the
   patient's `notice_version` + `notice_ack_at`, audit `PRIVACY_NOTICE_ACKNOWLEDGED` (actor `patient:link:{linkId}`,
   resource `PATIENT`, detail `version=<v>`). Wrong/old version → 400 field `version` message `is not the current
   notice`. Bad code → the usual uniform 404. Under the existing public rate limits (no new filter work; path is
   below `/api/public/q/`).
5. **Enforcement**:
   - `POST /api/public/q/{code}` (submit), `POST …/messages` (send) → `409 NOTICE_NOT_ACKNOWLEDGED` unless the
     link's `notice_version` equals the current version; when the clinic has no notice → `409 NOTICE_UNAVAILABLE`.
     `GET …/messages` (reading clinic replies) is allowed without acknowledgement (no collection).
   - A changed notice version re-asks at the next submit (per link = per episode of care).
   - `NotificationService.enqueue`: no notice configured → manual `409 NO_PRIVACY_NOTICE` (message `Enter the
     clinic's privacy notice before sending links`), automated skipped. Exempt in `local` only when
     `aftercare.privacy-notice.required=false` (`R/application-local.yml`); startup guard refuses `false` outside
     `local`/`test`.
   - `LocalDataSeeder` writes a placeholder notice `version: "essai-1"` whose text starts with « TEXTE D'ESSAI — à
     remplacer par la personne responsable » so local demos keep working.
6. **Web — public page** (`W/app/components/patient-questionnaire/*`): before the first answer or message, a notice
   card (scrollable, 18 px text, language toggle as today) with « J'ai lu l'avis » primary button and « Je ne
   souhaite pas répondre » secondary (closes the form, shows the refusal text; no request). The questionnaire and the
   message composer are disabled until acknowledged. Texts in `patient-questionnaire.i18n.ts` (FR / EN):
   - `noticeTitle`: « Avant de commencer : vos renseignements » / "Before you start: your information"
   - `noticeAck`: « J'ai lu l'avis » / "I have read the notice"
   - `noticeDecline`: « Je ne souhaite pas répondre » / "I do not want to answer"
   - `noticeOptional`: « Répondre est facultatif. Refuser n'a aucun effet sur vos soins. » / "Answering is optional. Declining has no effect on your care."
   - `noticeDeclined`: « D'accord. Vous pouvez revenir plus tard avec le même lien ou appeler la clinique. » / "All right. You can come back later with the same link or call the clinic."
   - `noticeUnavailable`: « Ce service n'est pas encore offert par la clinique. Communiquez avec elle directement. » / "The clinic does not offer this service yet. Please contact it directly."
   - `noticeChanged`: « L'avis de la clinique a changé. Merci de le relire. » / "The clinic's notice changed. Please read it again."
   (`noticeOptional` is product text shown under the clinic's text; [PO] may override.)
7. **Web — staff**: Settings › Clinique, card « Avis de collecte » (version + two text areas, « Texte à valider par la
   personne responsable de la protection des renseignements »), `W/app/components/settings/*`, strings in
   `pages.*.ts`: `settings.notice.title` « Avis de collecte (art. 14) » / "Collection notice (s. 14)";
   `settings.notice.version` « Version » / "Version"; `settings.notice.fr` « Texte en français » / "French text";
   `settings.notice.en` « Texte en anglais » / "English text"; `settings.notice.help` « Doit présenter les six
   éléments de l'avis (voir l'annexe clinique, section 6). » / "Must cover the six notice elements (see the clinic
   annex, section 6)."; error `NO_PRIVACY_NOTICE` « Saisissez l'avis de collecte de la clinique avant d'envoyer des
   liens (Paramètres › Clinique). » / "Enter the clinic's collection notice before sending links (Settings › Clinic)."

AccessPolicy (staff rows only; the public path needs none — `AccessPolicyCoverageTests.java:37` skips
`/api/public/`), same index in `AccessPolicy.RULES` and `AccessMatrix.ROWS`, after `PUT /api/settings/clinic`
(`AccessPolicy.java:118`, `AccessMatrix.java:111`):

| # | Method | Pattern | Permission | Matrix | `{}` on `999999` |
|---|---|---|---|---|---|
| 1 | GET | `/api/settings/privacy-notice` | `SETTINGS_READ` | `ALL` | 200 |
| 2 | PUT | `/api/settings/privacy-notice` | `SETTINGS_MANAGE` | `ADMIN_ONLY` | 400 (`{}` is refused: clearing needs an explicit `"version": null`) |

## Acceptance tests
1. JUnit `CollectionNoticeTests`: no notice → `GET /api/public/q/{code}` has `notice: null, available: false`;
   submit → 409 `NOTICE_UNAVAILABLE`; manual send-link → 409 `NO_PRIVACY_NOTICE`; automated trigger enqueues nothing.
2. JUnit: notice v1 set → GET shows both texts and `acknowledged: false`; submit before ack → 409
   `NOTICE_NOT_ACKNOWLEDGED` and no check-in row; `POST …/notice {version:"v1"}` → 204, link and patient columns set,
   one audit row with actor `patient:link:{id}`; submit → 200.
3. JUnit: change to v2 → the same link's next submit → 409 `NOTICE_NOT_ACKNOWLEDGED`; ack with `v1` → 400 field
   `version`; ack `v2` → 204.
4. JUnit: public message send follows the same rule; reading the thread works without ack.
5. JUnit: bad code on `POST …/notice` → 404 identical to a bad code on GET (body and headers); per-IP limit applies.
6. JUnit settings: text with version unchanged → 400 field `version`; text of 20 chars → 400; NURSE PUT → 403; GET as
   RECEPTION → 200.
7. JUnit guard: `prod` with `aftercare.privacy-notice.required=false` fails startup; `LocalProfileTests`: seeded
   placeholder present and seeded links still openable after an ack.
8. `AccessMatrixTests` (2 rows), `MigrationTests` (columns, action loop).
9. Karma `patient-questionnaire.component.spec.ts`: notice shown first, inputs disabled until « J'ai lu l'avis »,
   decline sends nothing, 409 `NOTICE_NOT_ACKNOWLEDGED` on submit re-shows the notice with `noticeChanged`; FR and EN.
10. Playwright 390 × 844: notice readable without horizontal scroll, buttons ≥ 44 px.

## Files likely touched
- `R/db/migration/common/V{next}__collection_notice.sql`, `M/Models/ClinicSettings.java`, `M/Models/PatientAccessLink.java`,
  `M/Models/Patient.java`, new `M/Models/Dto/PrivacyNoticeDTO.java`, `PrivacyNoticeRequest.java`,
  `M/Models/Dto/PublicSessionDTO.java`, `M/Services/ClinicSettingsService.java`, `M/controller/SettingsController.java`,
  `M/controller/PublicQuestionnaireController.java`, `M/Services/PublicQuestionnaireService.java`,
  `M/Services/PublicMessageService.java`, `M/Services/notifications/NotificationService.java`,
  `M/config/LocalDataSeeder.java`, `M/Enums/AuditAction.java`, `M/config/security/AccessPolicy.java`, `R/application-local.yml`
- `T/controller/CollectionNoticeTests.java`, `T/controller/PublicQuestionnaireControllerTests.java`,
  `PublicMessageControllerTests.java`, `T/support/IntegrationTest.java`, `T/security/AccessMatrix.java`,
  `T/migration/MigrationTests.java`, `T/config/LocalProfileTests.java`
- `W/app/components/patient-questionnaire/**`, `W/app/Services/PublicQuestionnaire.service.ts`,
  `W/app/components/settings/*`, `W/app/Services/Settings.service.ts`, `W/app/models/*`, `W/app/i18n/dict/pages.*.ts`,
  `W/app/i18n/api-errors.ts`
- **1B overlap: yes** — `Patient.java`, `AccessPolicy`/`AccessMatrix`, `AuditAction`, `MigrationTests`,
  `IntegrationTest` (P1B-BE-0), `LocalDataSeeder`/`LocalProfileTests` (P1B-BE-D), models and `api-errors.ts`
  (P1B-FE-0). **1C overlap: yes** — the same notice columns, `PublicSessionDTO`, `/q/` page and settings card are
  planned in spec §12-14; build this first and revise 1C to reuse it.

## Out of scope / open questions
- [PO] The notice text (six art. 14 elements, per language) and its version; whether alert rules are profiling
  (art. 15) and need an extra paragraph.
- [PO] Whether a code shown to a clinician (Copy button) and handed over in person counts as "sending a link"; build
  default: the copy stays available (A-44 governs who sees it) and the patient still must acknowledge on the page.
- [PO] Whether the acknowledgement must be per link (default) or once per patient per version.
- Paper notice procedure while this is not shipped: annexe clinique §6.1.
