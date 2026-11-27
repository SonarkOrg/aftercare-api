# PRIV-A-55 — Minimise message-body retention at the SMS provider and the SMTP relay

| Field | Value |
|---|---|
| Source | EFVP action A-55 (`docs/compliance/README.md`, `efvp-produit.md` §7.5, §10); risks R-16, R-56 |
| Severity / gate | High / Prod |
| Status | todo |
| Type | config + vendor (+ a small code job) |
| Size | M |
| Depends on | A-13 (choice of SMS provider and SMTP relay, their regions and retention options), A-14 (art. 77 contract annex lists the settings); A-20 (inbound SIDs to redact). Owner chooses the providers. |
| Batch | B3 (blocked on the provider choice and on ops) |

## Why
LRSSS art. 77 3° f) (destroy at end of contract) and art. 78 (protection outside Quebec). Every outgoing text and
e-mail carries a **live link** (a bearer secret to the questionnaire and the thread) and the first name; patients
also reply to texts with symptoms. Providers keep message bodies and logs by default, often outside Quebec and longer
than the link lives (≤ 31 days), so a provider employee or a breach at the provider exposes valid links and health
details the clinic does not control (R-56, R-16).

## Current state (verified in code)
At HEAD `02d00e9`:
- `M/Services/notifications/TwilioSmsSender.java:65-104` posts `To`, `From`, `Body` to
  `/2010-04-01/Accounts/{sid}/Messages.json`; keeps the returned `sid` (`:77-86`), stored as
  `notification_outbox.provider_message_id` (`M/Models/NotificationOutbox.java:61-62`) on SENT
  (`NotificationDispatcher.java:219-228`). Nothing is ever deleted or redacted at Twilio.
- `M/Services/notifications/SmtpEmailSender.java` sends through `spring.mail.*` (`R/application.yml:33-44`); the
  relay is unknown, its retention unknown; STARTTLS opportunistic (A-46).
- Our own outbox stores no body and no link (`NotificationOutbox.java:13` comment, D19 in the EFVP) — good, unchanged.
- No provider settings are documented in `docs/`; `aftercare-api/README.md` says only that Twilio is in the US
  (a claim, not evidence — EFVP annexe A).

## Change
1. **Provider configuration (ops, documented in `aftercare-api/docs/ops/subcontractors.md`, new)**, per provider
   chosen in A-13:
   - SMS: turn on message-body redaction / minimal log retention if the account offers it; disable message
     archiving/"conversations"/analytics products; region set to Canada if offered; Advanced Opt-Out configured
     (A-20). Record the exact setting names, values, date, screenshot reference.
   - SMTP relay: body retention off or shortest possible; no open/click tracking (it rewrites links — the link code
     would pass through the tracker); logs ≤ 30 days; TLS required (A-46).
   - Each setting goes into the subcontractor list and the art. 77 contract annex (A-14) and the EFVP §7.5 table
     (change control, §12).
2. **Redaction job (code, SMS only)** `M/Services/notifications/ProviderRedactionJob.java`: every 15 min, lease
   `provider-redaction` (10 min), honours `aftercare.jobs.enabled`; enabled by
   `aftercare.notifications.sms.redact-after: ${SMS_REDACT_AFTER:PT1H}` (empty = off; startup guard: outside `local`,
   provider `twilio` and redaction off fails unless `SMS_REDACTION_AT_PROVIDER=true` attests the account already
   redacts).
   - Outbound: rows with `channel = SMS`, `status = SENT`, `sent_at < now - redact-after`, `provider_message_id`
     starting with `SM`, `provider_redacted_at IS NULL` → call the provider's redact operation (Twilio: update the
     Message resource with an empty `Body`, or delete it — confirm the current API at build time [unverified]) →
     set `provider_redacted_at`. Batches of 50; provider errors are retried next run; 404 counts as done.
   - Inbound (A-20): rows of `sms_inbound_redactions` with `redacted_at IS NULL` and `received_at < now - 5 min`.
   - Logs counts only (`redacted={} failed={}`), never a SID together with a patient id.
3. Migration `V{next}__provider_redaction.sql` (next free V-number at build time):
   `ALTER TABLE notification_outbox ADD COLUMN provider_redacted_at TIMESTAMP(6) WITH TIME ZONE;`
   (the `sms_inbound_redactions` table comes from A-20; if A-20 is not built yet, create it here with the A-20 shape).
4. `NotificationDTO` (staff notification list) appended `providerRedacted: boolean`; patient file › Notifications
   shows « Contenu effacé chez le fournisseur » / "Content erased at the provider" next to SENT rows once redacted
   (string `pf.notif.redacted` in `W/app/i18n/dict/patient-file.*.ts`).
5. E-mail: no API purge is assumed; if the chosen relay offers a deletion API, add a sender-specific step later
   under the same job.

## Acceptance tests
1. JUnit `ProviderRedactionJobTests` with a fake Twilio (`MockRestServiceServer` or a local HTTP stub): a SENT SMS row
   older than 1 h is redacted (one request to the Message resource with the configured operation),
   `provider_redacted_at` set; a row 10 min old, an e-mail row, a FAILED row and a row without SID are not touched;
   a 500 from the stub leaves it for the next run; a 404 marks it done.
2. JUnit: second instance with the lock held does nothing; `SMS_REDACT_AFTER` empty → no request.
3. JUnit guard: profile `prod`, provider `twilio`, redaction off, attestation false → startup fails; attestation true
   → starts; provider `log` → starts.
4. JUnit: captured logs contain no `SM…` SID next to a patient id and no phone number.
5. `MigrationTests`: column present.
6. Karma: the notifications tab shows the redacted label for a row with `providerRedacted: true`.
7. Ops check (recorded in `docs/ops/subcontractors.md`): for each provider, a test message sent from a staging
   account is no longer readable in the provider console after the configured delay.

## Files likely touched
- new `M/Services/notifications/ProviderRedactionJob.java`, `TwilioSmsSender.java` (redact call),
  `M/Models/NotificationOutbox.java`, `M/Models/Dto/NotificationDTO.java`, `M/Services/notifications/NotificationService.java`
  (DTO mapping), `M/config/NotificationProperties.java`, `M/config/NotificationConfigGuard.java`, `R/application.yml`,
  `R/db/migration/common/V{next}__provider_redaction.sql`
- `T/Services/notifications/ProviderRedactionJobTests.java`, `T/config/NotificationConfigGuardTests.java`,
  `T/migration/MigrationTests.java`
- `W/app/components/patient-file/patient-notifications/*`, `W/app/models/notification.model.ts`,
  `W/app/i18n/dict/patient-file.*.ts`
- new `aftercare-api/docs/ops/subcontractors.md`
- **1B overlap: small** — `MigrationTests` (P1B-BE-0), `R/application.yml` (P1B-BE-A), notification model/fixtures
  (P1B-FE-0), `patient-notifications/**` (P1B-FE-C).

## Out of scope / open questions
- [OW] Which SMS provider and SMTP relay (Quebec/Canadian providers with body retention off would remove most of the
  art. 78 work — README cost note); this ticket's code part is written for Twilio and must be re-checked if another
  provider is chosen.
- [PO] Whether sends to these providers are art. 77 communications to be entered in the art. 265 register (A-25).
- Provider log retention (metadata: number, time) usually cannot be shortened by API; it is recorded in the A-13
  analysis, not fixed by code.
