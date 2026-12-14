# PRIV-A-47b — Move the web app to a supported Angular line and drop the npm audit waivers

| Field | Value |
|---|---|
| Source | EFVP action A-47 (sibling of `PRIV-A-47`), risk R-48; LRSSS art. 105 al. 2 par. 5 (schedule for updating technology products) |
| Severity / gate | High / Prod |
| Status | todo (drafted by the PRIV-A-47 web pass; the lead curates) |
| Type | code (build, framework upgrade) |
| Size | L (> 2 days: several major steps, 1583 specs, bundle budget, live check) |
| Depends on | PRIV-A-47 web CI merged (the audit gate shows when the waivers can go); owner decision on the target line |
| Batch | B2, run alone (touches the whole web suite) |

## Why
`npm audit --omit=dev` on `fe-aftercare-web` (run 2026-12-02) reports 8 vulnerabilities, 4 High (`@angular/core`,
`common`, `compiler`, `router`), 17 High advisories counted per package and advisory. Every one is reported for
versions up to 19.2.25 or lower; the only fix npm offers is `npm audit fix --force`, a breaking jump of several
majors. Angular 17 reached end of life on 2025-05-15 (endoflife.date, opened 2026-12-02), so no 17.x fix will come.
`PRIV-A-47` keeps CI honest with expiring waivers (`docs/security/dependency-waivers.md` in the web repo, at most 30
days each, all granted 2026-12-02 and expiring 2026-12-31); this ticket removes the cause.

## Current state (verified)
- `package.json`: Angular `^17.1.0`, installed 17.3.0; TypeScript `~5.3.2`, Zone.js `~0.14.3`, `@auth0/auth0-angular ^2.2.3`,
  `@angular-devkit/build-angular ^17.1.2` (webpack-based `application` builder in use, see `angular.json`).
- Supported lines on 2026-12-02 (endoflife.date): Angular 22 (released 2026-06-03, supported to 2028-06-30) and 21
  (to 2027-06-30). Angular 20 ended 2026-11-28, 19 ended 2026-05-19.
- Initial bundle 630.37 kB of the 650 kB warning budget; 1583 Karma specs; `npm run i18n:check` 0 findings.
- The advisories concern SSR, hydration, `HttpTransferCache`, Angular i18n attributes, and a few template or router
  cases. The waiver reasons say which of those this app does not use (grep of `src`); some are marked "not proven
  absent". Do not read the waivers as proof of safety.

## Change
1. Pick the target (proposal: the newest line with at least 12 months of support left, today Angular 22; confirm on
   endoflife.date and angular.dev on the build date). Pin exact versions in the commit.
2. Step through the majors with `ng update` one at a time (17 to 18 to ... to the target), each step green on its
   own: `npm run build` (read the budget text, not the exit code), `npm run i18n:check`, full Karma.
3. Check the pieces most likely to break: `@auth0/auth0-angular` compatibility range, TypeScript and Zone.js ranges,
   the `provideAuth0` / `Auth0StaffAuth` token flow, `fileReplacements` for the development auth providers, the
   in-house i18n typed keys (`strictTemplates`), the Karma launcher config (`karma.ci.conf.js`).
4. Delete every row of `docs/security/dependency-waivers.md` whose advisory is gone (the gate fails on stale rows, so
   this is enforced, not optional). Keep the 650 kB budget.

## Acceptance tests
1. `npm run audit:gate` passes with an empty waiver table.
2. `npm audit --omit=dev --audit-level=high` exits 0.
3. Full Karma count is at least 1583 (report the count), `npm run i18n:check` reports 0 findings, the build has no
   budget warning (Initial total under 650 kB).
4. Live (lead): staff login through Auth0 and the dev identity both work; Arrivals, Patients, patient file, `/privacy`
   and the `/q/{code}` patient page load in fr-CA and en-CA at 1440 and 390 px.

## Files likely touched
`package.json`, `package-lock.json`, `angular.json`, `tsconfig*.json`, `karma.ci.conf.js`, whatever `ng update`
migrations rewrite, `docs/security/dependency-waivers.md`.

## Out of scope / open questions
- Owner: which line to target and when; the waivers expire 2026-12-31, so this ticket is due before then or each
  waiver needs a fresh row with a fresh reason.
- Bringing back SSR or hydration is not planned; if it ever is, review the SSR-related advisories first.
