# Dependency vulnerability waivers (API)

PRIV-A-47, EFVP action A-47 (risk R-48). The CI scan (`osv-scanner` on the resolved Maven dependency tree) fails the
build on every **High or Critical** advisory unless it has an entry below. This file is read by
`DependencyGate` (test-scope tooling, `src/test/java/.../support`) and validated by `DependencyWaiverTests`;
a malformed table fails the build.

## Rules

- A waiver is a **temporary** risk acceptance, not a fix. Expiry is at most **30 days after the grant date**. When it
  expires the build fails again: fix the dependency, or renew with a fresh reason (a new row, new dates).
- A waiver whose advisory is no longer reported also fails the build ("stale"): delete the row once the dependency is
  fixed, so the list never rots.
- Fix SLA (proposal, the owner confirms): **Critical within 7 days, High within 30 days** of the advisory's publication.
  A waiver is only for the gap between "advisory published" and "fixed version released or deployed".
- Columns: `Advisory` is the GHSA/CVE/OSV id exactly as the scanner prints it (an alias also matches); `Package` is the
  Maven `groupId:artifactId` (npm name for the web repo); `Reason` says why the risk is acceptable for these days and what
  the fix plan is (at least 10 characters, no personal data, no health information); dates are `YYYY-MM-DD`;
  `Owner` is the person accountable for removing the waiver.
- Never add a waiver for a vulnerability that is exploitable in the way the product uses the library without the
  privacy officer being told (LRSSS art. 105: the schedule for updating technology products is part of the governance
  policy; the privacy officer does not approve CVEs, but must know of an open High/Critical).

## Active waivers

| Advisory | Package | Reason | Granted | Expires | Owner |
|---|---|---|---|---|---|
