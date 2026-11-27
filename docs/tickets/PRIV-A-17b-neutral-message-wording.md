# PRIV-A-17b — Clinic-selectable neutral wording for patient messages

| Field | Value |
|---|---|
| Source | EFVP action A-17b (`docs/compliance/README.md`, `efvp-produit.md` §5.3, §10); risk R-04 |
| Severity / gate | Medium / Prod |
| Status | implemented and lead-verified 2026-11-27 (review fixes applied, full gate green), awaiting commit |
| Type | code |
| Size | S-M (about 1 day) |
| Depends on | Nothing technical. [PO] chooses the default wording and validates the texts; build default = NEUTRAL (most protective, art. 104). Coordinate with FD-1 §6.6 (SMS GSM-7) and with 1C, which owns `NotificationTemplates.java` in its phase (spec §9 table, P1C-BE-C). |
| Batch | B1 |

## Why
LRSSS art. 13 and art. 104 (privacy by default). A text or e-mail can reach the wrong person (shared family phone,
recycled number, typo — R-04) or be read on a lock screen. Today the French follow-up text says « le suivi après
votre intervention », which tells any reader that the patient had surgery; the English one says "aftercare". A
neutral wording reveals only that the clinic wants an answer.

## Current state (verified in code)
At HEAD `02d00e9`, `M/Services/notifications/NotificationTemplates.java`:
- `:23-24` `ALLOWED_PLACEHOLDERS` = `firstName, clinicName, link, clinicPhoneSentenceFr, clinicPhoneSentenceEn`.
- `:44-59` SMS/e-mail bodies: FR `FOLLOW_UP_LINK` « …voici votre lien personnel pour le suivi après votre
  intervention » (`:45`), EN "aftercare check-in link" (`:47`); `APPOINTMENT_LINK` / `REMINDER` mention a
  « questionnaire préalable à votre rendez-vous » (`:53`, `:57`).
- `:61-68` subjects: FR « Votre suivi après l'intervention » (`:61`), EN "Your aftercare check-in" (`:62`).
- `:34-41` footers (911/811, do not reply).
- Every French `:` is preceded by U+00A0, which forces UCS-2 SMS (API journal 2026-11-27, FD-1 §6.6).
- Rendering: `M/Services/notifications/NotificationRenderer.java:22-29` `render(row, patient, clinic, code)` calls
  `NotificationTemplates.email/sms(template, lang, firstName, clinic.getName(), …)`; the clinic is
  `ClinicSettings` (`M/Models/ClinicSettings.java`), so a wording setting can be read there with no new query.
- Tests: `T/Services/notifications/NotificationTemplatesTests.java` (placeholder whitelist over `allRawTemplates()`).
- Settings shape: `M/Models/Dto/NotificationSettingsRequest.java:6-9` / `NotificationSettingsDTO.java:10-16`
  (`PUT/GET /api/settings/notifications`, `SETTINGS_MANAGE`, `AccessPolicy.java:119-120`).

## Change
1. Enum `M/Enums/MessageWording { STANDARD, NEUTRAL }`.
2. Migration `V{next}__message_wording.sql` (next free V-number at build time):
   ```sql
   ALTER TABLE clinic_settings ADD COLUMN message_wording VARCHAR(16) DEFAULT 'NEUTRAL' NOT NULL;
   ALTER TABLE clinic_settings ADD CONSTRAINT clinic_settings_message_wording_check
       CHECK (message_wording IN ('STANDARD', 'NEUTRAL'));
   ```
   `ClinicSettings.messageWording` (Java default NEUTRAL), `NotificationSettingsRequest` gains `@NotNull
   MessageWording messageWording` (appended), `NotificationSettingsDTO` gains it (appended); `ClinicSettingsService`
   adds it to the changed-fields audit detail (`NOTIFICATION_SETTINGS_UPDATED`). No new endpoint, no AccessPolicy row.
   `IntegrationTest.resetNotificationSettings` resets it to NEUTRAL.
3. `NotificationTemplates`: a second set of maps for NEUTRAL; `sms(...)` / `email(...)` take a `MessageWording`;
   `allRawTemplates()` returns both sets. Same placeholder whitelist (no new placeholder). NEUTRAL texts (all marked
   « à valider par la personne responsable » in a code comment and in the settings help text):

   | Template | FR (SMS body / e-mail first line) | EN |
   |---|---|---|
   | FOLLOW_UP_LINK | `{clinicName} : Bonjour {firstName}, la clinique vous invite a repondre a quelques questions : {link}` — see note on accents | `{clinicName}: Hi {firstName}, the clinic invites you to answer a few questions: {link}` |
   | CHECKIN_REMINDER | `{clinicName} : Bonjour {firstName}, vos reponses d'aujourd'hui sont attendues : {link}` | `{clinicName}: Hi {firstName}, today's answers are due: {link}` |
   | APPOINTMENT_LINK | `{clinicName} : Bonjour {firstName}, merci de repondre a quelques questions avant votre visite : {link}` | `{clinicName}: Hi {firstName}, please answer a few questions before your visit: {link}` |
   | APPOINTMENT_REMINDER | `{clinicName} : Rappel - Bonjour {firstName}, vos reponses avant la visite sont attendues : {link}` | `{clinicName}: Reminder - Hi {firstName}, your answers before the visit are due: {link}` |
   | Subjects | « {clinicName} – Message de la clinique » (all four; reminders « Rappel : message de la clinique ») | "{clinicName} - Message from the clinic" / "Reminder: message from the clinic" |

   Note on accents: the SMS strings above are written GSM-7-safe (no é/à/ê, plain space before `:`), so a French
   SMS stays in 160/153-character segments; the **e-mail** variants use proper French typography (« à », « répondre »,
   NBSP before `:`). If the PO prefers accented SMS, accept UCS-2 cost explicitly (FD-1 §6.6). STANDARD keeps
   today's texts unchanged.
4. `NotificationRenderer.render` passes `clinic.getMessageWording()`.
5. Web: Settings › Notifications (`W/app/components/settings/notification-settings/*`): radio « Formulation des
   messages » with a live preview of the SMS for the chosen wording (rendered client-side from the same strings is
   **not** allowed — fetch nothing new: show the two FR/EN examples as static i18n strings). Strings
   (`W/app/i18n/dict/pages.*.ts`):
   - `settings.notif.wording`: « Formulation des messages » / "Message wording"
   - `settings.notif.wordingNeutral`: « Neutre (ne mentionne ni intervention ni suivi) » / "Neutral (mentions no surgery or follow-up)"
   - `settings.notif.wordingStandard`: « Standard (mentionne le suivi après l'intervention) » / "Standard (mentions the follow-up after surgery)"
   - `settings.notif.wordingHelp`: « Textes à valider par la personne responsable de la protection des renseignements. » / "Texts to be validated by the privacy officer."
   - `settings.notif.wordingExample`: « Exemple : » / "Example:"

## Acceptance tests
1. JUnit `NotificationTemplatesTests`: for both wordings and both languages every raw template uses only
   `ALLOWED_PLACEHOLDERS`; NEUTRAL texts (FR and EN, SMS, subject, body) contain none of `interven`, `chirurg`,
   `surg`, `aftercare`, `suivi`, `follow-up`, `opérat`, `post-op` (case-insensitive) — the footer excepted only if it
   contains none of them either.
2. JUnit: NEUTRAL SMS bodies are pure GSM-7 (check every char against the GSM 03.38 basic set) and the FR
   APPOINTMENT_LINK with a 77-character link fits in 2 segments.
3. JUnit: default for a fresh database is NEUTRAL (`GET /api/settings/notifications` as ADMIN); `PUT` with
   `messageWording: "STANDARD"` → 200 and the next rendered FOLLOW_UP_LINK (RecordingSenders) contains « intervention »;
   `messageWording: "LOUD"` → 400; missing → 400 field `messageWording`.
4. JUnit `NotificationDispatcherTests`: a queued row rendered after the switch uses the new wording (wording read at
   send time, not at enqueue).
5. `MigrationTests`: version list; the CHECK rejects `'LOUD'`.
6. Karma: the radio shows NEUTRAL selected by default and sends the value; i18n:check 0.

## Files likely touched
- new `M/Enums/MessageWording.java`, `R/db/migration/common/V{next}__message_wording.sql`, `M/Models/ClinicSettings.java`,
  `M/Models/Dto/NotificationSettingsRequest.java`, `NotificationSettingsDTO.java`, `M/Services/ClinicSettingsService.java`,
  `M/Services/notifications/NotificationTemplates.java`, `NotificationRenderer.java`
- `T/Services/notifications/NotificationTemplatesTests.java`, `NotificationDispatcherTests.java`,
  `T/retention/SettingsNotificationsRetentionTests.java`, `T/support/IntegrationTest.java`, `T/migration/MigrationTests.java`
- `W/app/components/settings/notification-settings/*`, `W/app/models/notification.model.ts`,
  `W/app/Services/Settings.service.ts`, `W/app/i18n/dict/pages.*.ts`
- **1B overlap: minimal** — only `IntegrationTest` and `MigrationTests` (P1B-BE-0). **1C overlap: yes** —
  `NotificationTemplates.java` / `NotificationRenderer.java` are owned by P1C-BE-C; build this before 1C starts or
  hand the change to P1C-BE-C.

## Out of scope / open questions
- [PO] Default wording (build default NEUTRAL) and validation of all texts, both languages.
- [PO] The clinic name itself can reveal the specialty (« Clinique de chirurgie … »); an optional "sender name for
  messages" setting is not built here.
- FD-1 §6.6 (replace NBSP in STANDARD SMS bodies) stays its own change.

## Wave-2 contract delivered (w2-contract, 2026-11-27)
- DONE: enum `MessageWording`, V9 column `clinic_settings.message_wording` (default NEUTRAL) + CHECK, `ClinicSettings.messageWording`, `NotificationSettingsDTO.messageWording` (filled by `notificationsDto`), `NotificationSettingsRequest.messageWording` (**nullable in the contract** so the existing settings tests keep passing: make it `@NotNull` with the ticket and fix the test bodies), `IntegrationTest` reset; web `MessageWording` type, `NotificationSettings.messageWording`, request optional, fixture, keys `settings.notif.wording*`.
- LEFT: templates, renderer, service persistence + audit detail, UI radio, all tests.

## Implemented (w2-fields, 2026-11-27)
- `NotificationTemplates.sms/email` take a `MessageWording`; NEUTRAL has its own FR/EN SMS lines (FR SMS GSM-7 safe, no accents), FR e-mail lines with accents and NBSP, subjects and the shared footers; STANDARD texts are unchanged. All NEUTRAL texts are placeholders for the privacy officer (comment in code + settings help text). `NotificationRenderer` passes `clinic.getMessageWording()` read at send time (the dispatcher loads the settings per send).
- `sms()` replaces U+00A0 and U+202F by a plain space in the rendered SMS body only (FD-1 §6.6, done here per the wave plan); e-mail bodies keep them.
- `NotificationSettingsRequest.messageWording` is now `@NotNull` (missing = 400 field `messageWording`, `LOUD` = 400); the audit detail reads `messageWording=OLD->NEW`. The two settings tests with request bodies (`SettingsNotificationsRetentionTests`, `NotificationProviderOffTests`) now send it.
- Tests: `NotificationTemplatesTests` (placeholder whitelist for both wordings, banned words, GSM-7 check with the 77-character link in 2 segments, no NBSP in SMS), `MessageWordingTests` (default NEUTRAL, PUT/400/403, wording read at send time), `NotificationDispatcherTests` pin STANDARD in `ready()`. Karma: radio default NEUTRAL, sends the value, static examples.
- Deviations: the example texts are two new keys `settings.notif.wordingExampleNeutral|Standard` plus `settings.clinic.collectLegend` (not in the contract). The STANDARD FR SMS still uses accents, so it stays UCS-2 (70 chars) even without the NBSP; only the NEUTRAL FR SMS is GSM-7. The FR example shown in Settings uses NBSP (typography test) although the SMS itself has a plain space.

## Review fixes (lead, 2026-11-27)

- French NEUTRAL SMS texts now carry their accents (« répondre à », « réponses »): à é è ù are in the GSM 03.38 basic set, so the bodies stay GSM-7 (`NotificationTemplatesTests` checks every body against the full basic + extension table). The table in Scope above shows the earlier unaccented text; the code is the reference. Still placeholders for the privacy officer. The Settings example (web) is corrected the same way.
