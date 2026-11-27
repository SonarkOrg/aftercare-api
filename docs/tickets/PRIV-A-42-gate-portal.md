# PRIV-A-42 — Go-live gate for the patient portal (spec phase 2) before `portal_enabled`

| Field | Value |
|---|---|
| Source | EFVP action A-42 (`docs/compliance/README.md`, `efvp-produit.md` §10, §9.5, §5.1 "art. 104"); risks R-80, R-85, R-86 |
| Severity / gate | Critical / 2 |
| Status | todo |
| Type | code (gate tests + `PORTAL` and `PORTAL_INVITE_RECEPTION` gates) + release check |
| Size | M (after phase 2 exists) |
| Depends on | Spec r3 phase 2 built (V10); PRIV-A-02 (every read audited); PRIV-A-29 (pentest passed); PRIV-A-40 (`privacy_gates`); privacy officer §16.3 decisions; owner Q8, Q12 |
| Batch | B3 |

## Why
LRSSS art. 104 (privacy settings offered to patients at the most protective level by default), art. 18 (the access
journal must not be presented as complete while reads are unlogged, R-85), art. 105 (security). The portal is a new
public attack surface (R-86: enumeration, CSRF, session fixation) and a takeover risk (R-80, SIM swap).

## Current state (verified in code)
- Phase 2 is not built at HEAD (`02d00e9`). Spec r3 §16.2: `portal_enabled` and the section switches default off
  (V10); §16.3 lists 13 decisions the privacy officer must take first; §18.2 sessions `no-store`, hashed opaque
  sessions, `__Host-` cookie `SameSite=Strict`.
- **Discrepancy**: spec r3 §29 Q8 default "Yes, pending the privacy officer" for `PORTAL_INVITE` to RECEPTION; the
  README says "granted to no role" until Q8 is recorded.
- Reads are still unaudited in many paths at HEAD (PRIV-A-02 lists them); no pentest has been done (PRIV-A-29).

## Change
1. Gates `PORTAL` and `PORTAL_INVITE_RECEPTION` (PRIV-A-40 table, CHECK re-created in V10 or next).
   - `PORTAL` can be turned on only with **13 references**, one per §16.3 item: body
     `{ "enabled": true, "decisions": { "16.3-1": "…", …, "16.3-13": "…" } }`; missing items → 400 with one field
     error per missing key. The settings switch `portal_enabled = true` → `409 PRIVACY_GATE_CLOSED` while the gate is
     off.
   - `PORTAL_INVITE_RECEPTION` off → `PERM_PORTAL_INVITE` is removed from RECEPTION's effective permissions (same
     mechanism as `HEALTH_CARD_CAPTURE`).
2. Release check `scripts/gate-check.sh portal` (API repo): runs the named test classes below and checks evidence
   files: `docs/security/pentest/status.md` (PRIV-A-29) has `Open high/critical: 0` and a `Tested commit:` that is an
   ancestor of `HEAD` (`git merge-base --is-ancestor`) with a test date within 12 months; exits 1 with the failing item.
3. `docs/compliance/portal-privacy-settings.md`: every patient-facing setting of phase 2 (from spec §16-§21) with its
   default and why it is the most protective; the test below enforces the table.

## Acceptance tests (each automated)
1. **A-02 done** — `T/security/AuditCoverageTests` (PRIV-A-02) exists and is green; `gate-check.sh` fails if the class
   is missing.
2. **A-29 passed** — evidence check of item 2: a status file with `Open high/critical: 1` or a non-ancestor commit →
   exit 1.
3. **Sessions** (MutableClock): activity at 14 min 59 s keeps the session; no activity for 15 min 1 s → 401; with
   activity every 5 min the session still ends at 12 h 0 min 1 s; logout invalidates the server row (reuse of the old
   cookie → 401); cookie is `__Host-…; Secure; HttpOnly; SameSite=Strict; Path=/`.
4. **CSRF** — a state-changing portal request without the CSRF token → 403; with a token from another session → 403;
   with the right one → 2xx; for every GET row of the portal policy table a MockMvc call leaves Hibernate statistics'
   entity insert/update/delete counts unchanged (GET never changes state, so it needs no CSRF token).
5. **Passkey promotion** — Karma: after the first successful code sign-in with no passkey, home shows « Ajouter une clé
   d'accès » / "Add a passkey" once; dismissal is stored server-side and survives a reload.
6. **Protective defaults (art. 104)** — `PortalDefaultsTests`: a new account has every setting of
   `portal-privacy-settings.md` at its listed default; the test parses the markdown table so the doc and code cannot
   drift.
7. **Invite not for reception before Q8** — fresh DB: `/api/me` RECEPTION lacks `PORTAL_INVITE`; the invite endpoint →
   403 for RECEPTION, 2xx for ADMIN; gate on with reference → RECEPTION allowed.
8. **§16.3 recorded** — `PUT …/privacy-gates/PORTAL` with 12 of 13 references → 400 naming the missing one; with 13 →
   200; then `portal_enabled = true` → 200; before that → 409.
9. **Journal wording** — Karma: the patient access journal shows the "not the official register" statement (spec R-85
   control) in fr and en.

## Files likely touched
Phase 2 files (portal security chain, settings), `M/Services/PrivacyGates.java`, migration CHECK, `scripts/gate-check.sh`
(new), `docs/compliance/portal-privacy-settings.md` (new), `docs/security/pentest/status.md` (PRIV-A-29),
`T/gates/PortalGateTests.java`, web portal specs.
**1B overlap: no.**

## Out of scope / open questions
- **Privacy officer**: the 13 decisions of spec §16.3 (assurance levels, codes outside the consent gate, journal
  content, retention of sessions/challenges/invites, medical sections, 14-17 accounts, individual desk accounts …).
- **Owner**: Q8 (reception invites), Q12 (individual desk accounts before `portal_enabled`).
- Pentest scope and vendor: PRIV-A-29.
