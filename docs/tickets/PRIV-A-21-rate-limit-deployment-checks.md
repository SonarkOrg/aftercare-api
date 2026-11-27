# PRIV-A-21 — Refuse to start with unsafe rate-limit settings

| Field | Value |
|---|---|
| Source | EFVP action A-21 (`docs/compliance/README.md`, `efvp-produit.md` §10); risks R-19, R-74 |
| Severity / gate | Low / 1B (EFVP 1B = spec r3 **1C**, before `previsit_enabled`) |
| Status | implemented and lead-verified 2026-11-27 (review fixes applied, full gate green), awaiting commit |
| Type | code + config |
| Size | S (< ½ day) for the fail-fast part; shared store deferred |
| Depends on | PRIV-A-52 (`DeploymentProfiles`); PRIV-A-50 (one instance per clinic) |
| Batch | B1 (fail-fast); shared store B3 (only if the owner wants several instances) |

## Why
Hard rule: public endpoints must be rate-limited. Behind a reverse proxy with no trusted proxies configured every
patient appears to come from the proxy, so 60 requests/min are shared by the whole clinic (the waiting room locks
itself out, R-74), and with several instances each limit is multiplied by the instance count (R-19). Today both
mistakes only produce a warning, and `RATE_LIMIT_ENABLED=false` silently turns the public limits off.

## Current state (verified in code)
- `M/config/security/RateLimitStartupCheck.java:20-29`: logs a WARN when enabled, `trustedProxies` empty and profile
  not `local`; called from `M/config/SecurityConfig.java:57`.
- `M/config/RateLimitProperties.java:10-24`, `R/application.yml:115-121` (`enabled: ${RATE_LIMIT_ENABLED:true}`,
  `trusted-proxies: ${RATE_LIMIT_TRUSTED_PROXIES:}`); `SecurityConfig.java:64-67` adds `PublicRateLimitFilter` only when
  enabled.
- `M/config/security/PublicRateLimitFilter.java:23-26,38-44`: buckets in memory (`BucketMap`), per instance.
- Phase 1B adds per-staff desk limits (`aftercare.desk.card-lookups-per-hour`, `searches-per-hour`), also in memory per
  instance (spec §11.3); phase 1C raises per-IP to 120/min (spec §12).
- Note: the README gate "1B" is the EFVP's 1B, i.e. spec r3 phase **1C** (pre-visit).

## Change
1. `RateLimitStartupCheck.check` throws (instead of warning) when `DeploymentProfiles.isDeployed(env)`:
   - `enabled = false` → `Public endpoints must be rate-limited outside local and test (RATE_LIMIT_ENABLED=false)`;
   - `trustedProxies` empty and new `aftercare.rate-limit.direct-exposure` (`RATE_LIMIT_DIRECT_EXPOSURE`, default
     `false`) not true → `RATE_LIMIT_TRUSTED_PROXIES is empty: list the reverse proxy addresses, or set RATE_LIMIT_DIRECT_EXPOSURE=true if clients reach the API directly`;
   - an entry `IpAddressMatcher` rejects → `RATE_LIMIT_TRUSTED_PROXIES contains an invalid address or CIDR`.
   `local` and `test` keep today's behaviour (no warning in `local`).
2. New `aftercare.deployment.instances` (`APP_INSTANCES`, default `1`): deployed and `> 1` → fail
   `Rate limits are kept in memory per instance: run one instance per clinic (docs/deployment/per-clinic-model.md)`.
   It is a declaration; the per-clinic model (A-50) is one instance.
3. `RateLimitProperties` gains `directExposure`; `R/application.yml` documents both new variables; `README.md` env
   table rows.

## Acceptance tests
1. `RateLimitStartupCheckTests` (existing `MockEnvironment` style): `prod` + empty proxies → throws the message;
   `prod` + `direct-exposure=true` → ok; `prod` + `10.0.0.0/8` → ok; `prod` + `enabled=false` → throws; `prod` +
   `not-an-ip` → throws; `qa`, `staging`, `dev` behave like `prod`; `local` + empty → ok and no WARN; `test` → ok;
   `prod` + `instances=2` → throws.
2. `PublicRateLimitTests` unchanged and green.
3. Live (lead): `SPRING_PROFILES_ACTIVE=prod` without `RATE_LIMIT_TRUSTED_PROXIES` → exit with the message (with the
   other prod guards satisfied).

## Files likely touched
`M/config/security/RateLimitStartupCheck.java`, `M/config/RateLimitProperties.java`, `M/config/SecurityConfig.java`
(call site unchanged unless the signature changes), `R/application.yml`, `T/config/RateLimitStartupCheckTests.java`,
`README.md`.
**1B overlap: yes** — `R/application.yml` (P1B-BE-A), `README.md` (P1B-BE-D). Build after the 1B merge.

## Out of scope / open questions
- **Owner/ops**: a shared bucket store is needed only if a clinic ever runs more than one instance. Design if needed:
  Postgres table `rate_limit_buckets(key_hash VARCHAR(64) PRIMARY KEY, tokens DOUBLE PRECISION, updated_at
  TIMESTAMPTZ)` with `SELECT … FOR UPDATE` per request, next free migration; covers public and desk buckets. Not built
  now (safe default: one instance, enforced by item 2).
- Gate check for 1C: PRIV-A-41 item 1 relies on this ticket.

## Lead review fixes (2026-11-27)
- S5: a trusted-proxy entry with prefix `/0` (`0.0.0.0/0`, `::/0`) is refused in every profile (all peers trusted makes the
  client-written left-most `X-Forwarded-For` entry the key); in deployed profiles a range wider than /8 (IPv4) or /32
  (IPv6) is refused too (so `fd00::/8` is no longer accepted: list the proxy subnet). Test:
  `RateLimitStartupCheckTests.trustingEveryAddressIsRefusedEverywhereAndWideRangesInDeployedProfiles`.
- S6 (pre-existing, the A-51 count endpoint relies on it): the per-code bucket is keyed on the decoded, normalised path
  (`UrlPathHelper.getPathWithinApplication`), the one MVC matches, so `/api/%70ublic/q/{code}` and a percent-encoded code
  spend the same token. Test: `PublicRateLimitTests.percentEncodedSpellingsShareThePerCodeBucket`.
