# PRIV-A-23 — Let the privacy officer read the audit log without being an administrator

| Field | Value |
|---|---|
| Source | EFVP action A-23 (`docs/compliance/README.md`, `efvp-produit.md` §10); risk R-05 |
| Severity / gate | High / Prod |
| Status | implemented and lead-verified 2026-11-27 (review fixes applied, full gate green), awaiting commit |
| Type | code |
| Size | M (1-2 days) |
| Depends on | Phase 1B merged (`MeControllerTests`, `StaffContextFilter` neighbours, fixtures). PRIV-A-24, A-25 and A-27 put their screens on the page created here. |
| Batch | B1 (no owner decision; the person is named by the clinic in the annex) |

## Why
LRSSS art. 105 makes the clinic's *personne responsable de la protection des renseignements* answerable for the
governance policy, and r.2 art. 6-7 require an annual review of accesses. Today only ADMIN holds `AUDIT_READ`, so the
privacy officer must be made a full administrator (staff management, settings, NAM reveal, patient deletion) to review
the log — far more access than needed (art. 13 by analogy, R-05), or the review is done by the people it should check.

## Current state (verified in code)
- `M/Enums/Permission.java:4-10`: `AUDIT_READ` exists. `M/config/security/RolePermissions.java:19-28`: only ADMIN has
  it (`EnumSet.allOf`); roles are the fixed `AccessRole` enum (ADMIN, PHYSICIAN, NURSE, RECEPTION).
- Permissions are computed from the role only, in two places: `M/config/security/StaffContextFilter.java:47`
  (`RolePermissions.ordered(p.accessRole())` → `PERM_*` authorities) and `M/controller/MeController.java:50-53`
  (`/api/me` permissions list).
- `M/Models/StaffMember.java` has no per-person grant column; `StaffDTO` / `StaffRequest` carry `accessRole` only
  (`M/Models/Dto/StaffDTO.java:7`, `StaffRequest.java:7`); role changes are audited `STAFF_ROLE_CHANGED`
  (`M/Services/StaffService.java:88`).
- `AUDIT_READ` endpoints: `GET /api/patients/*/audit`, `GET /api/audit` (`M/config/security/AccessPolicy.java:114-115`).
- Web: the clinic-wide access log is a tab of Settings (`W/app/components/settings/settings.component.ts:12-15`,
  `settings.component.html:60-61`), and the Settings route requires `SETTINGS_MANAGE`
  (`W/app/components/pages.module.ts:25`), so a non-admin holding `AUDIT_READ` could not reach it. The patient-file audit
  tab is gated by `AUDIT_READ` (`W/app/components/patient-detail/patient-detail.component.ts:46`).

## Change
Decision for the build (safe, smallest): a **per-person additive grant**, not a fifth role, so the privacy officer can
also be a nurse or a receptionist with their normal work permissions.

1. **Migration** (next free V-number at build time; V7 exists, 1B adds V8):
   `ALTER TABLE staff_members ADD COLUMN privacy_officer BOOLEAN DEFAULT FALSE NOT NULL;`
2. **Model/DTO**: `StaffMember.privacyOfficer`; `StaffDTO` and `StaffRequest` gain `boolean privacyOfficer` (appended;
   absent in a request = false is **not** assumed on update: `null` keeps the stored value); `StaffPrincipal` gains
   `boolean privacyOfficer` (keep the `toString` redaction).
3. **Effective permissions** `RolePermissions.effective(AccessRole role, boolean privacyOfficer)` = the role's set plus
   `AUDIT_READ` (and `RESTRICTION_MANAGE` once PRIV-A-07 adds it) when `privacyOfficer`, returned in `Permission`
   declaration order. Used by `StaffContextFilter` and `MeController` (replace both `ordered(...)` calls).
4. **StaffService**: only `STAFF_MANAGE` changes the flag (existing `PUT /api/staff/*` row, no new endpoint); a change
   writes `STAFF_ROLE_CHANGED`, detail `privacyOfficer=on|off` (no CHECK change). A deactivated privacy officer loses it
   with the login as today.
5. **Web**
   - Staff directory form: checkbox « Personne responsable de la protection des renseignements » with help text; staff
     list shows the neutral chip « Resp. vie privée ».
   - New page `/privacy` (`pages.module.ts`, `canActivate: [permissionGuard]`, `data: { permission: 'AUDIT_READ',
     title: 'page.privacy' }`) with tabs « Journal d'accès » (the existing `app-access-log`, moved from Settings; the
     Settings tab becomes a link to `/privacy` for admins), and the slots for PRIV-A-24 « Revue annuelle », PRIV-A-25
     « Registre des communications », PRIV-A-05/27 « Signaux ».
   - Shell nav item « Vie privée » (`W/app/shell/shell.component.ts` nav list, `permission: 'AUDIT_READ'`, existing icon `shield`).
   - No API allow-list change (`/audit` and `/patients/*` are already in `W/app/auth.config.ts`).
   - Strings:

     | Key | fr-CA | en-CA |
     |---|---|---|
     | `page.privacy` | Vie privée | Privacy |
     | `shell.nav.privacy` | Vie privée | Privacy |
     | `staff.privacyOfficer` | Personne responsable de la protection des renseignements | Person in charge of the protection of information |
     | `staff.privacyOfficer.help` | Donne accès au journal d'accès et aux rapports de vie privée, sans les autres droits d'administration. | Gives access to the access log and privacy reports, without the other administrator rights. |
     | `staff.chip.privacyOfficer` | Resp. vie privée | Privacy officer |
     | `privacy.tab.log` | Journal d'accès | Access log |
     | `settings.access.moved` | Le journal d'accès est maintenant dans Vie privée. | The access log is now under Privacy. |

## Acceptance tests
1. JUnit: a NURSE staff member with `privacyOfficer=true` → `GET /api/audit` 200, `GET /api/patients/{id}/audit` 200,
   `GET /api/staff` unchanged (has `STAFF_READ`), `POST /api/staff` 403, `PUT /api/settings/clinic` 403,
   `DELETE /api/patients/{id}` 403.
2. Same NURSE with the flag off → `GET /api/audit` 403 (next request, no restart: roles are re-read per request).
3. `/api/me` for that NURSE lists the clinical permissions plus `AUDIT_READ` in declaration order (`MeControllerTests`
   gains a `CLINICAL_PLUS_AUDIT` list; the three existing lists unchanged).
4. RECEPTION with the flag → `AUDIT_READ` only added; `CLINICAL_READ` still absent; `…/medical` still 403.
5. `PUT /api/staff/{id}` with `privacyOfficer` by a NURSE → 403; by ADMIN → 200 and one `STAFF_ROLE_CHANGED` row with
   detail `privacyOfficer=on`; a request without the field keeps the value.
6. `MigrationTests`: column exists, default false for existing rows.
7. Karma: the nav item and `/privacy` route show for `AUDIT_READ` only; a NURSE fixture with `AUDIT_READ` reaches
   `/privacy` but `/settings` redirects to `/forbidden`; the staff form sends `privacyOfficer`.
8. Role-matrix grid (`W/app/testing/role-matrix.spec.ts`) unchanged per role; a new spec covers the additive grant.

## Files likely touched
`M/Models/StaffMember.java`, `M/Models/Dto/StaffDTO.java`, `StaffRequest.java`, `M/config/security/StaffPrincipal.java`,
`RolePermissions.java`, `StaffContextFilter.java`, `M/controller/MeController.java`, `M/Services/StaffService.java`,
`StaffAccessService.java` (`principal`), `R/db/migration/common/V{next}__privacy_officer.sql`,
`T/security/MeControllerTests.java`, `T/security/StaffRbacTests.java`, `T/controller/StaffControllerTests.java`,
`T/migration/MigrationTests.java`; `W/app/components/settings/**`, new `W/app/components/privacy/**`,
`W/app/components/pages.module.ts`, `W/app/shell/shell.component.ts`, `W/app/models/staff.model.ts`, `W/app/testing/fixtures.ts`, dictionaries (pages + core).

Overlap with 1B (§11.7): **yes, small** — `T/security/MeControllerTests.java` and `RolePermissions.java` (P1B-BE-0 adds
`HEALTH_CARD_CAPTURE`), `W/app/testing/fixtures.ts` and `role-matrix.spec.ts` (P1B-FE-0). Start after 1B.

## Out of scope / open questions
- [PO] Whether the privacy officer should also see NAM reveal *reasons* in clear (they do, through the log) and
  whether two people may hold the grant (build allows any number).
- [owner] A separate AUDITOR role instead of the flag: not built; the flag can be mapped to one later without data loss.

## Wave-2 contract delivered (w2-contract, 2026-11-27)
- DONE: V9 `staff_members.privacy_officer`; `StaffMember.privacyOfficer`; `StaffPrincipal.privacyOfficer` (last component); `StaffDTO.privacyOfficer` (filled), `StaffRequest.Boolean privacyOfficer` (**not yet persisted**); `RolePermissions.effective(role, flag)` used by `StaffContextFilter` and `MeController` (unit-tested); no new `Permission` value (A-07 adds `RESTRICTION_MANAGE` to `effective`); web `Staff.privacyOfficer`, `StaffRequest.privacyOfficer`, fixture, lazy `/privacy` route (`AUDIT_READ`) with `PrivacyComponent` hosting `app-access-log` (the log is still ALSO in Settings), keys `page.privacy`, `shell.nav.privacy`, `staff.privacyOfficer*`, `staff.chip.privacyOfficer`, `privacy.*`, `settings.access.moved`; `i18n-check.mjs` maps `components/privacy` to the pages scope.
- LEFT: StaffService persistence + `STAFF_ROLE_CHANGED privacyOfficer=on|off`, staff form and chip, nav item, moving the tab out of Settings, tests (`MeControllerTests` list, `StaffRbacTests`, role-matrix additive spec).

## Implemented (w2-po, 2026-11-27)
- Backend: `StaffService` persists `privacyOfficer` (create: absent = false; update: `null` keeps the stored value), one `STAFF_ROLE_CHANGED` row with detail `privacyOfficer=on|off` per real change (also on create with the flag on), no row when the value is unchanged. `PrivacyGates.permissions` wraps `RolePermissions.effective` for the filter and `/api/me`. Tests: `security/PrivacyOfficerTests` (acceptance 1, 2, 4, 5 + create + deactivate), `RolePermissionsEffectiveTests` (contract), `MeControllerTests` unchanged (the additive list is asserted in `PrivacyOfficerTests`), `MigrationTests` (acceptance 6, contract).
- Web: staff form checkbox + help, neutral chip « Resp. vie privée » (`privacyOfficerChip()`; the key lives in the core dictionary because chips render in the shared component), nav item « Vie privée » (`AUDIT_READ`, icon `shield`), Settings « Journal des accès » tab now says it moved and links to `/privacy` (the log is no longer rendered in Settings), specs: staff directory, shell, settings, `auth/privacy-officer.spec.ts` (guards + additive grant), pseudo/fr-ui specs.
- Deviation: the role-matrix grid file `testing/role-matrix.spec.ts` is untouched; the additive spec is the new `auth/privacy-officer.spec.ts`.
- Not built here (other tickets): the slots for A-24/A-25/A-05/A-27 (the page has one tab).

## Review fixes (lead, 2026-11-27)

- /privacy access log under 600 px: each event is a stacked tile (label above value, `--g-tile`, nothing truncated) via `.audit-table--stack` in `views.css`; the patient-file audit tab is unchanged. Native date inputs still follow the browser locale (known, web CLAUDE.md).
