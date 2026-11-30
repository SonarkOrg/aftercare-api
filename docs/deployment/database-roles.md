# Database roles (PRIV-A-52)

The API runs as a role that cannot change the schema; Flyway runs as the schema owner. In `dev`, `qa`, `staging`
and `prod` the application refuses to start if `DB_USERNAME` is a superuser, has CREATEROLE, CREATEDB, BYPASSRLS
or REPLICATION, owns the schema or any table in it (directly or through a granted role), or has CREATE on the
schema. Environment: `DB_USERNAME`/`DB_PASSWORD` = `aftercare_app`, `FLYWAY_USER`/`FLYWAY_PASSWORD` = `aftercare_migrator`.

Run as a superuser, once, on the clinic's database (replace the placeholders, never commit real passwords):

```sql
CREATE ROLE aftercare_migrator LOGIN PASSWORD '<MIGRATOR_PASSWORD>'
  NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS NOREPLICATION;
CREATE ROLE aftercare_app LOGIN PASSWORD '<APP_PASSWORD>'
  NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS NOREPLICATION;

-- the migrator owns the database objects
ALTER SCHEMA public OWNER TO aftercare_migrator;
REVOKE ALL ON DATABASE aftercare FROM PUBLIC;
GRANT CONNECT ON DATABASE aftercare TO aftercare_migrator, aftercare_app;
REVOKE CREATE ON SCHEMA public FROM PUBLIC;

-- the application only reads and writes rows
GRANT USAGE ON SCHEMA public TO aftercare_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO aftercare_app;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO aftercare_app;

-- tables and sequences created by later migrations get the same grants automatically
ALTER DEFAULT PRIVILEGES FOR ROLE aftercare_migrator IN SCHEMA public
  GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO aftercare_app;
ALTER DEFAULT PRIVILEGES FOR ROLE aftercare_migrator IN SCHEMA public
  GRANT USAGE, SELECT ON SEQUENCES TO aftercare_app;

-- flyway_schema_history is created by the migrator on first run and is NOT granted to aftercare_app
-- (default privileges above would grant it: run `REVOKE ALL ON flyway_schema_history FROM aftercare_app;`
--  after the first migration).
```

Notes:

- `DELETE` on `audit_events` is needed by `RetentionService` until PRIV-A-15 replaces it with a SECURITY DEFINER
  purge function (PRIV-A-15 appends the audit grants to this file).
- If you prefer to run Flyway as a one-shot job, set `spring.flyway.enabled=false` for the runtime instance;
  the default is in-app migration with `FLYWAY_USER`.
- Do not copy `docker-compose.yml`'s `POSTGRES_USER` setup to a deployment: that role is a superuser.
- Each clinic has its own database, roles and key: see `docs/deployment/per-clinic-model.md` (PRIV-A-50).
