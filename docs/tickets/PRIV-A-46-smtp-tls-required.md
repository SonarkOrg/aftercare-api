# PRIV-A-46 — Require TLS on the SMTP connection

| Field | Value |
|---|---|
| Source | EFVP action A-46 (`docs/compliance/README.md`, `efvp-produit.md` §10, §8.1 "Communications", §8.2); risk R-16 |
| Severity / gate | High / Prod |
| Status | implemented and lead-verified 2026-11-27 (review fixes applied, full gate green), awaiting commit |
| Type | code + config |
| Size | S (< ½ day) |
| Depends on | PRIV-A-52 (`DeploymentProfiles.isDeployed`) |
| Batch | B1 |

## Why
LRSSS art. 105 al. 2 par. 3° (security measures) and the art. 77 contract obligation 2° b (protection measures while
the subcontractor handles the information). Every e-mail carries a **valid personal link** (a bearer secret that
opens the questionnaire and the whole message thread, R-27) and the SMTP AUTH credentials. With STARTTLS only
"enabled", a server that does not advertise STARTTLS — or a network attacker who strips it — gets everything in clear.

## Current state (verified in code)
- `R/application.yml:39-44`: `mail.smtp.auth`, `mail.smtp.starttls.enable: ${SMTP_STARTTLS:true}`, timeouts. No
  `mail.smtp.starttls.required`, no `mail.smtp.ssl.checkserveridentity`, no `mail.smtp.ssl.enable` (port 465).
- `M/Services/notifications/SmtpEmailSender.java:21-33` uses Spring's auto-configured `JavaMailSender`; it adds no TLS
  property of its own.
- `M/config/NotificationConfigGuard.java:42-49` checks only `spring.mail.host` and `EMAIL_FROM` for `smtp`.
- `README.md:23` documents `SMTP_STARTTLS` default `true` as "SMTP authentication and STARTTLS".

## Change
1. `R/application.yml` under `spring.mail.properties`:
   ```yaml
   mail.smtp.starttls.enable: ${SMTP_STARTTLS:true}
   mail.smtp.starttls.required: ${SMTP_STARTTLS:true}
   mail.smtp.ssl.enable: ${SMTP_IMPLICIT_TLS:false}        # true for port 465 (implicit TLS)
   mail.smtp.ssl.checkserveridentity: true
   mail.smtp.ssl.protocols: "TLSv1.2 TLSv1.3"
   ```
2. `NotificationConfigGuard.afterPropertiesSet`: when the e-mail provider is `smtp` and
   `DeploymentProfiles.isDeployed(env)`:
   - unless `mail.smtp.ssl.enable` is `true`, both `…starttls.enable` and `…starttls.required` must be `true`, else
     fail `SMTP must use TLS outside local and test: keep SMTP_STARTTLS=true (port 587) or set SMTP_IMPLICIT_TLS=true (port 465)`;
   - `…ssl.checkserveridentity` must be `true`, else fail `SMTP server identity checking must stay on`.
   Read with `env.getProperty("spring.mail.properties.mail.smtp.starttls.required")` etc. Messages contain no host,
   user or password. `local` and `test` may turn TLS off (e.g. a local Mailpit).
3. `README.md` env table: `SMTP_STARTTLS` now means "required"; new `SMTP_IMPLICIT_TLS`.

## Acceptance tests
1. `NotificationConfigGuardTests` (existing `ApplicationContextRunner` style): `prod` + `smtp` + `SMTP_STARTTLS=false`
   → fails with the message; `prod` + `smtp` + `SMTP_IMPLICIT_TLS=true` + `SMTP_STARTTLS=false` → ok; `prod` + `smtp`
   + `checkserveridentity=false` → fails; `local` + `smtp` + `SMTP_STARTTLS=false` → ok; `prod` + `log` → this guard
   does not fire (PRIV-A-49 decides); no message contains the configured host or username.
2. `SmtpEmailSenderTests`: a fake SMTP server on a plain `ServerSocket` that answers `220`, then `250` to EHLO **without**
   `250-STARTTLS`; with the default properties `send` returns a `Transient` result, and the server transcript contains
   neither `AUTH` nor `MAIL FROM` (nothing was sent in clear).
3. Default binding: in a `@SpringBootTest` with `aftercare.notifications.email.provider=smtp`,
   `((JavaMailSenderImpl) sender).getJavaMailProperties()` has `mail.smtp.starttls.required=true` and
   `mail.smtp.ssl.checkserveridentity=true`.

## Files likely touched
`R/application.yml`, `M/config/NotificationConfigGuard.java`, `T/config/NotificationConfigGuardTests.java`,
`T/Services/notifications/SmtpEmailSenderTests.java`, `README.md`.
**1B overlap: yes** — `R/application.yml` (P1B-BE-A), `README.md` (P1B-BE-D). Build after the 1B merge.

## Out of scope / open questions
- Choice of relay and its region and body retention: A-13, A-55.
- MTA-STS / DANE for the recipient side, SPF/DKIM/DMARC of the sender domain (README "Before production" already lists
  them): ops.

## Lead review fixes (2026-11-27)
- S1: `NotificationConfigGuard` reads `spring.mail.properties` through the Binder (what `MailProperties` receives), so a
  higher-priority bracket key `spring.mail.properties[mail.smtp.starttls.required]=false` can no longer pass behind the yml
  value. In deployed profiles it also refuses `spring.mail.protocol` other than `smtp`/`smtps` (with `smtps` the
  `mail.smtps.*` keys are checked, implicit TLS), `ssl.trust` containing `*` (smtp and smtps) and any custom
  `socketFactory` key. Tests: `NotificationConfigGuardTests.aBracketKeyCannotTurnTlsOffBehindTheYmlValue`,
  `trustAllCustomSocketFactoriesAndOtherProtocolsAreRefused`.
