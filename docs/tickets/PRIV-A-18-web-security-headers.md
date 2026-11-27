# PRIV-A-18 — Security headers for the web app (CSP, HSTS, framing, referrer)

| Field | Value |
|---|---|
| Source | EFVP action A-18 (`docs/compliance/README.md`, `efvp-produit.md` §10, §8.2 "Aucune CSP"); risks R-21, R-58 |
| Severity / gate | Medium / Prod |
| Status | todo |
| Type | config (web build + host) + smoke check |
| Size | M (1-2 days) |
| Depends on | PRIV-A-08 (host / proxy); PRIV-A-04 (Auth0 domain; refresh tokens would add `worker-src blob:`) |
| Batch | B2 (CSP design and the checks can be built now; the host config lands when the host is chosen) |

Line numbers: web HEAD `d721714`, API HEAD `02d00e9`.

## Why
LRSSS art. 105 al. 2 par. 3° (security measures). Any script injection in the staff app reads everything the staff
session can see (R-21); without `frame-ancestors` the app can be framed for click-jacking; without HSTS a first plain
HTTP request can be intercepted. Angular escapes by default, but nothing limits the damage if that ever fails, and the
patient page `/q/{code}` carries a bearer code in its URL.

## Current state (verified in code)
- No web host configuration exists in `fe-aftercare-web` (no nginx/Dockerfile/`_headers`/CDN config); the only
  related control is `<meta name="referrer" content="no-referrer">` at `W/index.html:7`.
- `angular.json:42-56` production configuration sets no `optimization` object, so the defaults apply, including
  critical-CSS inlining, which writes `<link … media="print" onload="this.media='all'">` into `index.html`: an inline
  event handler that a `script-src 'self'` policy blocks (verify on the built `dist/`).
- Component styles are injected at runtime as `<style>` elements (emulated encapsulation), so `style-src` needs
  `'unsafe-inline'` or a nonce (`ngCspNonce`).
- `W/styles/components.css:145` uses a `data:image/svg+xml` background → `img-src data:`.
- Fonts are bundled (`@fontsource-variable`), no CDN (FE rules).
- Auth0: `W/app/auth/staff-auth.providers.ts:9-16` uses defaults (no refresh tokens), so
  `getAccessTokenSilently()` (`W/app/auth/auth0-staff-auth.ts:31-33`) renews through a hidden `/authorize` iframe on
  the Auth0 domain → `frame-src` and `connect-src` need that domain.
- API (`M/config/SecurityConfig.java`): Spring Security default headers (nosniff, `X-Frame-Options: DENY`,
  cache control); HSTS only on secure requests, so none behind a TLS-terminating proxy (PRIV-A-08). Spec r3 §12 (1C)
  adds `Referrer-Policy: no-referrer` to API responses.
- Camera scanning is in no phase (spec §1 "Camera scanning is not in any phase"), so no `camera` permission and no
  `'wasm-unsafe-eval'` are needed.

## Change
1. `angular.json` production: `"optimization": { "scripts": true, "styles": { "minify": true, "inlineCritical": false }, "fonts": true }`.
2. Header set (for every web response; values with placeholders `API_ORIGIN`, `AUTH0_ORIGIN`):
   ```
   Content-Security-Policy: default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline';
     img-src 'self' data:; font-src 'self'; connect-src 'self' API_ORIGIN AUTH0_ORIGIN; frame-src AUTH0_ORIGIN;
     manifest-src 'self'; base-uri 'self'; form-action 'self' AUTH0_ORIGIN; frame-ancestors 'none';
     object-src 'none'; upgrade-insecure-requests
   Strict-Transport-Security: max-age=31536000; includeSubDomains
   X-Content-Type-Options: nosniff
   Referrer-Policy: no-referrer
   Permissions-Policy: camera=(), microphone=(), geolocation=(), payment=(), usb=(), serial=(), hid=()
   Cache-Control: no-cache            (index.html and every SPA route, incl. /q/*: no-store)
   Cache-Control: public, max-age=31536000, immutable   (hashed *.js, *.css, fonts)
   ```
   Delivered as a provider-neutral reference in `fe-aftercare-web/deploy/web-headers.md` plus a sample
   `deploy/nginx.conf` (static host + SPA fallback); the actual host config follows PRIV-A-08.
3. `fe-aftercare-web/scripts/check-index-csp.mjs <path-to-index.html>`: fails when the built `index.html` has an inline
   `<script>` without `src`, any `on[a-z]+=` attribute, or a `javascript:` URL. `npm run check:csp` runs it on
   `dist/fe-aftercare-web/browser/index.html` after `npm run build`.
4. `fe-aftercare-web/scripts/check-security-headers.mjs <base-url>` (node, no dependency): requests `/`, `/q/zz-check`
   and the first `main-*.js` named in `index.html`; checks each header above, parses the CSP and checks each
   directive (no `'unsafe-eval'`, no `*`, `frame-ancestors 'none'`); prints missing/wrong items and exits 1 on any.
   Used by the deployment smoke test and locally against a static server.
5. README (web): "Security headers" section pointing to the reference and the two scripts.

## Acceptance tests
1. After `npm run build`, `npm run check:csp` passes; on a fixture `index.html` containing
   `<link rel="stylesheet" href="s.css" media="print" onload="this.media='all'">` it exits 1 and names the attribute.
2. `check-security-headers.mjs` against a local 15-line node static server (journal recipe) serving `dist/` with the
   header set → exit 0; against the same server without CSP or with `frame-ancestors *` → exit 1 listing the item.
3. Playwright (dev mocks per the FE journal recipe, production build served with the headers): open dashboard, patient
   file, Arrivals and `/q/<seed code>` at 1440×900 and 390×844; zero `securitypolicyviolation` events and zero
   console messages containing `Content Security Policy`; fonts and the select chevron render (screenshots).
4. Build: initial bundle size and budget warning text reported (no change expected).
5. API: `curl -sI` on the deployed API shows HSTS (from the proxy) and `X-Frame-Options: DENY` (A-08 smoke step).

## Files likely touched
Web: `angular.json`, `package.json` (scripts), `scripts/check-index-csp.mjs`, `scripts/check-security-headers.mjs`
(new), `deploy/web-headers.md`, `deploy/nginx.conf` (new), `README.md`. API: none (the 1C `Referrer-Policy` change is
spec r3 §12's).
**1B overlap: no.**

## Out of scope / open questions
- **Owner/ops**: the static host or CDN (decides where headers are set); PRIV-A-08.
- Nonce-based `style-src` (needs per-request HTML rewriting at the host) and Trusted Types
  (`require-trusted-types-for 'script'`, first as report-only): later hardening.
- CSP violation reporting needs an endpoint we own (no third-party collector); not built now.
- If PRIV-A-04 enables refresh tokens, the Auth0 SDK uses a Web Worker: add `worker-src 'self' blob:` then.
- Camera scanning later = change control: `camera=(self)` and `'wasm-unsafe-eval'` for a self-hosted decoder.
