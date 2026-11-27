# PRIV-A-40 — Go-live gate for the desk phases (spec 1A + 1B): checks and the two privacy switches

| Field | Value |
|---|---|
| Source | EFVP action A-40 (`docs/compliance/README.md`, `efvp-produit.md` §10, §9.3); risks R-60, R-61, R-62, R-63 |
| Severity / gate | High / 1A (EFVP 1A = spec r3 phases **1A + 1B**) |
| Status | implemented and lead-verified 2026-11-27 (review fixes applied, full gate green), awaiting commit |
| Type | code (gate tests + one settings resource) |
| Size | M (1-2 days) |
| Depends on | Phase 1B merged; PRIV-A-01 (no NAM mask) for check 10 |
| Batch | B1 (the switches default to the safe value, so no decision is needed to build them) |

## Why
LRSSS art. 13 (collect only what is necessary; art. 160 par. 2 fines collecting in contravention) and art. 105.
Phase 1B lets reception look up and record the NAM through a keyed blind index. The EFVP accepts this only with the
controls of §9.3 in place, and only after the clinic records two decisions: **P1** (is the NAM necessary in this
product at all) and **Q1** (may reception capture it, `HEALTH_CARD_CAPTURE`). The README's product default is "not
collected" and "granted to no role".

## Current state (verified in code)
- At HEAD (`02d00e9`) phase 1A is shipped; 1B is being built in the working tree. `DeskPatientDTO`
  (`M/Models/Dto/DeskPatientDTO.java`) documents "Never a health number and never its mask (D10)".
- Web 1A: `W/app/components/front-desk/desk-search.ts:47-49` `maybeNam` strips separators `[\s.\-\/_]` before the
  NAM-shape test (journal p1a-review fix).
- **Discrepancy**: spec r3 D9 and §29 Q1 default "Yes (1B)", and spec §11.1 grants `HEALTH_CARD_CAPTURE` to ADMIN,
  PHYSICIAN, NURSE **and RECEPTION**; the 1B working tree does so (`RolePermissions.java:22,26`). The README/EFVP
  default is "granted to no role until Q1 is recorded" and "NAM not collected until P1 is recorded". Nothing in code
  can express "not decided yet".
- NAM write paths after 1B: `PUT /api/patients/{id}/health-number` (clinical, exists at HEAD,
  `AccessPolicy.java:43`), `PUT /api/patients/{id}/health-card`, `POST /api/patients/quick` with `healthNumber`,
  `POST /api/patients/search` with `healthNumber` (spec §11.3).

## Change
1. **Privacy switches** (`privacy_gates` table, next free migration at build time; spec r3 reserves V9-V11 for 1C, 2
   and 3 — coordinate the number with the lead):
   ```sql
   CREATE TABLE privacy_gates (
     gate VARCHAR(40) PRIMARY KEY,
     enabled BOOLEAN NOT NULL DEFAULT FALSE,
     decision_ref VARCHAR(200), decided_at TIMESTAMP(6) WITH TIME ZONE,
     decided_by_sub VARCHAR(255), decided_by_name VARCHAR(255),
     CONSTRAINT privacy_gates_gate_check CHECK (gate IN ('NAM_COLLECTION', 'HEALTH_CARD_CAPTURE')));
   INSERT INTO privacy_gates (gate) VALUES ('NAM_COLLECTION'), ('HEALTH_CARD_CAPTURE');
   ```
   (PRIV-A-41/42/43 add `PREVISIT`, `PORTAL`, `PORTAL_INVITE_RECEPTION`, `DELEGATION` by re-creating the CHECK.)
   Plus audit action `PRIVACY_GATE_CHANGED` (re-create `audit_events_action_check`), resource `SETTINGS`.
2. `GET /api/settings/privacy-gates` and `PUT /api/settings/privacy-gates/{gate}` — `SETTINGS_MANAGE`; two
   `AccessPolicy` rows directly after `PUT /api/settings/retention` (`AccessPolicy.java:122`) and the same two rows at
   the same index in `T/security/AccessMatrix.ROWS`. Body `{ "enabled": true, "decisionRef": "…" }`; turning a gate
   on needs a non-blank `decisionRef` (≤ 200, not NAM-shaped) → else 400 field `decisionRef` `is required to enable a privacy gate`.
   Audit detail `gate=HEALTH_CARD_CAPTURE; on` / `off` (the reference text is stored in the gate row, not in the audit
   detail).
3. Effects, read through one `PrivacyGates` service (cached per request):
   - `NAM_COLLECTION` off → the four NAM write/lookup paths answer `409 NAM_COLLECTION_OFF`, message `Health numbers are
     not collected in this clinic` (existing numbers stay; reveal and delete keep working).
   - `HEALTH_CARD_CAPTURE` off → `StaffContextFilter` drops `PERM_HEALTH_CARD_CAPTURE` for every role and
     `MeController` lists effective permissions (`RolePermissions` itself is unchanged, so `MeControllerTests` lists
     stay; a new test covers the effective list).
   - `LocalDataSeeder` enables both with `decisionRef = "local seed"` so the 1B local script still works.
4. Web: Settings › Confidentialité card (`W/app/components/settings/privacy-gates/`), ADMIN only: two rows, glyph +
   word status (« ✓ Activé » / "✓ On", « — Désactivé » / "— Off"), reference field, decided-by and date. Labels: fr
   « Recueillir le NAM dans le produit (décision P1) » / en "Record the health-card number in the product (decision
   P1)"; fr « L'accueil peut lire et inscrire la carte (décision Q1) » / en "Reception can read and record the card
   (decision Q1)"; field « Référence de la décision » / "Decision reference". Desk: a NAM-shaped entry while
   `NAM_COLLECTION_OFF` clears the box and shows « La clinique ne recueille pas le NAM. Cherchez par nom. » / "This
   clinic does not record health numbers. Search by name." `error.code.NAM_COLLECTION_OFF` same sentence.

## Acceptance tests (each automated; the gate passes when all are green)
1. **No NAM in desk DTOs** — `T/security/DeskDtoNoNamTests`: reflection over every record in `M/Models/Dto` whose name
   starts with `Desk`, `Arrival`, `PatientMatch`, `TodayAppointment`, `Card`, `WalkIn`, `QuickPatientResponse`,
   `PatientSearchResponse`, `HealthCardResponse`, `DuplicateFlag` (recursing into component types of that package):
   no component name matches `(?i).*(healthnumber|nam$|masked|ramq).*`. Plus 1B's `DeskRedactionTests` (raw JSON, all
   roles) green.
2. **POST only, no-store** — `GET /api/patients/search` for every role answers 403 (deny-by-default) and never 200;
   `POST /api/patients/search`, `POST /api/patients/quick`, `PUT`/`DELETE …/health-card` responses carry
   `Cache-Control: no-store`.
3. **toString** — `T/security/RequestToStringTests`: every record in `M/Models/Dto` with a component whose name contains
   `healthNumber` is instantiated by reflection with `ZZZZ99999999` in that component; `toString()` does not contain it.
4. **120 lookups/h** — YAML test: `aftercare.desk.card-lookups-per-hour = 120` in `R/application.yml`; 1B's
   `PatientSearchTests` 121st lookup → 429 with `Retry-After` stays green.
5. **Batched list audit** — a search returning 3 patients calls `AuditService.recordAccessBatch` exactly once
   (Mockito spy) and writes 3 rows; `recordAccess` is not called per row.
6. **Box cleared on send** — Karma: after a NAM-shaped entry, `#arrival-box` value is `''` before
   `HttpTestingController.expectOne('/api/patients/search')` is flushed (1B FE-A test kept as gate test).
7. **No NAM in `?q=`** — Karma on the patients page and the Arrivals no-match link with `TREM68541212`,
   `TREM 6854 1212`, `TREM 68 54 12 12`, `trem.6854.1212`, `TREM-6854-1212`: `Location.path()` and every
   `router.navigate*` argument never contain the digits.
8. **Capture granted to no role until Q1** — fresh DB (migration defaults): `/api/me` for all four roles lacks
   `HEALTH_CARD_CAPTURE`; RECEPTION `PUT …/health-card` → 403; `PUT …/privacy-gates/HEALTH_CARD_CAPTURE` with
   `enabled: true` and no `decisionRef` → 400; with one → 200, `/api/me` RECEPTION now lists it, one
   `PRIVACY_GATE_CHANGED` row; RECEPTION calling the PUT → 403.
9. **NAM not collected until P1** — gate off: clinical `PUT …/health-number`, `PUT …/health-card`, `POST …/quick` with
   `healthNumber`, `POST …/search` with `healthNumber` → 409 `NAM_COLLECTION_OFF`, no row changed, no
   `health_number_hash` written; `POST …/quick` without NAM → 201.
10. **Logs and DB** (lead, live 1B script §11.8): `grep -E '[A-Z]{4} ?[0-9]{4} ?[0-9]{4}'` on the API log → 0 lines;
    `psql -c "select count(*) from patients where health_number_masked ~ '[A-Za-z0-9]'"` → 0 once PRIV-A-01 has
    shipped (the spec r3 shortened mask is **not** acceptable, A-01).
11. `MigrationTests` list updated; `AccessPolicyCoverageTests` green; Karma + `i18n:check` 0.

## Files likely touched
`R/db/migration/common/V{next}__privacy_gates.sql`, `T/migration/MigrationTests.java`, `M/Models/PrivacyGate.java`,
`M/Repositories/PrivacyGateRepository.java`, `M/Services/PrivacyGates.java`, `M/controller/PrivacyGateController.java`,
`M/Enums/AuditAction.java`, `M/config/security/AccessPolicy.java`, `StaffContextFilter.java`, `M/controller/MeController.java`,
`PatientDeskController`/`HealthCardService`/`PatientFileService` (1B files: the 409 check), `M/config/LocalDataSeeder.java`,
tests listed above; web `W/app/components/settings/privacy-gates/*`, settings module, `front-desk` box handling,
`api-errors.ts`, dictionaries.
**1B overlap: yes** — every 1B BE-A desk service file, `LocalDataSeeder` (P1B-BE-D), `AccessPolicy`/`AccessMatrix`
(P1B-BE-0), web front-desk module (P1B-FE-A) and `api-errors.ts` (P1B-FE-0). Build after the 1B merge.

## Out of scope / open questions
- **Privacy officer**: P1 and Q1 themselves (the product only records that they were taken and by whom).
- **Owner**: the spec r3 default "Q1 = yes" is overridden in production by this gate; the local seed keeps it on.
- Paging the reception patient list (PRIV-A-03) and the unaudited reads (PRIV-A-02) are separate tickets.

## Wave-2 contract delivered (w2-contract, 2026-11-27)
- DONE: V9 table `privacy_gates` (both rows OFF) + CHECK; `PrivacyGateKey`, `PrivacyGate`, `PrivacyGateRepository`, `PrivacyGates.isEnabled/all` (no cache, no write side), DTOs, **501 stubs** `GET /api/settings/privacy-gates` and `PUT /api/settings/privacy-gates/{gate}` in `PrivacyGateController` with their rows right after `PUT /api/settings/retention` (policy and matrix), `PRIVACY_GATE_CHANGED` / `SETTINGS`; web `PrivacyGate` model, `PrivacyGateService`, keys `settings.gates.*`, `fd.namCollectionOff`, `error.code.NAM_COLLECTION_OFF`, `FIELD_MESSAGE_KEYS` row for `decisionRef`.
- NOT done on purpose: no behaviour yet. `StaffContextFilter` still gives `HEALTH_CARD_CAPTURE` to every role by `RolePermissions`, so the 1B suites and the matrix stay green; the A-40 package adds the gate effect there and in `MeController`, adjusts the tests that assume capture (AccessMatrix rows for `health-card` use ALL today), and makes `LocalDataSeeder` enable both gates.

## Implemented (w2-po, 2026-11-27)
- Where the gates bite: `PrivacyGates.enforced()` = deployed profile (dev, qa, staging, prod) or no environment profile or `aftercare.privacy-gates.enforce=true`. In `local` and `test` both gates read as open (the desk works as before; the test suite runs under `test`). Decision: the ticket's acceptance 8/9 assume a fresh DB bites, but the whole 1B suite and the local scripts need the desk to work with the migration defaults, so the gate tests run in a context with `aftercare.privacy-gates.enforce=true`. `LocalDataSeeder` also switches both rows on (`decisionRef = "local seed"`) so the settings card shows them as on locally.
- Effects: `StaffContextFilter` and `MeController` use `PrivacyGates.permissions` (no `HEALTH_CARD_CAPTURE` for any role while Q1 is off); 409 `NAM_COLLECTION_OFF` ("Health numbers are not collected in this clinic") is thrown in the controllers, before any rate-limit token or lookup, for `PUT …/health-number`, `PUT …/health-card` (any body, including expiry/seen: the card endpoint records the card), `POST …/quick` and `POST …/search` carrying a `healthNumber`. Reveal, clear and `DELETE …/health-card` keep working. Order for reception with both gates off: the NAM paths answer 409 first (quick/search), the card endpoint answers 403 (no permission); both are mapped to fr-CA/en-CA text.
- `GET/PUT /api/settings/privacy-gates` (list in enum order: P1 then Q1; PUT needs `decisionRef` to enable: non-blank, at most 200, not NAM-shaped on the raw text; stamps decided at/by name, audit `PRIVACY_GATE_CHANGED` detail `gate=X; on|off`, resource `SETTINGS`; turning off keeps the earlier reference as history; the decider's login is never returned; unknown gate = 404).
- Per-request cache in a request attribute (cleared by a change); a missing row counts as off.
- Web: card « Confidentialité » (`components/settings/privacy-gates`) in the Clinic tab of Settings (ADMIN-only page), label + « ✓ Activé » / « — Désactivé » (glyph is part of the dictionary text), reference field, « Activer » / « Désactiver », decided by/date, field error from `decisionRef`; desk: 409 NAM_COLLECTION_OFF on a card search or attach drops the number held in memory (Enter cannot resend it) and shows `fd.namCollectionOff`.
- Tests run: `security/PrivacyGateTests` (6: acceptance 8, 9, validation, audit, order, 404, reveal/delete kept, both on), `Services/PrivacyGatesEnforcementTests` (5), `LocalProfileTests.theSeedSwitchesBothPrivacyGatesOn`, Karma `privacy-gates.component.spec`, arrivals spec (409 case), settings spec.
- Acceptance 1 to 5 added in `security/DeskGateTests` (no NAM component in any desk DTO family, found by reflection on the class path; POST-only lookups with `no-store` on search, quick, health-card PUT/DELETE; request/reveal `toString` never prints a number; `aftercare.desk.card-lookups-per-hour` is 120 in the main yml, read with `YamlPropertySourceLoader`) and `security/DeskBatchAuditSpyTests` (a 3-patient search = one `recordAccessBatch` call, 3 rows, no per-row `recordAccess`). Deviation from item 2: `GET /api/patients/search` is NOT 403 for every role (the rule `GET /api/patients/*` matches and the id-only handler answers a non-200), so the test pins "never 200"; the 121st-lookup 429 stays in 1B's tests. Items 6 and 7 are the existing 1B Karma specs (arrivals: box empty before the POST is answered; patients page and Arrivals no-match link with the NAM variants never reach the URL).
- NOT run: acceptance 10 (live log and psql grep, the lead's step); no Playwright screenshots of the new card.

## Review fixes (lead, 2026-11-27)

- `aftercare.privacy-gates.enforce` may only FORCE enforcement on: `false` (or any non-boolean) fails startup in dev/qa/staging/prod or with no/many profiles, and changes nothing in local/test (`PrivacyGatesEnforcementTests.theOverrideCanOnlyForceEnforcementOn`).
- `decisionRef` refuses only a structurally valid number (`HealthNumbers.containsValidHealthNumber`), so « Décision 2026-11-27 » is accepted.
- A PUT that does not change the state is a no-op (no row, no audit, the reference of the opening decision is kept); an enable writes `gate=…; on; ref=<reference>` so the history survives off/on (`PrivacyGateTests.anHonestReferenceWithADateIsAcceptedAndASameStatePutIsANoOp`).
- Web: the shown reference uses its own key with the colon in the dictionary (`settings.gates.refShown`).
