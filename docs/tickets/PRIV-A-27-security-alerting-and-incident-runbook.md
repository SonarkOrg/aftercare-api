# PRIV-A-27 — Security alerting (denials, NOT_STAFF, failed links, 429, reveals) and an incident runbook

| Field | Value |
|---|---|
| Source | EFVP action A-27 (`docs/compliance/README.md`, `efvp-produit.md` §10, §8.2, §11); risks R-07, R-45, R-47 |
| Severity / gate | High / Prod |
| Status | todo |
| Type | code + ops-doc |
| Size | M (1-2 days) code; the ops part (alert destination, Auth0 log stream) is separate |
| Depends on | PRIV-A-05 (`security_signals` table, `StaffLimiter`, `STAFF_LIMIT_REACHED`), PRIV-A-02 (`LINK_LOOKUP_FAILED`). Ops/owner: where alerts go (e-mail of the privacy officer, a monitoring tool) and the Auth0 tenant log stream (A-04). |
| Batch | B3 (code can start after A-05; production use is blocked on the ops decisions) |

## Why
LRSSS art. 108 al. 2 requires the clinic to act on a confidentiality incident and notify when there is a risk of
serious harm; art. 159 par. 4 fines failing to report. An incident nobody sees cannot be reported. Today a credential
stuffing run, a deactivated employee retrying, or a link-guessing bot leaves no signal anyone looks at (R-45, R-47).

## Current state (verified in code)
- `NOT_STAFF` denials (deactivated or unlinked logins) write nothing: `M/config/security/StaffAccessDeniedHandler.java:83-86`
  returns before any audit; `MeController.requireStaff` also throws `NOT_STAFF` without audit
  (`M/controller/MeController.java:43-48`).
- `FORBIDDEN` denials are audited with a 1-minute throttle per subject/method/path (`StaffAccessDeniedHandler.java:41-43`,
  `:87-93`); nothing aggregates them.
- Public 429 and failed lookups: `PublicRateLimitFilter.reject` logs at **DEBUG** only (`M/config/security/PublicRateLimitFilter.java:84-85`);
  404 lookups decrement an in-memory bucket (`:69-71`).
- NAM reveals are audited (`M/controller/PatientFileController.java:63-71`) but not counted.
- No metrics library: `pom.xml` has no `spring-boot-starter-actuator` / Micrometer. No incident runbook in `docs/`
  (`docs/` holds compliance, funding, research, specs, tickets).
- The EFVP §11 lists the incident duties; the vendor's share (notify the clinic "sans retard", art. 77) needs a written
  procedure.

## Change
1. **Signal kinds** added to the PRIV-A-05 table (re-create `security_signals_kind_check`; next free V-number at build
   time, V7 exists, 1B adds V8) and a nullable `key_hash VARCHAR(16)` column (first 16 hex of
   `PhiCrypto.keyedHash("aftercare/signal-key/v1", subject or IP)`; never the raw value):
   `NOT_STAFF_BURST`, `DENIAL_BURST`, `LINK_FAILURE_BURST`, `PUBLIC_429_BURST`, `REVEAL_BURST`.
2. **`SecuritySignalRecorder`** (in-memory sliding counters per key, flushed by a 1-minute `@Scheduled` task that holds
   `JobLockService` lock `security-signals` only for the write; one row per kind/key per hour at most):

   | Kind | Source | Default threshold (property under `aftercare.security-signals.*`) |
   |---|---|---|
   | `NOT_STAFF_BURST` | `StaffAccessDeniedHandler` non-staff branch and `MeController.requireStaff`; key = JWT subject, a second counter keyed by `ClientIpResolver` IP | 5 in 10 min per subject, 20 in 10 min per IP |
   | `DENIAL_BURST` | FORBIDDEN branch (before the A-05 bucket) | 20 in 10 min per subject |
   | `LINK_FAILURE_BURST` | `PublicRateLimitFilter` 404 path | 10 in 10 min per IP, 100 in 10 min in total (key null) |
   | `PUBLIC_429_BURST` | `PublicRateLimitFilter.reject` | 30 in 10 min in total |
   | `REVEAL_BURST` | reveal endpoint | 5 in 10 min per subject |

   Each new row also logs one line at **WARN** with a stable event name and no value:
   `security_signal kind=NOT_STAFF_BURST count=7 window=10m key=<16 hex>` — the hook for the host's log alerting.
   `PublicRateLimitFilter.reject` keeps DEBUG per request.
3. **NOT_STAFF audit trail**: in addition to the signal, the first `NOT_STAFF` of a subject per hour writes one
   `ACCESS_DENIED` / `ENDPOINT` row, actor = the JWT subject, name null, detail `not-staff` (throttled like the
   FORBIDDEN path; this closes the README gap without flooding).
4. **Notification to people** (optional per clinic, off by default until the ops decision): when
   `aftercare.security-signals.notify-email` is set, a new outbox template `SECURITY_SIGNAL` sends « Signal de sécurité :
   {kind} — ouvrez Vie privée › Signaux » to that address (no patient data, no key). Re-create
   `notification_outbox_template_key_check` (+ `SECURITY_SIGNAL`). The send bypasses patient consent (it is a staff
   address) but keeps the outbox caps and quiet-hours exemption **off** (security mail goes out at once).
5. **Admin view**: reuse `GET /api/reports/security-signals` and acknowledge (PRIV-A-05, `AUDIT_READ`); no new endpoint.
   The web list (PRIV-A-23 `/privacy` › « Signaux ») gains the five kinds:

   | Key | fr-CA | en-CA |
   |---|---|---|
   | `signals.kind.NOT_STAFF_BURST` | Connexions refusées répétées (compte non lié ou désactivé) | Repeated refused sign-ins (unlinked or deactivated account) |
   | `signals.kind.DENIAL_BURST` | Nombreux accès refusés | Many denied requests |
   | `signals.kind.LINK_FAILURE_BURST` | Nombreux liens patients invalides | Many invalid patient links |
   | `signals.kind.PUBLIC_429_BURST` | Limite des pages patients souvent atteinte | Patient page limit often reached |
   | `signals.kind.REVEAL_BURST` | Révélations du NAM rapprochées | Health number reveals in quick succession |
   | `signals.runbook` | Que faire? Voir la procédure d'incident. | What to do? See the incident procedure. |

6. **Runbook** `docs/compliance/incident-runbook.md` (EN, with the FR terms of the EFVP): detection sources (this ticket,
   Auth0 log stream for failed sign-ins and MFA failures — tenant setting, A-04), first-hour checklist (contain: deactivate
   the staff member, revoke links with PRIV-A-06, rotate keys per A-09), evidence to keep (audit export, digests of
   PRIV-A-15), who decides "risque de préjudice sérieux" (the clinic, art. 108), vendor duty to notify the clinic without
   delay (art. 77) with a contact template, the clinic's incident register entry, and the CAI/person notification
   templates as **drafts for the privacy officer** (the wording is theirs). Link it from `docs/compliance/README.md`.
7. **Ops (B3)**: document the host alert rule on `security_signal` WARN lines and the Auth0 log stream target; out of the
   code path.

## Acceptance tests
1. JUnit: a JWT for an unlinked subject calls `GET /api/patients` 6 times in 2 minutes → 6 × 403 `NOT_STAFF`, exactly
   one `ACCESS_DENIED` row with detail `not-staff`, and after a flush one `NOT_STAFF_BURST` row whose `key_hash` is 16 hex
   and is not a prefix of the subject.
2. A deactivated staff member's token: same as 1 (covers the `StaffContextFilter` no-authority path).
3. 12 random-code requests from one IP → one `LINK_FAILURE_BURST`; requests from a second IP do not add to it.
4. Six reveals in 5 minutes by one subject → one `REVEAL_BURST` (and the A-05 hourly limit still applies).
5. A second burst in the same hour updates nothing (one row per kind/key/hour); the next hour creates a new row.
6. Log capture: the WARN line matches `^security_signal kind=[A-Z_]+ count=\d+ window=10m( key=[0-9a-f]{16})?$` and the
   whole test log contains no subject, IP or code.
7. With `notify-email` set: one `SECURITY_SIGNAL` outbox row per new signal; unset: none. Template renders fr and en.
8. `MigrationTests` green with the new CHECK lists.
9. Karma: the five labels render with glyph + word; strings fr ≠ en.
10. Doc check: `docs/compliance/incident-runbook.md` exists and is linked from the compliance README (CI grep).

## Files likely touched
`M/config/security/StaffAccessDeniedHandler.java`, `M/controller/MeController.java`,
`M/config/security/PublicRateLimitFilter.java`, `M/controller/PatientFileController.java`, new
`M/Services/SecuritySignalRecorder.java`, `M/Models/SecuritySignal.java` (from A-05), `M/Enums/NotificationTemplate.java`,
`M/Services/notifications/NotificationTemplates.java`, `NotificationService.java`, `R/application.yml`,
`R/db/migration/common/V{next}__security_signal_kinds.sql`, `T/migration/MigrationTests.java`, new
`T/security/SecuritySignalTests.java`, `docs/compliance/incident-runbook.md`, `docs/compliance/README.md`;
`W/app/components/privacy/**`, dictionaries.

Overlap with 1B (§11.7): **yes, small** — `R/application.yml` (P1B-BE-A). `PhiCrypto.keyedHash` is a 1B addition
(used, not edited). Start after 1B and A-05.

## Out of scope / open questions
- [owner/ops] Alert destination and on-call: a one-person vendor cannot promise 24/7; the runbook says what the clinic
  does when the vendor is unreachable.
- [PO] Incident notification wording to the CAI and to persons (art. 108 al. 2): drafts only.
- Metrics export (Prometheus/actuator): not added; WARN lines + the signals table are enough for one clinic per
  instance (A-50).
