# PRIV-A-47c — Migrate to Jackson 3 and remove the Boot 4 stop-gaps

| Field | Value |
|---|---|
| Source | EFVP action A-47 (sibling of `PRIV-A-47`), risk R-48; found by the PRIV-A-47 verifier |
| Severity / gate | Medium / Prod |
| Status | todo (drafted in A-47 fix round 1; the lead curates) |
| Type | code (build) |
| Size | M |
| Depends on | PRIV-A-47 committed |
| Batch | B3 |

## Why
The Boot 4.1 upgrade kept two documented stop-gaps so the suite stayed stable: `spring-boot-jackson2` with
`preferred-json-mapper=jackson2` (deprecated module; the `com.fasterxml.jackson` imports in 43 main and 79 test files), and
`h2.version` pinned to 2.3.232 in `pom.xml` because Flyway has been verified only up to that H2 line. A stop-gap that
nobody owns becomes permanent and falls behind security fixes (LRSSS art. 105 al. 2 par. 5, schedule for updating technology products).

## Change
Move the imports to `tools.jackson`, drop `spring-boot-jackson2` and the property, re-run the whole suite. Re-check the H2
pin when Flyway documents support for H2 2.4, then remove `h2.version`. `DependencyHygieneTests` pins both today: update it with the change.

## Acceptance tests
1. `mvn verify` green, no `spring-boot-jackson2` in `mvn dependency:tree`.
2. `DependencyHygieneTests` no longer pins the H2 version (or pins the new one).
3. Public and staff JSON contracts unchanged (existing controller tests, no expectation edits).

## Out of scope / open questions
None known.
