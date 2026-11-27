# PRIV-A-28 — Vendor access to production, and no production data outside production

| Field | Value |
|---|---|
| Source | EFVP action A-28 (`docs/compliance/README.md`, `efvp-produit.md` §10, §7.2 "Accès du fournisseur"); risks R-15, R-44 |
| Severity / gate | High / Prod |
| Status | todo |
| Type | code (repository checks) + ops-doc |
| Size | M (1-2 days) |
| Depends on | PRIV-A-08 (host, bastion), PRIV-A-09 (key custody), PRIV-A-14 (contract clause); owner: bastion product |
| Batch | B1 for the synthetic-data checks (items 1-3); B3 for the access runbook and key custody (item 4) |

## Why
LRSSS art. 77 al. 2 par. 2° c and 3° b (information used only for the contract, only with products the clinic
authorised) and art. 78 (anything handled outside Quebec). The vendor is one person with all access and no separation
of duties (R-44); production data copied into a test database, a support ticket or an AI assistant is a
communication outside the clinic's control, possibly outside Quebec.

## Current state (verified in code)
- Seed data is local-only (`M/config/LocalDataSeeder.java:45-47` `@Profile("local")`) and synthetic-looking:
  e-mails `@example.com` (`:135-147`, `:217-221`), phones in the fictional `555-01xx` range (`:145-147`, `:206`,
  `:242`, `:282`). Its NAM literals `TREM68541212` (`:231`) and `GAGJ59110312` (`:266`) are structurally valid and
  could coincide with a real person's number; they are only "synthetic" by convention.
- **Finding**: the two committed Postman collections (`Postman/COLLECTION 2023-05-26.postman_collection.json`,
  `Postman/COLLECTION 2024-05-31.postman_collection.json`) contain `@gmail.com` addresses (not reproduced here). They
  may be real personal addresses; they are in git history either way.
- Nothing enforces synthetic test data in either repo; there is no CI (`.github/` absent in both repos).
- No document describes production access, a bastion, break-glass or key custody.

## Change
1. `T/support/SyntheticDataTests` (runs in `mvn test`): scans `src/**`, `docs/**/*.md` (except `docs/research/**`,
   which quotes public organisations), `Postman/**` and the repo root for:
   - e-mail literals not ending in `@example.com|org|net` or a `.test` / `.invalid` / `.example` domain;
   - North-American phone literals (`\b\d{3}[-. ]\d{3}[-. ]\d{4}\b`, `\+1\d{10}`) outside `555-0100`…`555-0199`;
   - NAM-shaped literals (`\b[A-Z]{4}\s?\d{4}\s?\d{4}\b`, case-insensitive) not listed in
     `src/test/resources/synthetic-health-numbers.txt` (one per line with a comment; starts with the two seed numbers
     and those used by existing tests);
   - files named `*.sql` outside `db/migration`, `*.csv`, `*.dump`, `*.backup`, `*.bak`, `*.xlsx`, `*.sqlite`.
   Failures list file:line only, **never the matched value**.
2. Web: `scripts/check-synthetic-data.mjs [root]` (same rules over `src/**`, e.g. `W/app/testing/fixtures.ts`) and
   `npm run check:data`.
3. Clean-up: replace the Postman addresses with `@example.com` values (or delete the outdated collections — owner's
   call); whether to rewrite git history is the owner's decision (see open questions).
4. `docs/deployment/vendor-access.md` (EN): production reachable only through a logged bastion (named account, MFA,
   session recording, grants that expire after ≤ 8 h, one ticket per access with the reason); no database port open to
   the Internet; break-glass only with the clinic's written approval or, in an emergency, notice to the clinic's
   privacy officer within 24 h; a read-only support DB role without access to clinical tables by default; key custody
   split with the clinic (recovery share held by the clinic, A-09); the rule "no production data in development,
   tests, tickets, screenshots or any third-party or AI tool", and what to do if it happens (incident, EFVP §11).
5. Suggest to the lead (not done by a subagent): add that rule to the Hard rules of `aftercare-api/CLAUDE.md`.

## Acceptance tests
1. `SyntheticDataTests` green on the tree after the clean-up and the allow-list.
2. Negative (scanner run on a `@TempDir`): `jane.doe@gmail.com` in a `.java` file → reported as `File.java:3` and the
   output does not contain the address; `514-872-1234` → reported; `ABCD12345678` not in the allow-list → reported;
   `src/test/resources/dump.sql` → reported; an allow-listed NAM → passes; `555-0142` → passes.
3. `node scripts/check-synthetic-data.mjs <tmpdir>` exits 1 on the same fixtures and 0 on the web tree.
4. `grep -E 'bastion|MFA|break-glass|AI' docs/deployment/vendor-access.md` finds each term.

## Files likely touched
`T/support/SyntheticDataTests.java` (new), `src/test/resources/synthetic-health-numbers.txt` (new), `Postman/*.json`,
web `scripts/check-synthetic-data.mjs` (new), `package.json`, `docs/deployment/vendor-access.md` (new).
**1B overlap: no** (`LocalDataSeeder` and 1B tests are read, not edited; new 1B NAM literals, if any, go into the
allow-list).

## Out of scope / open questions
- **Owner**: the Postman addresses — whose are they, and should history be rewritten (force-push on the shared branch)
  or only the files fixed? Safe default: fix the files, keep history, ask the owner.
- **Owner/ops**: bastion product and where it runs (Quebec); who at the clinic holds the key share.
- Generating test NAMs from a reserved pattern instead of an allow-list: later, once real cards are tested.
