# PRIV-A-24 — Annual access review report (r.2 art. 6-7) with CSV export

| Field | Value |
|---|---|
| Source | EFVP action A-24 (`docs/compliance/README.md`, `efvp-produit.md` §10); risks R-05, R-18, R-60 |
| Severity / gate | Medium / Prod |
| Status | todo |
| Type | code |
| Size | M (1-2 days) |
| Depends on | **PRIV-A-02** (without complete read rows the review is meaningless — the README says so), PRIV-A-23 (page and non-admin reader), PRIV-A-27 (`NOT_STAFF` denials are not in `audit_events` today). Phase 1B for `PATIENT_SEARCHED by=HEALTH_NUMBER` and `DUPLICATE_OVERRIDDEN`. |
| Batch | B2 (report design; no owner decision) |

## Why
R-22.1 r.2 art. 6 (annual review of user categories, logging, the art. 265 register and the measures) and art. 7 (at
least yearly analysis of accesses, uses and communications) are the clinic's duty; the product must give the privacy
officer the figures in a form they can sign and keep, instead of raw log pages of 100 rows (`Paging.check` max size).

## Current state (verified in code)
- Only the raw log: `GET /api/audit` (`M/controller/AuditController.java:47-82`, 30-day default window, max 366 days,
  page size ≤ 100 via `M/controller/Paging.java:14-20`) and the per-patient log (`:33-45`). No aggregate, no CSV.
- `AuditEventDTO` (`M/Models/Dto/AuditEventDTO.java:7`) does not expose `actor_role`, though the column exists (V7,
  `M/Models/AuditEvent.java:39-41`).
- Reveal reasons are free text in `detail` (`M/controller/PatientFileController.java:67-68`) until PRIV-A-15 closes the
  list; counting "by reason" before A-15 can only count rows.
- `NOT_STAFF` denials are not written anywhere (`M/config/security/StaffAccessDeniedHandler.java:83-86`).
- Staff lifecycle actions exist: `STAFF_CREATED`, `STAFF_UPDATED`, `STAFF_DEACTIVATED`, `STAFF_REACTIVATED`,
  `STAFF_ROLE_CHANGED`, `STAFF_BOOTSTRAPPED` (`M/Enums/AuditAction.java:12-14`).
- `/api/reports/*` is already in the web allow-list (`W/app/auth.config.ts:16`); the only rule there today is
  `GET /api/reports/summary` `REPORTS_READ` (`M/config/security/AccessPolicy.java:132`).

## Change
1. **Endpoint** (same index in `AccessPolicy.RULES` and `T/security/AccessMatrix.ROWS`, directly after
   `GET /api/reports/summary`; `ADMIN_ONLY` in the matrix, `{}` on 999999 → 200):
   `GET /api/reports/access-review` — `AUDIT_READ`. Parameters `from`, `to` (ISO dates, inclusive; default the previous
   12 months; max 400 days), `format` = `json` (default) or `csv`.
2. **Content** (computed in SQL from `audit_events`, grouped, no row-level PHI; patient ids never appear):
   - `byStaff`: per `actor_sub` (staff actors only): name, last role seen (`actor_role`), distinct patients read (the
     PRIV-A-02 read actions), file views, reveals, card lookups (`PATIENT_SEARCHED` with `by=HEALTH_NUMBER`), exports
     (once A-11 exists), denials (`ACCESS_DENIED`), restriction overrides (`RESTRICTION_OVERRIDDEN`, A-07), active days.
   - `reveals`: total and counts by `reason=<CODE>` (after A-15; before it, one bucket `unclassified`).
   - `cardLookups`: total, zero-result lookups, `probedNumbers` = distinct `probe_hash` values seen ≥ 3 times (probing indicator).
   - `duplicateOverrides`: `DUPLICATE_OVERRIDDEN` by `kind`.
   - `denials`: `ACCESS_DENIED` by rule pattern (the detail holds the pattern), plus `NOT_STAFF` counts from the
     PRIV-A-27 signal rows.
   - `staffChanges`: list of created / deactivated / reactivated / role-changed / privacy-officer grant events with date,
     actor name and target staff id.
   - `linkActivity`: `LINK_OPENED`, `LINK_SUBMITTED`, `LINK_THREAD_VIEWED`, `LINK_LOOKUP_FAILED` totals (A-02).
   - `generatedAt`, `from`, `to`, `logComplete`: false when the window starts before the PRIV-A-02 migration date (the
     report says so in a banner).
3. **CSV**: one file with section headers (`section,key,value,...`), UTF-8 with BOM, `;` separator in fr-CA and `,` in
   en-CA (Excel defaults), `Content-Disposition: attachment; filename="revue-acces-<from>-<to>.csv"`, `Cache-Control:
   no-store`. No patient names or ids in the CSV.
4. **Audit**: each call writes `AUDIT_LOG_VIEWED` / `AUDIT_LOG`, detail `access-review; format=json|csv`.
5. **Performance**: one grouped query per section with the `idx_audit_actor_time` / `idx_audit_time` indexes; a 12-month
   window on 1 M rows must answer in < 5 s on PostgreSQL (measure once, note the number in the ticket).
6. **Web** (PRIV-A-23 `/privacy` page, tab « Revue annuelle »): period picker (default last 12 months), the sections as
   tables (glyph + word for flags, no colour-only), « Télécharger (CSV) », banner when `logComplete` is false, and a
   printable layout (the privacy officer signs a printout). Strings:

   | Key | fr-CA | en-CA |
   |---|---|---|
   | `review.title` | Revue annuelle des accès | Annual access review |
   | `review.period` | Période | Period |
   | `review.byStaff` | Accès par membre du personnel | Access by staff member |
   | `review.reveals` | Révélations du NAM | Health number reveals |
   | `review.cardLookups` | Recherches par carte | Card lookups |
   | `review.overrides` | Doublons forcés | Duplicate overrides |
   | `review.denials` | Accès refusés | Denied requests |
   | `review.staffChanges` | Arrivées, départs et changements de rôle | Staff created, deactivated and role changes |
   | `review.csv` | Télécharger (CSV) | Download (CSV) |
   | `review.incomplete` | Le journal ne couvre pas toutes les lectures avant le {date}. | The log does not cover all reads before {date}. |
   | `review.print` | Imprimer pour signature | Print for signature |

## Acceptance tests
1. JUnit: seed `audit_events` (test-created actors with unique subs) across two months; the JSON `byStaff` row of actor
   A has the exact distinct-patient count and reveal count; actor B absent from the window is absent.
2. `from` after `to` → 400; window of 401 days → 400.
3. `format=csv` → `text/csv`, attachment header, no-store; the body has no patient id column and none of the seeded
   patient names; fr-CA uses `;`.
4. RECEPTION / NURSE without grant → 403; NURSE with the PRIV-A-23 grant → 200.
5. Every call writes one `AUDIT_LOG_VIEWED` with detail starting `access-review`.
6. `logComplete=false` when `from` precedes the PRIV-A-02 migration's install date (read from
   `flyway_schema_history`).
7. Probing indicator: four zero-result card lookups with the same `probe_hash` → counted once in `probedNumbers`.
8. `AccessMatrixTests`, `AccessPolicyCoverageTests` green.
9. Karma: the tab renders the sections from a fixture, the CSV button requests `format=csv`, the banner shows when
   `logComplete` is false; strings fr ≠ en; 390 px without horizontal scroll (tables scroll inside their card).

## Files likely touched
New `M/controller/AccessReviewController.java`, `M/Services/AccessReviewService.java`, `M/Models/Dto/AccessReviewDTO.java`,
`M/config/security/AccessPolicy.java`, `T/security/AccessMatrix.java`, new `T/controller/AccessReviewTests.java`;
new `W/app/components/privacy/access-review/**`, `W/app/Services/Report.service.ts` (or a new `Privacy.service.ts`),
pages dictionaries.

Overlap with 1B (§11.7): **no** for the new files; `AccessPolicy.java` is a P1B-BE-0 file (append after 1B is
committed).

## Out of scope / open questions
- The art. 265 register is its own report (PRIV-A-25); this one counts accesses, not communications.
- [PO] What "unusual" means for the clinic (thresholds of PRIV-A-05) and who signs the review.
