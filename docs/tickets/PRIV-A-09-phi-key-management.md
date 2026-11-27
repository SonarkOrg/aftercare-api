# PRIV-A-09 — PHI key ring, rotation and re-encryption job

| Field | Value |
|---|---|
| Source | EFVP action A-09 (`docs/compliance/README.md`, `efvp-produit.md` §10); risks R-02, R-12, R-15 |
| Severity / gate | High / Prod |
| Status | todo |
| Type | code + ops-doc |
| Size | L (> 2 days: crypto change, job, runbook) |
| Depends on | Phase 1B merged (blind index in `PhiCrypto`); A-08 deployment baseline (secret manager choice); A-50 (one key per clinic) |
| Batch | B2 (code: design only, no decision). The custody split with the clinic and the secret-manager product are ops items for B3. |

## Why
LRSSS art. 105 al. 2 par. 3° and R-22.1 r.2 security measures: the only protection of NAMs and live link codes at
rest is one AES key in an environment variable, with no way to replace it. A leaked key (R-12) exposes every NAM and
every open link of the clinic, and today the only "fix" would be to lose all ciphertexts. A one-person vendor who
holds the only copy is also a continuity risk (R-15).

## Current state (verified in code)
At HEAD `02d00e9`:
- `M/Services/PhiCrypto.java:20` fixed prefix `v1:`; `:25` a single `SecretKeySpec`; `:27-38` constructor reads
  `aftercare.phi.key`, refuses anything but 32 bytes (startup fails without a key — good).
- `:40-55` `encrypt/decrypt(…, patientId)` (AAD `patient:{id}`) and `encryptWithContext/decryptWithContext`
  (caller-chosen AAD); `:74-87` decrypt rejects anything not starting with `v1:` and throws the same
  `IllegalStateException("Decryption failed")` for every failure (keep: no oracle).
- `R/application.yml:124-126` `aftercare.phi.key: ${PHI_ENCRYPTION_KEY:}`; `R/application-local.yml:33-34` a committed
  development key.
- Ciphertext columns: `patients.health_number_enc` (`PatientFileService.java:90`, `LocalDataSeeder.java:231,266`),
  `patient_access_links.code_enc` (`AccessLinkService.java:240` decrypt, `:267` encrypt, context
  `access-link:{patientId}`).
- 1B (spec §3.1.5, §11.1) adds `PhiCrypto.keyedHash(label, value)` with `K(label) = HMAC-SHA-256(PHI key bytes,
  label)`, `blindIndex(n)` for `patients.health_number_hash`, `audit_events.probe_hash`, and the
  `HealthNumberIndexBackfill` runner (`JobLockService.tryAcquire("health-number-index", 10 min)`). 1C adds
  `patient_change_requests.new_value_enc`; phase 2 adds `portal_identifiers.value_enc` and keyed token hashes.
- `M/Services/jobs/JobLockService.java:46` `tryAcquire(String name, Duration lease)`, `:74` `release`.

## Change
1. **Key ring config** (`M/config/PhiKeyProperties.java`, bound in `PropertiesConfig`):
   - `aftercare.phi.keys: ${PHI_ENCRYPTION_KEYS:}` — comma list `id:base64`, id an integer 1..999, each 32 bytes.
   - `aftercare.phi.active-key-id: ${PHI_ACTIVE_KEY_ID:}`.
   - `aftercare.phi.index-key-id: ${PHI_INDEX_KEY_ID:1}` — the key the blind index and every `keyedHash` derive from.
   - Back-compat: when `PHI_ENCRYPTION_KEYS` is empty, `aftercare.phi.key` alone is key `1` and active. Both set →
     startup fails ("set PHI_ENCRYPTION_KEYS or PHI_ENCRYPTION_KEY, not both"). Active or index id not in the ring →
     startup fails. Error messages never contain key material.
2. **Ciphertext format**: `v{keyId}:base64(iv||ct+tag)`; the existing `v1:` values are key 1, so no data migration is
   needed. `encrypt*` always uses the active key; `decrypt*` picks the key from the prefix; unknown id, bad base64,
   bad tag → the same `IllegalStateException("Decryption failed")`.
3. **Index key stays pinned**: `keyedHash` derives from `index-key-id`, never from the active key, so rotating the
   encryption key does not change `health_number_hash` or `probe_hash`. Rotating the index key is a separate,
   documented procedure: set `PHI_INDEX_KEY_ID` to the new id, run `UPDATE patients SET health_number_hash = NULL`,
   restart (the 1B backfill refills it); old `probe_hash` values become unlinkable (acceptable, say so in the runbook).
   1C/phase-2 keyed token hashes (sessions, codes) are invalidated by an index-key change: document "rotate the index
   key only during a maintenance window; patients re-request codes".
4. **Re-encryption job** `M/Services/jobs/PhiRekeyJob.java`: `@Scheduled(fixedDelayString = "PT10M")`, under
   `JobLockService.tryAcquire("phi-rekey", Duration.ofMinutes(10))`, honours `aftercare.jobs.enabled`. Reads a
   registry `M/Services/EncryptedColumns.java` (one entry per column: table, id column, ciphertext column, AAD
   function — `patient:{id}`, `access-link:{patientId}`, and later 1C/phase-2 columns; adding a ciphertext column
   without a registry entry fails `EncryptedColumnsTests`, which greps entity fields annotated `@Encrypted` — add
   that marker annotation). For each column: page of 200 rows `WHERE col IS NOT NULL AND col NOT LIKE 'v{active}:%'`,
   decrypt, encrypt with the active key, save, one transaction per page (no REQUIRES_NEW per row). Logs counts only:
   `phi-rekey column={} rewritten={} failed={}`; a row that fails to decrypt is counted, skipped, and never logged
   with its id or value.
5. **Status endpoint** `GET /api/settings/encryption-keys` (`SETTINGS_MANAGE`): `[ { "keyId": 1, "active": false,
   "index": true, "ciphertexts": 12 }, … ]` — counts per prefix across the registry, no values. Audit
   `recordAccess(actor, ENCRYPTION_KEYS_VIEWED, null, CLINIC_SETTINGS, null, null)`.
   - `AccessPolicy.RULES`: `new Rule(GET, "/api/settings/encryption-keys", SETTINGS_MANAGE)` directly after
     `GET /api/retention/runs` (`AccessPolicy.java:124`).
   - `AccessMatrix.ROWS` same index: `add(HttpMethod.GET, "/api/settings/encryption-keys", ADMIN_ONLY);` after
     `/api/retention/runs` (`AccessMatrix.java:117`). `{}` on the path answers 200.
   - `AuditAction` += `ENCRYPTION_KEYS_VIEWED`, `ENCRYPTION_REKEYED` (one row per finished job run with counts, system
     actor `system:phi-rekey`). Re-create `audit_events_action_check` with **all** current values in the next
     migration `V{next}__phi_key_ring.sql` (next free V-number at build time; no table change otherwise).
6. **Web** (Settings › Rétention or a small card « Chiffrement » in the clinic tab, ADMIN only, `*appCan="'SETTINGS_MANAGE'"`):
   table of key ids with « Active » / « Index » tags and counts. Strings (`W/app/i18n/dict/pages.*.ts`):
   - `settings.keys.title`: « Clés de chiffrement » / "Encryption keys"
   - `settings.keys.active`: « Active » / "Active"
   - `settings.keys.index`: « Index de recherche » / "Search index"
   - `settings.keys.count`: « {n} valeurs chiffrées » / "{n} encrypted values"
   - `settings.keys.help`: « La rotation se fait par l'exploitation; voir la procédure. » / "Rotation is an operations task; see the procedure."
7. **Runbook** `aftercare-api/docs/ops/key-management.md` (new): one key per clinic (A-50) generated in the clinic's
   secret manager (A-08 picks the product; a Quebec/Canada region), never in a repo or ticket; rotation steps (add key
   2 to the ring → set active 2 → wait for `ciphertexts` of key 1 to reach 0 → remove key 1 at the next deploy);
   index-key rotation (step 3); key-loss consequences (NAMs and live links unrecoverable; patients get new links);
   custody split: the clinic's administrator holds the secret-manager root, the vendor gets runtime read only, sealed
   escrow copy per A-12/A-28.

## Acceptance tests
1. JUnit `PhiCryptoTests`: a `v1:` ciphertext from the old single-key constructor decrypts with a ring `1:k1,2:k2`
   active 2; new ciphertexts start with `v2:`; `v3:`… (unknown id), `v2:` with key 2 removed, tampered tag, wrong AAD
   all throw `IllegalStateException` with message exactly `Decryption failed` and never the input.
2. JUnit: startup property validation — both `PHI_ENCRYPTION_KEY` and `PHI_ENCRYPTION_KEYS` set → context fails;
   active id 5 not in ring → fails; a 31-byte key → fails; messages contain no base64.
3. JUnit: `keyedHash` / `blindIndex` give the same value before and after switching the active key from 1 to 2
   (index pinned to 1); changing `index-key-id` changes them.
4. JUnit `PhiRekeyJobTests`: seed 3 patients with NAMs and 2 links under key 1, switch active to 2, run the job:
   all five ciphertexts start with `v2:`, NAM reveal and `/api/public/q/{code}` still work, second run rewrites 0;
   a corrupted row is counted as failed and the log (captured) contains neither its id nor any `v1:` string.
5. JUnit: the job does nothing when `JobLockService.tryAcquire` returns false (second instance).
6. `AccessMatrixTests` row passes (ADMIN 200, others 403); `matrixAndPolicyHaveTheSameRules` passes;
   `AccessPolicyCoverageTests` green.
7. JUnit `EncryptedColumnsTests`: every `@Encrypted` entity field has a registry entry (fails when one is added
   without).
8. `MigrationTests`: version list extended; `auditEnumChecksCoverTheNewValues` covers the two new actions.

## Files likely touched
- `M/Services/PhiCrypto.java`, new `M/config/PhiKeyProperties.java`, `M/config/PropertiesConfig.java`,
  `R/application.yml`, `R/application-local.yml` (local ring `1:<existing dev key>`), new
  `M/Services/EncryptedColumns.java`, new `M/Models/Encrypted.java` (annotation), `M/Models/Patient.java`,
  `M/Models/PatientAccessLink.java`, new `M/Services/jobs/PhiRekeyJob.java`, `M/controller/SettingsController.java`,
  `M/config/security/AccessPolicy.java`, `M/Enums/AuditAction.java`, `R/db/migration/common/V{next}__phi_key_ring.sql`
- `T/Services/PhiCryptoTests.java`, new `T/jobs/PhiRekeyJobTests.java`, `T/security/AccessMatrix.java`,
  `T/migration/MigrationTests.java`
- `W/app/components/settings/**`, `W/app/i18n/dict/pages.*.ts`, `W/app/Services/Settings.service.ts`
- new `aftercare-api/docs/ops/key-management.md`
- **1B overlap: yes** — `PhiCrypto.java`, `Patient.java`, `AccessPolicy`/`AccessMatrix`, `AuditAction`,
  `MigrationTests`, `R/application.yml` are 1B-owned (P1B-BE-0 / P1B-BE-A). Start after 1B is merged.

## Out of scope / open questions
- Which secret manager and region (A-08, ops); whether the clinic or the vendor generates the key (ops/contract,
  A-14 annex). Safe default for the build: the code accepts keys only from configuration, never generates or
  stores one.
- An HSM/KMS envelope scheme (data keys wrapped by a KMS) is not built; the ring is compatible with adding it later.
- Encrypting more columns (notes, messages, documents) is A-08 (volume encryption), not this ticket.
