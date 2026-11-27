# PRIV-A-20 — Inbound SMS (STOP/ARRÊT, auto-reply), delivery callbacks and « Coordonnée à vérifier »

| Field | Value |
|---|---|
| Source | EFVP action A-20 (`docs/compliance/README.md`, `efvp-produit.md` §10); risks R-04, R-56 |
| Severity / gate | Medium / Prod |
| Status | todo |
| Type | code + config |
| Size | L (> 2 days: public webhook with signature check, consent change, delivery status, desk/file chip) |
| Depends on | Phase 1B merged (`patients.phone_rev` for number matching); A-13 (choice of SMS provider and its region); A-55 (redaction of inbound bodies at the provider). Auto-reply text: README wording used as default, [PO] validates. |
| Batch | B2 |

## Why
LRSSS art. 6 (consent can be withdrawn at any time) and art. 13. Patients answer texts: a reply "STOP" must stop
messages, and a reply describing symptoms must not sit unread at the provider (R-56) while the patient believes the
clinic got it. Wrong or dead numbers (R-04) are only visible today as a failed row; staff keep sending to them.

## Current state (verified in code)
At HEAD `02d00e9`:
- No inbound endpoint. Public chain: `M/config/SecurityConfig.java:55-63` (`/api/public/**`, CSRF off, permitAll);
  `M/config/security/PublicRateLimitFilter.java:24-30,76` (per-IP bucket on all `/api/public/**`, code buckets only
  under `/api/public/q/`). `T/security/AccessPolicyCoverageTests.java:37` skips `/api/public/` mappings, so no
  `AccessPolicy` row is needed.
- `M/Services/notifications/TwilioSmsSender.java:30` `PERMANENT_CODES = {21211, 21614, 21610, 21408}` (21610 =
  recipient replied STOP at the carrier/Twilio level); `:87-97` a permanent code returns
  `SendResult.Permanent("TWILIO_" + code)`, but `NotificationDispatcher.java:231-232` maps every Permanent to
  `FAILED / PROVIDER_REJECTED` — the code is lost and consent is not touched, so staff keep retrying the number.
- `M/Models/NotificationOutbox.java:61-62` `providerMessageId` (Twilio SID) is stored on SENT (`Dispatcher :219-228`);
  statuses `M/Enums/NotificationStatus.java:4`, errors `NotificationError.java:4-5`.
- Consent: one `patients.contact_consent` for both channels (`V4__notifications.sql:5-6`); `ContactPreferencesService`
  (`:52-75` update, `:88-110` desk `setConsent`); system actor pattern `CONTACT_CHANGE_SUB = "system:contact-change"`
  (`:31`); `outboxRepository.cancelPending(patientId, channel, now)` used by `PatientService.update:164-168`.
- `M/Services/notifications/SmtpEmailSender.java:58-64` maps bad address / all-recipients-rejected to Permanent;
  asynchronous bounces (DSN e-mails) are never read.
- 1B adds `patients.phone_rev` (last 10 digits reversed, `PhoneKeys.rev`, indexed) — the only safe way to match an
  E.164 `From` to free-text `patients.phone`.

## Change
1. **Inbound SMS webhook** `POST /api/public/sms/inbound` (`application/x-www-form-urlencoded`, Twilio fields
   `From`, `To`, `Body`, `MessageSid`):
   - Validate `X-Twilio-Signature` (HMAC-SHA1 over the configured public URL + sorted POST params, key = auth token,
     constant-time compare) — `aftercare.notifications.sms.twilio.webhook-url: ${TWILIO_WEBHOOK_BASE_URL:}`; missing
     or wrong signature → 403 with the standard error body, nothing else done. When `SMS_PROVIDER` is not `twilio`
     the endpoint answers 404.
   - Keyword match on `Body` trimmed, upper-cased, accents stripped: `STOP`, `STOPALL`, `ARRET`, `UNSUBSCRIBE`,
     `CANCEL`, `END`, `QUIT`, `DESABONNER` → opt-out. `START`, `UNSTOP`, `YES` → **no** automatic re-grant (consent is
     re-collected by staff; A-45) — answer with the auto-reply only.
   - Opt-out: find patients by `phone_rev = PhoneKeys.rev(From)`; for each with consent GRANTED or UNKNOWN set
     `WITHDRAWN`, stamp `contactConsentUpdatedBySub = "system:sms-stop"`, name « Réponse STOP par texto », cancel
     pending SMS **and** e-mail rows (single consent covers both; see open questions), audit
     `CONTACT_PREFERENCES_UPDATED` detail `contactConsent; via=sms-stop; from=<old>` (closed values, 1A-fix pattern).
     Respond `200` with an empty TwiML `<Response/>` (Twilio's Advanced Opt-Out sends its own confirmation; do not
     double-reply).
   - Any other text: respond TwiML `<Response><Message>…</Message></Response>` with the auto-reply in the language of
     the first matched patient (else French then English in one message); at most one auto-reply per number per 24 h
     (in-memory `BucketMap` keyed by `PhiCrypto.keyedHash("aftercare/sms-autoreply/v1", From)`), else empty TwiML.
     Auto-reply (GSM-7, [PO] to validate): FR `Ne repondez pas par texto. Ecrivez a la clinique par votre lien ou appelez-la. Urgence : 911. Info-Sante : 811.`
     EN `Do not reply by text. Write to the clinic through your link or call it. Emergency: 911. Health advice: 811.`
   - Never store or log `Body` or `From`; log `inbound sms kind=STOP|OTHER matched={count}` only. No row is written
     for OTHER (the reply body stays only at the provider until A-55 redacts it; record the `MessageSid` in
     `sms_inbound_redactions(message_sid, received_at)` for A-55 — no number, no body).
2. **Delivery status callback** `POST /api/public/sms/status` (Twilio `MessageSid`, `MessageStatus`, `ErrorCode`;
   same signature check): find the outbox row by `provider_message_id`; `delivered` → `delivery_status = DELIVERED`;
   `undelivered`/`failed` → `UNDELIVERED` and set `patients.phone_undeliverable_at = now` for that patient.
   Unknown SID → 200, nothing done (no oracle). Outbound sends pass `StatusCallback=<webhook-url>/api/public/sms/status`
   in `TwilioSmsSender.send` form (`:66-69`).
3. **Permanent errors keep their meaning**: `NotificationDispatcher` stores the permanent code class — new
   `NotificationError` values `RECIPIENT_OPTED_OUT` (Twilio 21610) and `RECIPIENT_INVALID` (21211, 21614, SMTP
   BAD_ADDRESS/REJECTED); on `RECIPIENT_OPTED_OUT` apply the opt-out of step 1 to that patient; on
   `RECIPIENT_INVALID` set `phone_undeliverable_at` / `email_undeliverable_at`.
4. **Contact to verify**: migration `V{next}__inbound_sms.sql` (next free V-number at build time):
   ```sql
   ALTER TABLE patients ADD COLUMN email_undeliverable_at TIMESTAMP(6) WITH TIME ZONE;
   ALTER TABLE patients ADD COLUMN phone_undeliverable_at TIMESTAMP(6) WITH TIME ZONE;
   ALTER TABLE notification_outbox ADD COLUMN delivery_status VARCHAR(12);
   ALTER TABLE notification_outbox ADD CONSTRAINT notification_outbox_delivery_status_check
       CHECK (delivery_status IN ('DELIVERED', 'UNDELIVERED'));
   CREATE TABLE sms_inbound_redactions (
       message_sid VARCHAR(64) PRIMARY KEY,
       received_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
       redacted_at TIMESTAMP(6) WITH TIME ZONE
   );
   ```
   plus `notification_outbox_last_error_check` re-created with all current values + `RECIPIENT_OPTED_OUT`,
   `RECIPIENT_INVALID`. `PatientService.update` clears the matching `*_undeliverable_at` when e-mail/phone changes.
   `ContactPreferencesDTO` gains `emailToVerify`, `phoneToVerify` (booleans, appended); desk `DeskPatientDTO` gains
   `contactToVerify` (boolean, appended) and `DeskStateCalculator` a notice `CONTACT_TO_VERIFY`.
5. **Web**: patient file contact card and Arrivals row show the chip (status.ts, `warning ●`):
   - `chip.notice.CONTACT_TO_VERIFY` / `pf.contact.toVerify`: « Coordonnée à vérifier » / "Contact to verify"
   - `pf.contact.optedOutBySms`: « Retrait par réponse STOP au texto, le {date} » / "Withdrawn by a STOP text reply on {date}"
   - Notifications list: `enum.notificationError.RECIPIENT_OPTED_OUT` « Le destinataire a répondu STOP » / "Recipient replied STOP";
     `RECIPIENT_INVALID` « Coordonnée invalide » / "Invalid contact"; `delivery.DELIVERED` « Remis » / "Delivered";
     `delivery.UNDELIVERED` « Non remis » / "Not delivered".
6. **SMTP bounces**: provider-neutral interface `BounceReport(String recipientNormalised, Kind HARD|SOFT)` and a
   `BounceService.apply` that sets `email_undeliverable_at` on HARD; the transport (provider webhook or a bounce
   mailbox) is chosen with A-13 and added then. Until then only synchronous rejections (step 3) count.
7. Ops: Twilio number configured with the two webhook URLs and Advanced Opt-Out on (keywords FR + EN); documented in
   the deployment baseline.

## Acceptance tests
1. JUnit `InboundSmsTests`: valid signature + `Body=" arrêt "` → two seeded patients sharing the number (unique
   « Zzz-Test » names, 1B `phone_rev`) become WITHDRAWN, pending SMS and e-mail rows CANCELLED, two audit rows with
   `via=sms-stop; from=GRANTED`; response is `<Response/>`.
2. JUnit: wrong or missing `X-Twilio-Signature` → 403 and no consent change; a signature computed for another URL →
   403; `SMS_PROVIDER=log` → 404.
3. JUnit: `Body="J'ai mal au genou"` → TwiML with the auto-reply; a second message within 24 h → empty
   `<Response/>`; no table other than `sms_inbound_redactions` gains a row; captured logs contain neither the body,
   nor the number, nor its last 4 digits.
4. JUnit: `Body="START"` on a WITHDRAWN patient → consent stays WITHDRAWN.
5. JUnit: unknown number + STOP → 200, nothing changed, same response shape (no oracle).
6. JUnit `NotificationDispatcherTests`: Twilio 400 code 21610 → row FAILED `RECIPIENT_OPTED_OUT`, patient WITHDRAWN;
   21211 → `RECIPIENT_INVALID`, `phone_undeliverable_at` set; changing the phone clears it.
7. JUnit: status callback `undelivered` for a known SID → `delivery_status = UNDELIVERED` and the desk row shows
   notice `CONTACT_TO_VERIFY`; unknown SID → 200, no change.
8. JUnit: the public per-IP rate limit applies to both webhook paths (61st call in a minute → 429).
9. `MigrationTests`: version list, the two new error values accepted by the CHECK, `delivery_status` CHECK.
10. Karma: chip rendered as glyph + word on the contact card and the Arrivals row; i18n:check 0.

## Files likely touched
- new `M/controller/PublicSmsController.java`, `M/Services/notifications/InboundSmsService.java`,
  `TwilioSignature.java`, `BounceService.java`; `TwilioSmsSender.java`, `NotificationDispatcher.java`,
  `ContactPreferencesService.java`, `M/Services/PatientService.java`, `M/Enums/NotificationError.java`,
  `M/Models/Patient.java`, `M/Models/NotificationOutbox.java`, `M/Models/Dto/ContactPreferencesDTO.java`,
  `DeskPatientDTO.java`, `M/Services/DeskPatients.java`, `M/Services/DeskStateCalculator.java`,
  `M/config/NotificationProperties.java`, `R/application.yml`, `R/db/migration/common/V{next}__inbound_sms.sql`
- `T/controller/InboundSmsTests.java`, `T/Services/notifications/NotificationDispatcherTests.java`,
  `TwilioSmsSenderTests.java`, `T/migration/MigrationTests.java`
- `W/app/components/patient-file/patient-contacts/*`, `W/app/components/patient-file/patient-notifications/*`,
  `W/app/components/front-desk/**`, `W/app/shared/status.ts`, `W/app/models/*`, `W/app/i18n/dict/*`,
  `W/app/i18n/enum-values.ts`
- **1B overlap: yes** — `Patient.java`, `DeskPatientDTO`, `DeskPatients`, `MigrationTests` (P1B-BE-0),
  `PatientService`, `R/application.yml` (P1B-BE-A), `DeskStateCalculator` (P1B-BE-B), front-desk (P1B-FE-A),
  `status.ts`/models/core dictionaries (P1B-FE-0), patient-file tabs (P1B-FE-C). Uses 1B `phone_rev`.

## Out of scope / open questions
- [PO] Consent is one value for both channels today: a STOP by text withdraws e-mail too (safe default). Per-channel
  consent would be a separate change.
- [PO] Auto-reply wording and whether to auto-reply at all.
- [PO] Whether a STOP from a shared family number may withdraw consent for every patient on that number (default:
  yes, the number's holder asked).
- SMTP bounce transport depends on the relay chosen in A-13.
- Twilio webhook signature and Advanced Opt-Out behaviour must be re-checked against Twilio's current documentation at
  build time [unverified here].
