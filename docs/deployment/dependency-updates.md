# Supported framework line, dependency scanning and updates

PRIV-A-47 (EFVP A-47, risk R-48). LRSSS art. 105 al. 2 par. 5 puts a schedule for updating technology products in the
governance policy; this page is that schedule for the API. It is an engineering control: the privacy officer is told of
an open High/Critical advisory but does not approve versions.

## Where the build stands (2026-12-02)

| Item | Value | Why |
|---|---|---|
| Spring Boot | **4.1.4**, exact pin in `pom.xml` | Newest line that is both released with patch versions and in open-source support to 2027-07-31. 4.0 ends 2026-12-31 (29 days away), 4.2.0 was released 2026-11-30 as a `.0` (move to 4.2.x after its first patches, same procedure), 3.5 ended 2026-06-30, 3.2 ended 2024-12-31. Source: endoflife.date `api/spring-boot.json`, opened on the build date. |
| Java | 17 (Boot 4 supports 17 to 26) | The pom baseline. CI pins 17 so the build proves the baseline, not the newer JDK of a developer machine. |
| Hibernate / Security / Framework | 7.4 / 7.1 / 7.0 (managed by Boot) | Follows the Boot line. |
| H2 (tests only) | pinned **2.3.232** | Boot 4.1 manages 2.4.240, but with it every `CHECK (col IN (...))` created by a Flyway migration rejected valid rows ("Check constraint invalid"), while the same SQL run directly worked. 2.3.232 is the latest H2 Flyway 11 has been verified against. Revisit when Flyway verifies 2.4. |
| Jackson | still Jackson 2 (`spring-boot-jackson2`, `spring.http.converters.preferred-json-mapper: jackson2`) | Boot 4 defaults to Jackson 3 (`tools.jackson`). 43 main and 76 test files import `com.fasterxml.jackson`, and Jackson 3 cannot write a Jackson 2 `JsonNode` (every such endpoint answered 500). The migration is a follow-up ticket; `spring-boot-jackson2` is deprecated by Boot, so schedule it. |

How the upgrade was done (two steps, each green on its own, never released separately): 3.2.3 to 3.5.16 first (Flyway
PostgreSQL module, MapStruct 1.6.3, springdoc 2.8.17, `@MockitoBean`/`@MockitoSpyBean`, `PathPatternRequestMatcher`
instead of the removed-in-Security-7 Ant matcher), then 3.5.16 to 4.1.3 (parent, `spring-boot-starter-webmvc`,
`spring-boot-starter-flyway`, `spring-boot-starter-webmvc-test`, springdoc 3.2.1, the moved packages the compiler
flagged, the Hibernate plugin renamed to `org.hibernate.orm:hibernate-maven-plugin`).

Things Hibernate 7 / Boot 4 changed that the tests caught (keep them in mind at the next jump):

- The naming strategy now splits a digit followed by a capital: `auth0Subject` would map to `auth0_subject` and
  `icd10Code` to `icd10_code`. The deployed columns are `auth0subject` and `icd10code` (V1), so both fields carry an
  explicit `@Column(name = ...)`. A migration renaming production columns was rejected as higher risk than two annotations.
- `PathPatternParser` has no optional trailing separator any more: a trailing slash never matches a rule, as in MVC.
- `server.error.*` binds to `ErrorProperties`, no longer through `ServerProperties.getError()`.
- The multipart MockMvc builder no longer extends `MockHttpServletRequestBuilder` (test helpers are generic now).

## Which line to run, and when to move

1. Once a quarter (and whenever the scan fails on the framework itself), open `https://endoflife.date/api/spring-boot.json`
   and the Spring Boot support table on spring.io. Note the date in this file.
2. Move to the newest line whose open-source support ends **at least six months** after the planned release date, and
   never to a `.0` of a new line if a patched line is still supported for that long.
3. Do it in two commits when a major line changes: first the last release of the old line with its deprecations fixed,
   then the new line. Run `mvn -B -ntp verify` after each, and the live scripts of the lead (1A section 10, 1B section 11.8)
   on a copy of the tree with a throwaway database.
4. Patch releases of the pinned line (4.1.x) are taken at least monthly; Spring publishes them with the fixes.

## CI (`.github/workflows/ci.yml`)

- `build`: `mvn -B -ntp verify` on Java 17.
- `dependency-scan`: CycloneDX SBOM of the **resolved** runtime tree (`cyclonedx-maven-plugin`, shipped scopes only, test
  libraries are not in the jar) -> `osv-scanner` 2.7.1 against the public OSV database (**no API key**) ->
  `DependencyGate` (test-scope tooling in `src/test/java/.../support`), which fails on every High or Critical advisory
  that has no active row in `docs/security/dependency-waivers.md`, on an expired waiver that still covers a finding, and on a
  stale waiver whose advisory is no longer reported. An advisory with no severity at all counts as High.
- Why OSV and not OWASP dependency-check: the second needs an NVD API key and is slow without one; OSV needs neither. If the
  owner prefers dependency-check, the gate would need its report format.
- Severity thresholds: CVSS 9.0 or more Critical, 7.0 or more High (the scanner's `max_severity`), else the database's own
  text severity.

### Waivers and the fix SLA (proposal, the owner confirms)

Critical within **7 days**, High within **30 days** of the advisory's publication. A waiver covers only the gap
between publication and a released fix, lasts at most 30 days from its grant date (checked by `DependencyWaiverTests`),
names an owner, and is deleted once the dependency is fixed. Format and rules: `docs/security/dependency-waivers.md`.

## What was verified here, and what was not

- Verified locally: the full suite on 4.1.3; real PostgreSQL 16 with Flyway V1 to V13 and Hibernate 7 `validate`; a
  public check-in written to the `response_json` column and read back; the exact CI scan steps run with a real
  `osv-scanner` 2.7.1 built from the Go module proxy: the Boot 4.1.3 runtime tree is clean, and a fixture with
  log4j-core 2.14.1 fails the gate on its two Critical and one High advisories, passes with matching waivers and fails
  again with an expired one.
- **NOT DONE (needs ops):** the workflow has not run on GitHub (no access from the build). Operator steps:
  1. Enable GitHub Actions on the private repositories (minutes are a cost; the owner decides).
  2. Replace each exact action tag in `ci.yml` by its commit SHA (`actions/checkout`, `actions/setup-java`,
     `actions/setup-go`); this needs network access to GitHub to resolve the tags, and `CiWorkflowTests` currently pins exact
     tags only.
  3. In branch protection require the `build` and `dependency-scan` jobs.
  4. Optional: Dependabot or Renovate for pull requests on patch releases of the pinned line.

## 2026-12-22: Boot 4.1.3 to 4.1.4
The CI gate blocked GHSA-hjgg-fgrg-v37h (CVE-2026-118028, Critical, Tomcat RewriteValve/RedirectValve) in `tomcat-embed-core`
11.0.27. Boot 4.1.4 manages Tomcat 11.0.30 (fixed in 11.0.29). This app configures no rewrite valve, but the version was
fixed instead of waived.
