# Privacy tickets (EFVP engineering actions)

Owner rule: **ticket first**, then implement, test, verify live, commit, and set the ticket's Status to
`done (<sha>)`. Format: `TEMPLATE.md`. Source of every ticket: `docs/compliance/README.md` ("Engineering actions")
and `efvp-produit.md` §10. Phase names in tickets: EFVP "1A" = spec 1A + 1B, EFVP "1B" = spec 1C.

Batches: **B1** = buildable right after the phase 1B merge, no owner decision · **B2** = needs schema/UX design,
no decision · **B3** = blocked on the owner, the privacy officer, ops or a vendor.

## Build order

1. **Wave 1, foundations (B1):** A-52 (deployment profiles + `test` profile; every "refuse to start" guard reuses it),
   then A-46, A-49, A-19, A-21 (code part), A-48, A-22, A-51.
2. **Wave 2, critical data rules (B1):** A-01, A-17, A-17b, A-02, A-06, A-23, A-40, plus the desk part of A-45 (gap
   found in 1A: `PUT …/contact-consent` still accepts GRANTED from UNKNOWN right after the same person changed the
   e-mail).
3. **Wave 3 (B2):** A-44, A-45 (rest), A-03, A-05, A-07, A-10, A-11, A-25, A-24, A-53, A-54, A-26, A-20, A-16,
   A-18, A-47, A-04 (code), A-09, A-50, A-41, A-32.
4. **Blocked (B3):** A-08 runbook, A-12, A-13, A-14, A-15, A-27, A-28 runbook, A-29, A-30, A-31, A-42, A-43, A-55.

## Index

| ID | Ticket | Severity | Gate | Size | Batch | Status |
|---|---|---|---|---|---|---|
| DESK-01 | [Card mismatch: confirm and replace](DESK-01-health-card-mismatch-confirm-replace.md) | Medium | 1A(EFVP) | S-M | Wave 3a | done (api 977198f, web 6b9aabf) |
| A-01 | [Remove the stored NAM mask](PRIV-A-01-remove-nam-mask.md) | Critical | Prod | M | B1 | done (api 38f88c6, web fcb5037) |
| A-02 | [Audit every patient read](PRIV-A-02-audit-every-patient-read.md) | Critical | Prod | L | B1 | done (api 38f88c6, web fcb5037) |
| A-03 | [Page and minimise the patient list](PRIV-A-03-page-and-minimise-patient-list.md) | High | Prod | L | B2 | done (api 977198f, web 6b9aabf) |
| A-04 | [Idle logout, MFA, short tokens](PRIV-A-04-staff-session-idle-logout-and-mfa.md) | Critical | Prod | L | B2/B3 | todo |
| A-05 | [Staff rate limits and volume signals](PRIV-A-05-staff-rate-limits-and-volume-signals.md) | High | Prod | M | B2 | done (api 977198f, web 6b9aabf) |
| A-06 | [Link revocation and log redaction](PRIV-A-06-link-revocation-and-log-redaction.md) | High | Prod | M | B1 | done (api 38f88c6, web fcb5037) |
| A-07 | [Art. 7 access restrictions](PRIV-A-07-art-7-access-restrictions.md) | Critical | Prod | L | B2 | done (api: this commit, web b5fc18e) |
| A-08 | [Deployment baseline](PRIV-A-08-deployment-baseline.md) | Critical | Prod | L | B1 code / B3 | todo |
| A-09 | [PHI key management](PRIV-A-09-phi-key-management.md) | High | Prod | L | B2 | todo |
| A-10 | [Retention completeness, destroy a file](PRIV-A-10-retention-completeness.md) | Critical | Prod | L | B2 | done (api: this commit, web 7bc54c8); periods to be set by the privacy officer |
| A-11 | [Structured patient export](PRIV-A-11-patient-structured-export.md) | Critical | Prod | L | B2 | todo |
| A-12 | [Clinic exit export](PRIV-A-12-clinic-exit-export.md) | High | Prod | L | B3 | todo |
| A-13 | [Art. 78 subcontractor assessments](PRIV-A-13-art78-subcontractor-assessments.md) | Critical | Prod | M | B3 vendor | todo |
| A-14 | [Art. 77 contract template](PRIV-A-14-art77-contract-template.md) | Critical | Prod | M | B3 vendor | todo |
| A-15 | [Tamper-evident audit log](PRIV-A-15-tamper-evident-audit-log.md) | High | Prod | L | B3 | todo |
| A-16 | [Upload malware scanning](PRIV-A-16-upload-malware-scanning.md) | Medium | Prod | M | B2 | todo |
| A-17 | [Optional patient fields](PRIV-A-17-optional-patient-fields.md) | Critical | Prod | M | B1 | done (api 38f88c6, web fcb5037) |
| A-17b | [Neutral message wording](PRIV-A-17b-neutral-message-wording.md) | Medium | Prod | S-M | B1 | done (api 38f88c6, web fcb5037) |
| A-18 | [Web security headers](PRIV-A-18-web-security-headers.md) | Medium | Prod | M | B2 | todo |
| A-19 | [Dev auth guard hardening](PRIV-A-19-dev-auth-guard-hardening.md) | Medium | Prod | S | B1 | done (api 47fe83c, web a032fc2) |
| A-20 | [Inbound SMS and bounces](PRIV-A-20-inbound-sms-and-bounces.md) | Medium | Prod | L | B2 | todo |
| A-21 | [Rate-limit deployment checks](PRIV-A-21-rate-limit-deployment-checks.md) | Low | 1B(EFVP) | S | B1 | done (api 47fe83c, web a032fc2) |
| A-22 | [Role label on patient link](PRIV-A-22-hide-staff-names-on-patient-link.md) | Low | 1B(EFVP) | S | B1 | done (api 47fe83c, web a032fc2) |
| A-23 | [Privacy officer audit access](PRIV-A-23-privacy-officer-audit-grant.md) | High | Prod | M | B1 | done (api 38f88c6, web fcb5037) |
| A-24 | [Annual access review report](PRIV-A-24-annual-access-review-report.md) | Medium | Prod | M | B2 | todo |
| A-25 | [Art. 265 communications register](PRIV-A-25-art-265-communications-register.md) | Critical | Prod | M | B2 | done (api 977198f, web 6b9aabf) |
| A-26 | [Minors 14-17 contact holder](PRIV-A-26-minors-contact-holder.md) | High | Prod | L | B2 | todo |
| A-27 | [Security alerting and runbook](PRIV-A-27-security-alerting-and-incident-runbook.md) | High | Prod | M | B3 | todo |
| A-28 | [Vendor access, synthetic data only](PRIV-A-28-vendor-access-and-synthetic-data.md) | High | Prod | M | B1 checks / B3 | todo |
| A-29 | [Independent pentest](PRIV-A-29-independent-pentest.md) | High | Prod, 2 | M | B3 vendor | todo |
| A-30 | [Vendor privacy governance](PRIV-A-30-vendor-privacy-governance.md) | High | Prod | S/M | B3 vendor | todo |
| A-31 | [Certification Bureau question](PRIV-A-31-certification-bureau-question.md) | Medium | Prod | S | B3 vendor | todo |
| A-32 | [DRI art. 97 rules](PRIV-A-32-dri-art97-rules.md) | Medium | Prod | S/M | B2 | done (research; owner query pending) |
| A-40 | [Gate: desk phases](PRIV-A-40-gate-desk-phases.md) | High | 1A(EFVP) | M | B1 | done (api 38f88c6, web fcb5037) |
| A-41 | [Gate: pre-visit](PRIV-A-41-gate-previsit.md) | High | 1B(EFVP) | M | B2 | todo |
| A-42 | [Gate: portal](PRIV-A-42-gate-portal.md) | Critical | 2 | M | B3 | todo |
| A-43 | [Gate: delegation](PRIV-A-43-gate-delegation.md) | Critical | 3 | S/M | B3 | todo |
| A-44 | [Scope links, audit code display](PRIV-A-44-scope-patient-links-and-audit-code-display.md) | Critical | Prod | L | B2 (part 0 in 1B) | done (api 977198f, web 6b9aabf) |
| A-45 | [Consent re-grant after contact change](PRIV-A-45-consent-regrant-after-contact-change.md) | Critical | Prod | L | B2 (desk part B1) | done (api 977198f, web 6b9aabf) |
| A-46 | [SMTP TLS required](PRIV-A-46-smtp-tls-required.md) | High | Prod | S | B1 | done (api 47fe83c, web a032fc2) |
| A-47 | [Supported Spring Boot, dependency scan](PRIV-A-47-supported-spring-boot-and-dependency-scanning.md) | High | Prod | L | B2 | partly implemented (api b9248f8, web a125e32): waiver owners unnamed, expire 2026-12-31; CI run (acceptance 6) open |
| A-47b | [Supported Angular line, drop npm audit waivers](PRIV-A-47b-angular-supported-line.md) | High | Prod | L | B2 | todo (waivers expire 2026-12-31) |
| A-47c | [Jackson 3 migration, drop the jackson2 and H2 stop-gaps](PRIV-A-47c-jackson3-and-h2-stopgaps.md) | Medium | Prod | M | B3 | todo |
| A-48 | [Catch-all exception handler](PRIV-A-48-catch-all-exception-handler.md) | Medium | Prod | S/M | B1 | done (api 47fe83c, web a032fc2) |
| A-49 | [No silent "sent"](PRIV-A-49-no-silent-sent.md) | High | Prod | M | B1 | done (api 47fe83c, web a032fc2) |
| A-50 | [Per-clinic deployment model](PRIV-A-50-per-clinic-deployment-model.md) | Critical | Prod | S | B2 | done (api 977198f, web 6b9aabf) |
| A-51 | [Defer thread load on patient page](PRIV-A-51-defer-thread-load-on-patient-page.md) | Medium | Prod | S-M | B1 | done (api 47fe83c, web a032fc2) |
| A-52 | [DB roles and profile guard](PRIV-A-52-database-roles-and-profile-guard.md) | High | Prod | M | B1 (first) | done (api 47fe83c, web a032fc2) |
| A-53 | [Clinical validation gate](PRIV-A-53-clinical-validation-gate.md) | Critical | Prod | M | B2 | todo |
| A-54 | [Phase-0 collection notice](PRIV-A-54-phase0-collection-notice.md) | Critical | Prod | M-L | B2 | todo |
| A-55 | [Subcontractor body retention](PRIV-A-55-subcontractor-body-retention.md) | High | Prod | M | B3 | todo |

## Cross-ticket notes (from ticket writing)

- New tables from A-07, A-15, A-25, A-27 must be added to A-10's purge and file-destruction list.
- A-26 and A-54 overlap spec 1C (V9): spec 1C must reuse their columns; the spec needs a revision before 1C.
- A-40/A-42 keep `HEALTH_CARD_CAPTURE` and `PORTAL_INVITE` off for reception in production until Q1/Q8 are recorded,
  through the `privacy_gates` switches (spec r3 defaults them to "yes": the gate wins).
- A-09: the 1B blind-index key must get its own key id, or a key rotation silently changes every NAM hash.
- A-01: removing the column needs `VACUUM FULL` and backup rotation; the 1B psql gate check must be rewritten.
- Spring Boot upgrade (A-47) touches the whole suite: run it alone. Angular 17 support needs a sibling ticket.
