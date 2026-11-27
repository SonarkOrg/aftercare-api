# PRIV-A-08 — Deployment baseline: Quebec region, encryption, verified DB TLS, tested backups

| Field | Value |
|---|---|
| Source | EFVP action A-08 (`docs/compliance/README.md`, `efvp-produit.md` §10, §7.1-7.2, §8.2); risks R-02, R-11, R-13, R-15, R-57 |
| Severity / gate | Critical / Prod |
| Status | todo |
| Type | config + ops-doc |
| Size | L (> 2 days, most of it ops and the first restore drill) |
| Depends on | PRIV-A-52 (`DeploymentProfiles`, no default DB role); PRIV-A-50 (same docs folder); owner/ops: hosting provider and region |
| Batch | B1 for the code part (items 1-3), B3 for the runbook and the drill (items 4-5) |

Phase labels: EFVP "1A" = spec r3 1A + 1B; EFVP "1B" = spec r3 1C. Line numbers are at API HEAD `02d00e9`.

## Why
LRSSS art. 77-78 (a contract and an art. 78 assessment as soon as storage or backups leave Quebec), r.2 art. 5 (the
information must stay usable despite any incident affecting its support) and art. 105 al. 2 par. 3° (security
measures). Nothing in either repo defines where the database, documents (stored in `document_blobs`) and backups live,
whether they are encrypted, or whether the API talks to Postgres over verified TLS; a breach or a lost database means
mass disclosure of health data (R-02) or interrupted post-operative follow-up with unseen alerts (R-57).

## Current state (verified in code)
- `R/application.yml:12` `url: ${DB_URL:jdbc:postgresql://localhost:5432/aftercare}` — no `sslmode`; nothing checks
  that the connection is encrypted.
- `R/application-prod.yml`, `application-staging.yml`, `application-qa.yml`, `application-dev.yml`: empty (0 bytes).
- No infrastructure file in either repo (no Dockerfile, IaC, nginx/host config, CI); `docker-compose.yml` is a local
  Postgres bound to `127.0.0.1`.
- `README.md:116,118` says only "host the DB and backups in Canada" and "Backups still contain purged data until they
  rotate".
- HSTS: the API's `SecurityConfig` keeps Spring Security default headers, which emit HSTS only for secure requests;
  the app deliberately does not trust forwarded headers (`M/config/security/ClientIpResolver.java:10-14`), so behind a
  TLS-terminating proxy `request.isSecure()` is false and **the API never sends HSTS** — it must come from the proxy.
- Tomcat access logs are off by default (no `server.tomcat.accesslog` key); nothing pins that for deployments
  (they would record `/q/{code}` and `/api/public/q/{code}`, A-06).

## Change
1. **Profile group + deployed defaults.** In `R/application.yml`:
   `spring.profiles.group: { dev: [deployed], qa: [deployed], staging: [deployed], prod: [deployed] }`. New
   `R/application-deployed.yml` (one file instead of four copies; `application-prod.yml` keeps prod-only overrides):
   ```yaml
   spring:
     datasource: { url: "${DB_URL}", username: "${DB_USERNAME}", password: "${DB_PASSWORD}" }   # no defaults
     jpa: { show-sql: false }
   server:
     error: { include-message: never, include-stacktrace: never, include-binding-errors: never, include-exception: false }
     tomcat: { accesslog: { enabled: false } }
   springdoc: { api-docs: { enabled: false }, swagger-ui: { enabled: false } }
   aftercare:
     rate-limit: { enabled: true }
   ```
2. **`M/config/DatabaseTlsGuard implements InitializingBean`** (only when `DeploymentProfiles.isDeployed(env)`):
   - URL check: the query string of `spring.datasource.url` must contain `sslmode=verify-full` (case-insensitive key and
     value). Else fail: `DB_URL must set sslmode=verify-full outside local and test (see docs/deployment/baseline.md)`.
     The message never contains the URL (it can carry a host, user or `password=`).
   - Runtime check: `select ssl from pg_stat_ssl where pid = pg_backend_pid()` must be `true`; else
     `The database connection is not encrypted`.
3. **Declared data region.** `aftercare.deployment.data-region: ${DATA_REGION:}` required when deployed; accepted values
   `QC` or `OUTSIDE_QC`; `OUTSIDE_QC` also requires `aftercare.deployment.art78-assessment-ref` (`ART78_ASSESSMENT_REF`,
   free text, the id of the clinic's art. 78 analysis, A-13). Logged once at startup (`Data region: QC`). It is a
   declaration, not a proof; it forces the choice to be explicit in every deployment.
4. **Runbook `docs/deployment/baseline.md`** (EN, ops; links A-50, A-52, A-09, A-06, A-18, A-28):
   region (database, document blobs, backups, DR copy and logs in a Quebec region by default; any copy elsewhere is an
   art. 78 trigger, EFVP §7.3); encryption at rest of volumes and backups (provider-managed keys in the same
   jurisdiction, never stored with backups); `DB_URL` with `sslmode=verify-full&sslrootcert=…`; database roles
   (A-52); backups (daily full + continuous WAL / point-in-time, retention aligned with the clinic's retention table,
   annex §7, and the statement that backups keep purged rows until they expire); **quarterly restore test** with a
   record template (date, backup id, time to usable service, row-count comparison of `patients`, `follow_ups`,
   `audit_events`, operator); proposed **RTO 4 h / RPO 15 min** (to confirm); HTTPS only, TLS 1.2+, HSTS
   `max-age=31536000; includeSubDomains` set at the proxy for API and web; proxy access-log rule that rewrites
   `/q/*` and `/api/public/q/*` (A-06 a); `RATE_LIMIT_TRUSTED_PROXIES` (A-21); secrets in a secret manager (A-09);
   outage fallback pointer to the clinic annex §10; startup env checklist (every required variable and which guard
   refuses its absence).
5. **First restore drill** recorded in `docs/deployment/restore-tests/<date>.md` before the first clinic.

## Acceptance tests
1. `T/config/DatabaseTlsGuardTests` (unit, fake inspector): URL without `sslmode` → fails; `sslmode=require` → fails;
   `sslmode=VERIFY-FULL` → URL check passes; `pg_stat_ssl.ssl = false` → fails; profile `local`/`test` → no check;
   for a URL containing `password=zz-secret` and host `db.zz-host`, the exception message contains neither.
2. `T/config/DeployedProfileConfigTests` (loads YAML with `YamlPropertySourceLoader`): `application.yml` defines the
   four groups; `application-deployed.yml` has `server.tomcat.accesslog.enabled=false`,
   `server.error.include-message=never` and no `${DB_URL:` / `${DB_USERNAME:` default.
3. `DataRegion` check: deployed + empty `DATA_REGION` → fails; `QC` → ok; `OUTSIDE_QC` without ref → fails; with ref
   → ok; `TORONTO` → fails.
4. Live (lead): `SPRING_PROFILES_ACTIVE=prod` with `DB_URL=jdbc:postgresql://localhost:5432/aftercare` → exit, log
   contains `sslmode=verify-full`; with `?sslmode=verify-full` against the container's Postgres (no server cert) →
   startup fails on connection (fails closed). Optional: enable `ssl=on` with a self-signed cert in a scratch cluster
   and see the app start.
5. `grep -E 'RTO|RPO|Restore test|Region|HSTS|sslmode=verify-full' docs/deployment/baseline.md` finds each term.
6. A dated restore-drill record exists before the first production clinic (release checklist).

## Files likely touched
`R/application.yml`, `R/application-deployed.yml` (new), `R/application-prod.yml`, `M/config/DatabaseTlsGuard.java`
(new), `M/config/DeploymentRegionGuard.java` (new), `T/config/DatabaseTlsGuardTests.java`,
`T/config/DeployedProfileConfigTests.java` (new), `docs/deployment/baseline.md` (new),
`docs/deployment/restore-tests/` (new), `README.md` (env table: `DB_URL` required with `sslmode`, `DATA_REGION`).
**1B overlap: yes** — `R/application.yml` (P1B-BE-A) and `README.md` (P1B-BE-D); build after the 1B merge.

## Out of scope / open questions
- **Owner/ops**: hosting provider and the exact Quebec region (not chosen here); RTO/RPO versus cost; who holds the
  backup encryption keys. Safe default for the build: region `QC` declared, DR copy also in Quebec.
- **Privacy officer**: maximum backup retention versus the retention periods (backups keep purged data).
- Key management and rotation: PRIV-A-09. Clinic exit export and destruction attestation: PRIV-A-12.
- Web headers: PRIV-A-18. Access-log redaction rule details: PRIV-A-06.
