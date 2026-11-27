# PRIV-A-04 — Staff session: real idle logout, enforced MFA, short tokens

| Field | Value |
|---|---|
| Source | EFVP action A-04 (`docs/compliance/README.md`, `efvp-produit.md` §10, §8.1 "Authentification du personnel"); risks R-07, R-08, R-09; web journal [auth] |
| Severity / gate | Critical / Prod |
| Status | todo |
| Type | code (API + web) + config (Auth0 tenant) + ops-doc |
| Size | L (> 2 days) |
| Depends on | Phase 1B merged (shared files); ops: Auth0 tenant settings and the post-login Action (item 9) |
| Batch | B2 (code buildable now with safe defaults; the tenant part is B3 ops) |

Phase labels: EFVP "1A" = spec r3 1A + 1B. Lines: API HEAD `02d00e9`, web HEAD `d721714`.

## Why
LRSSS art. 105 al. 2 par. 3° (security measures) and r.2 art. 6. Staff account takeover is the top-ranked risk
(R-07, 12 → 4): MFA is not enforced by the product, and closing the tab is not a logout. A shared front-desk
workstation left open lets the next person read files under someone else's name, which also falsifies the audit
trail (R-08).

## Current state (verified in code)
- Web: `W/app/auth/staff-auth.providers.ts:9-16` — `provideAuth0` with defaults (in-memory token cache, no refresh
  tokens, no `max_age`). `W/app/auth/auth0-staff-auth.ts:31-33` `getAccessToken()` =
  `getAccessTokenSilently()`, which re-mints a token from the Auth0 session cookie after a reload or in a new tab;
  `logout()` (`:27-29`) is a full Auth0 logout but only runs on click (`W/app/shell/shell.component.html:56`).
- No idle timer for the staff app. The only one is the Arrivals mask: `W/app/components/front-desk/fd-idle.ts:2`
  `FD_IDLE_MS = 5 min`, used in `arrivals.component.ts:81`; it hides the list, it does not end the session.
- API: `M/config/SecurityConfig.java:115-130` validates issuer and audience only. `M/config/security/StaffContextFilter.java:35-57`
  grants staff authorities to any valid token whose subject is an active member; no `amr` / `auth_time` check.
  `StaffAccessService.resolve` can **bootstrap the first ADMIN** from `BOOTSTRAP_ADMIN_SUB` (`:66-70`) — today also
  without MFA.
- `M/controller/MeController.java:43-48` answers `NOT_STAFF`; `M/config/security/StaffAccessDeniedHandler.java:83-86`
  writes `NOT_STAFF` unaudited. No `MFA_REQUIRED` code exists (`W/app/i18n/api-errors.ts:8-34`).
- `M/Models/Dto/MeDTO.java:11-12` has no session setting.
- Desk invariant (spec r3, API journal): code never moves focus out of `#arrival-box`.

## Change
### API
1. Properties (`M/config/StaffSessionProperties.java`, registered in `PropertiesConfig`):
   `aftercare.security.require-mfa: ${AUTH_REQUIRE_MFA:true}`, `mfa-claim: ${AUTH_MFA_CLAIM:https://aftercare/amr}`,
   `auth-time-claim: ${AUTH_TIME_CLAIM:https://aftercare/auth_time}`, `max-auth-age: ${AUTH_MAX_AGE:PT12H}`,
   `staff-idle-minutes: ${STAFF_IDLE_MINUTES:10}`. `require-mfa: false` in `application-local.yml` and
   `src/test/resources/application.yml`. Startup fails when `staff-idle-minutes` is outside 5-60, and when deployed
   (`DeploymentProfiles.isDeployed`) with `require-mfa=false` unless `AUTH_MFA_WAIVER_REF` (reference of the clinic's
   written risk acceptance) is set — then one WARN line per start.
2. `M/config/security/MfaPolicy` (pure): `check(Jwt, Instant now)` → `OK | MFA_MISSING | AUTH_TOO_OLD`. MFA present
   when the claim is a string `mfa` or a list containing `mfa`. `auth_time` (epoch seconds) missing or older than
   `max-auth-age` → `AUTH_TOO_OLD` (fail closed; `max-auth-age = PT0S` disables the age check).
3. `StaffContextFilter`: when `require-mfa` and the check is not `OK`, give no authorities, set request attribute
   `StaffPrincipal.SESSION_PROBLEM` and **do not call** `staffAccess.resolve` (so no bootstrap without MFA).
   `StaffAccessDeniedHandler.handle` and `MeController.requireStaff`: with that attribute answer 403
   `MFA_REQUIRED` "Sign in again with two-step verification" or `REAUTH_REQUIRED` "Your sign-in is too old; sign in
   again", audited once per minute per subject as `ACCESS_DENIED` with detail `reason=mfa` / `reason=auth-age`
   (existing throttle). No new endpoint, no `AccessPolicy` row.
4. `MeDTO` appends `int idleTimeoutMinutes` (last component).
5. `DevTokenController`: dev tokens carry the MFA claim `["mfa"]` and `auth_time = now`; `?mfa=false` omits the claim
   (to exercise `MFA_REQUIRED` locally with `AUTH_REQUIRE_MFA=true`).

### Web
6. `W/app/auth/staff-idle.service.ts`, started by `ShellComponent` once `/api/me` is loaded (timeout =
   `idleTimeoutMinutes`, fallback 10). Activity = `keydown`, `pointerdown`, `wheel`, `touchstart` (capture phase,
   passive). Tabs share activity through `BroadcastChannel('aftercare-staff-activity')` — no browser storage.
7. 60 s before the timeout: a live banner in the shell (`role="status"`, `aria-live="assertive"`, glass token surface,
   no colour-only status) — fr « Inactivité : vous serez déconnecté(e) dans 60 secondes. Appuyez sur une touche pour
   rester connecté(e). » / en "Inactive: you will be signed out in 60 seconds. Press any key to stay signed in." It
   **never takes focus** (desk invariant); any activity hides it.
8. At the timeout: `StaffAuth.logoutForIdle()` (new abstract method). `Auth0StaffAuth`: `auth.logout({ logoutParams:
   { returnTo: window.location.origin + '/signed-out' } })` — the full Auth0 logout that ends the tenant session
   (never `openUrl: false` alone). `DevStaffAuth`: forget the dev token and identity, navigate to `/signed-out`. The
   tab broadcasts `logout`; other tabs navigate to `/signed-out` without a second Auth0 call. `Permissions.reset()`.
   New public route `/signed-out` (`W/app/shared/signed-out/`): title « Session fermée » / "Signed out"; text « Votre
   session a été fermée après une période d'inactivité. Reconnectez-vous pour continuer. » / "Your session was closed
   after a period of inactivity. Sign in again to continue."; button « Se connecter » / "Sign in".
9. `W/app/auth/forbidden.interceptor.ts:24`: `MFA_REQUIRED` / `REAUTH_REQUIRED` → `/signed-out?reason=mfa|reauth`
   with fr « Votre connexion doit utiliser la vérification en deux étapes. Reconnectez-vous. » / en "Your sign-in
   must use two-step verification. Sign in again." and fr « Votre connexion est trop ancienne. Reconnectez-vous. » /
   en "Your sign-in is too old. Sign in again."; the button calls `login()` with `authorizationParams.prompt = 'login'`.
   `api-errors.ts` gains both codes.

### Auth0 tenant (ops, `docs/deployment/auth0-tenant.md`)
10. Post-login Action, source in `docs/deployment/auth0/post-login-mfa.js`: require MFA on every login
    (`api.multifactor.enable('any', { allowRememberBrowser: false })`); set access-token claims
    `https://aftercare/amr` (`['mfa']` when `event.authentication.methods` contains a method named `mfa`) and
    `https://aftercare/auth_time` (authentication time of the session). **Confirm the exact `event` field names in the
    Auth0 Actions reference at build time.**
11. Tenant settings: idle session lifetime = `STAFF_IDLE_MINUTES`; maximum session lifetime 12 h; API access-token
    lifetime ≤ 3600 s, including "for browser flows"; refresh tokens stay off (if turned on: rotation, absolute
    lifetime ≤ 12 h, and PRIV-A-18 adds `worker-src blob:`); brute-force protection and breached-password detection
    on; Allowed Logout URLs include `https://<web>/signed-out`. A checklist with the date and who set each value.

## Acceptance tests
1. `MfaPolicyTests`: `["pwd","mfa"]` → OK; `"mfa"` → OK; `["pwd"]` / missing → `MFA_MISSING`; `auth_time` now−13 h →
   `AUTH_TOO_OLD`; missing `auth_time` → `AUTH_TOO_OLD`; `max-auth-age=PT0S` ignores age; `require-mfa=false` → OK.
2. Integration (`@TestPropertySource(properties = "aftercare.security.require-mfa=true")`, test `JwtDecoder`): token
   without the claim → `GET /api/patients` 403 `MFA_REQUIRED`, `GET /api/me` 403 `MFA_REQUIRED`; with it → 200; too
   old → `REAUTH_REQUIRED`; `BOOTSTRAP_ADMIN_SUB` token without MFA → no `staff_members` row created; one
   `ACCESS_DENIED` row with `reason=mfa` for two calls within a minute.
3. Startup: deployed + `AUTH_REQUIRE_MFA=false` without waiver → fails; with waiver → starts with one WARN;
   `STAFF_IDLE_MINUTES=4` and `=61` → fail.
4. `MeControllerTests`: `idleTimeoutMinutes = 10` by default.
5. Karma (`fakeAsync`): no activity 9 min → banner text exact in fr and en; a key at 9 min 30 s → banner gone, no
   logout; 10 min idle → `logoutForIdle` called once; with `#arrival-box` focused, `document.activeElement` is
   unchanged when the banner appears; a mocked `BroadcastChannel` message resets the timer; a `logout` message
   navigates to `/signed-out` without calling Auth0.
6. `auth0-staff-auth.spec.ts`: `logoutForIdle` calls `AuthService.logout` with `returnTo` = origin + `/signed-out`
   and without `openUrl: false`.
7. `forbidden.interceptor.spec.ts`: 403 `MFA_REQUIRED` → `/signed-out?reason=mfa`; `NOT_STAFF` unchanged.
8. Playwright (production build, mocked API per the FE journal): `page.clock` → 10 min idle → URL `/signed-out`;
   screenshots 1440×900 and 390×844 of the banner and the page in both languages; `npm run i18n:check` 0; budget text.
9. Ops (staging tenant, recorded in `auth0-tenant.md`): after an idle logout, reloading `/` shows the Auth0 login page
   (no silent token); a login without a second factor gets `MFA_REQUIRED` from the API; decoded access token shows
   `exp − iat ≤ 3600`.

## Files likely touched
API: `R/application.yml`, `R/application-local.yml`, `src/test/resources/application.yml`,
`M/config/StaffSessionProperties.java` (new), `M/config/PropertiesConfig.java`, `M/config/security/MfaPolicy.java`
(new), `StaffContextFilter.java`, `StaffAccessDeniedHandler.java`, `StaffPrincipal.java`, `M/controller/MeController.java`,
`M/Models/Dto/MeDTO.java`, `M/controller/DevTokenController.java`, tests. Web: `W/app/auth/staff-idle.service.ts` (+ spec,
new), `staff-auth.ts`, `auth0-staff-auth.ts`, `dev-staff-auth.ts`, `forbidden.interceptor.ts`, `W/app/shell/shell.component.*`,
`W/app/app-routing.module.ts`, `W/app/shared/signed-out/*` (new), `W/app/i18n/api-errors.ts`, core dictionaries, the
`Me` model in `W/app/auth/permissions.service.ts`. Docs: `docs/deployment/auth0-tenant.md`, `docs/deployment/auth0/post-login-mfa.js`.
**1B overlap: yes** — `R/application.yml` and `M/config/PropertiesConfig.java` (P1B-BE-A), `T/security/MeControllerTests`
(P1B-BE-0); web `api-errors.ts`, core dictionaries, `fixtures.ts` (P1B-FE-0). Build after the 1B merge.

## Out of scope / open questions
- **Owner** (conflicts with "fewer clicks"): a 10-minute full logout at a shared reception desk means signing in again
  with MFA several times a day. Options: keep 10 (EFVP default), a per-clinic value up to 60 (`STAFF_IDLE_MINUTES`),
  and the existing 5-minute Arrivals mask as the fast privacy screen. Safe default for the build: 10.
- **Owner/privacy officer**: accepted MFA factors (authenticator app, WebAuthn/passkey; SMS not recommended);
  whether the 12 h absolute re-authentication is wanted (default on).
- Shared desk logins are forbidden by the clinic annex (§3.2), not by code.
- Alerting on failed sign-ins and `NOT_STAFF` denials: PRIV-A-27.
