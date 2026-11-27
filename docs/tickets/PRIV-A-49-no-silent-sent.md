# PRIV-A-49 — Never report a message as sent when nothing was sent

| Field | Value |
|---|---|
| Source | EFVP action A-49 (`docs/compliance/README.md`, `efvp-produit.md` §10, §8.1 "Communications", §8.2); risk R-28 |
| Severity / gate | High / Prod |
| Status | implemented and lead-verified 2026-11-27 (review fixes applied, full gate green), awaiting commit |
| Type | code (API + web) |
| Size | M (1-2 days) |
| Depends on | PRIV-A-52 (`DeploymentProfiles.allowsLogProviders`) |
| Batch | B1 |

## Why
A safety issue more than a privacy one, but it is in the EFVP because staff rely on "sent": with the default `log`
providers a deployment that forgot `EMAIL_PROVIDER`/`SMS_PROVIDER` marks every follow-up link and reminder `SENT`
while nothing leaves the server; staff believe the patient was reached and post-operative complications can go
unnoticed (R-28). r.2 art. 5 (information stays usable) and art. 105 (security measures) are the hooks.

## Current state (verified in code)
- `R/application.yml:93,96`: `provider: ${EMAIL_PROVIDER:log}`, `${SMS_PROVIDER:log}`;
  `M/config/NotificationProperties.java:21,28` default `"log"` too.
- `M/Services/notifications/LoggingEmailSender.java:9-26` (and `LoggingSmsSender`) log one redacted line and return
  `SendResult.Sent("log-"+id)`; `M/Services/notifications/NotificationDispatcher.java:219-229` then stores `SENT` and
  `sentAt`.
- `M/config/NotificationConfigGuard.java:33-67` only checks real providers' credentials; nothing refuses `log`.
- **Discrepancy with the README action text**: "sending is enabled" is not a startup fact. `email_enabled` /
  `sms_enabled` are `clinic_settings` columns (`V4__notifications.sql:13-14`) switched at runtime by an ADMIN
  (`M/Services/ClinicSettingsService.java:133,141`), so a startup check can only look at the provider and the profile.
- `NotificationStatus.SKIPPED` and `NotificationError.CHANNEL_DISABLED` already exist with their CHECK values
  (`V4__notifications.sql:51-52`); enqueue refuses a disabled channel with `409 CHANNEL_DISABLED`
  (`M/Services/notifications/NotificationService.java:158-160`) and the dispatcher cancels such rows (`:191-193`).
- `ClinicSettingsService.java:166-168` maps the provider to `EmailProvider.LOG|SMTP` / `SmsProvider.LOG|TWILIO`; the web
  shows `enum.emailProvider.LOG` « Journalisation seulement » (`W/app/i18n/dict/core.fr.ts:397`).

## Change
1. New provider value **`off`** per channel. `EmailProvider { LOG, SMTP, OFF }`, `SmsProvider { LOG, TWILIO, OFF }`.
   New beans `DisabledEmailSender` / `DisabledSmsSender` (`@ConditionalOnProperty(havingValue = "off")`) so
   `SenderRegistry` still finds exactly one sender per channel; they return `SendResult.Permanent("CHANNEL_OFF")` and
   are never reached in practice because:
   - `NotificationService.enqueue`: provider `off` counts as a disabled channel → existing `409 CHANNEL_DISABLED`;
   - `NotificationDispatcher` (`:191`): provider `off` → `CANCELLED` + `CHANNEL_DISABLED` (existing values, **no
     migration**).
2. `NotificationConfigGuard`: when `!DeploymentProfiles.allowsLogProviders(env)` (i.e. `qa`, `staging`, `prod`) and a
   provider is `log`, fail: `EMAIL_PROVIDER=log only pretends to send; outside local, test and dev use smtp or off`
   (same sentence with `SMS_PROVIDER` and `twilio`). The unknown-value messages become `(expected log, smtp or off)` /
   `(expected log, twilio or off)`. A real provider still needs an https `FRONTEND_BASE_URL`; `off` does not.
3. `PUT /api/settings/notifications` (existing endpoint, no policy change): `emailEnabled=true` while the e-mail
   provider is `off` → `409 CHANNEL_NOT_CONFIGURED`, message `The e-mail provider is not configured` (SMS: `The SMS
   provider is not configured`); nothing is changed.
4. Web, Settings › Notifications (`W/app/components/settings/notification-settings/`):
   - provider `OFF`: chip neutral « — Désactivé » / "— Off"; the channel toggle is disabled with the hint
     « Aucun fournisseur de courriel n'est configuré pour cette clinique. » / "No e-mail provider is configured for this
     clinic." (SMS: « Aucun fournisseur de texto n'est configuré pour cette clinique. » / "No SMS provider is configured
     for this clinic.");
   - provider `LOG`: chip warning « ● Journalisation seulement — rien n'est envoyé » / "● Logging only — nothing is
     sent" (glyph + word, through `status.ts`).
   - `error.code.CHANNEL_NOT_CONFIGURED`: « Aucun fournisseur n'est configuré pour ce canal. » / "No provider is
     configured for this channel."
   Quebec typography per the FE rules; `npm run i18n:check` 0.
5. `README.md`: provider values and the new startup rule.

## Acceptance tests
1. `NotificationConfigGuardTests`: `prod` + email `log` → fails (message above); `prod` + sms `log` (email smtp valid)
   → fails; same for `qa`, `staging`; `dev` + `log` → ok; `local`, `test` → ok; `prod` + both `off` with empty
   `FRONTEND_BASE_URL` → ok; unknown value → the new message.
2. `NotificationEnqueueTests`: provider `off`, channel switched on in the DB by fixture → `POST …/send-link` answers
   `409 CHANNEL_DISABLED`, no outbox row.
3. `NotificationDispatcherTests`: an existing `PENDING` row on a channel whose provider is `off` → `CANCELLED`,
   `last_error = CHANNEL_DISABLED`, the recording sender is never called.
4. `SettingsNotificationsRetentionTests`: `PUT …/notifications` `emailEnabled=true` with provider `off` → 409
   `CHANNEL_NOT_CONFIGURED` and `email_enabled` unchanged; with `log` under `test` → 200.
5. Karma (`notification-settings.component.spec.ts`): `emailProvider: 'OFF'` → toggle `disabled`, hint text in fr and
   en; `'LOG'` → warning chip with glyph and word; i18n pseudo spec covers the new keys.
6. `npm run build` budget warning text reported; `npm run i18n:check` 0.

## Files likely touched
API: `M/Enums/EmailProvider.java`, `SmsProvider.java`, `M/Services/notifications/DisabledEmailSender.java`,
`DisabledSmsSender.java` (new), `NotificationService.java`, `NotificationDispatcher.java`,
`M/Services/ClinicSettingsService.java`, `M/config/NotificationConfigGuard.java`, `M/config/NotificationProperties.java`
(comment), `R/application.yml` (comments), tests above, `README.md`.
Web: `W/app/models/notification.model.ts`, `W/app/i18n/enum-values.ts`, `W/app/i18n/api-errors.ts`,
`W/app/i18n/dict/core.fr.ts` / `core.en.ts`, `W/app/components/settings/notification-settings/*`,
`W/app/testing/fixtures.ts`.
**1B overlap: yes** — `R/application.yml` (P1B-BE-A), `README.md` (P1B-BE-D); web `enum-values.ts`, `api-errors.ts`,
core dictionaries and `fixtures.ts` are P1B-FE-0 files. Build after the 1B merge.

## Out of scope / open questions
- The README's alternative (record `SKIPPED` for `log` sends) is not chosen: local verification recipes rely on `log`
  rows becoming `SENT` (API journal, p1a live run), and the startup refusal already covers every deployed profile.
- Whether a deployed `dev` environment may use `log` follows the README ("outside local/dev"); `dev` must then never
  hold real data (A-28).

## Lead review note (2026-11-27)
- N4 [PO]: `dev` counts as deployed but still accepts the `log` providers (as this ticket says), so rows are marked SENT
  there while nothing is sent. If a `dev` environment can ever hold real patient data, the privacy officer must know;
  the safe answer is "never real data in dev" (A-28).
