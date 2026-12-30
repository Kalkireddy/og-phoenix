# Spring Boot 3.x end of open-source support

**Recorded:** 2026-09-27 · **Affects:** `app/` (og-api, og-worker, og-common) · **Decision owed:** migrate to Spring Boot 4.1

## Facts

- **Spring Boot 3.5.16 (released 2026-06-25) is the last open-source 3.x release.** Open-source support for 3.5 ended 2026-06-30 (source: endoflife.date; confirm against the support table at spring.io/projects/spring-boot). No 3.5.x has shipped since, while 4.0.8 and 4.1.1 shipped on 2026-08-20.
- **Spring Boot 4.0 open-source support ends 2026-12-31. 4.1 runs to 2027-07-31.** A migration should target 4.1; landing on 4.0 would repeat this problem within three months.

## Consequence

Security fixes released after June 2026 in libraries that Boot manages (Tomcat, Netty, Jackson, the Postgres driver, Spring Framework itself) never reach the 3.5 BOM. The effect is already visible:

| Date | Parent | Trivy HIGH/CRITICAL in the og-api jar |
|---|---|---|
| 2026-09-27 | 3.3.13 | 35 (7 CRITICAL) |
| 2026-09-27 | 3.5.16 | 6 (4 CRITICAL), all fixed only in releases newer than 3.5.16 |
| 2026-09-27 | 3.5.16 plus the 3 overrides below | 0 |

Staying on 3.x means one more BOM override per new CVE, each running a combination Spring never tested. Some future fixes will ship only in lines that 3.5 cannot use (Tomcat 11, Spring Framework 7, Jackson 3). Those cannot be fixed by an override. At that point the Trivy gate in CI blocks the release, and no quick fix exists.

## Current security overrides (`app/pom.xml`)

| Property | Boot 3.5.16 ships | Override | Closes |
|---|---|---|---|
| `tomcat.version` | 10.1.55 | 10.1.62 | CVE-2026-65182, CVE-2026-65905, CVE-2026-68525, CVE-2026-118028 (CRITICAL) |
| `netty.version` | 4.1.135.Final | 4.1.138.Final | CVE-2026-75595 (CRITICAL), CVE-2026-59901 (HIGH) |
| `postgresql.version` | 42.7.11 | 42.7.12 | CVE-2026-54291 (HIGH) |
| `jackson-bom.version` | 2.21.4 | 2.21.7 | CVE-2026-89407, CVE-2026-89425, CVE-2026-68497, CVE-2026-91776, CVE-2026-91777 (HIGH) |

**2026-12-22: migration trigger 1 has fired.** CVE-2026-47884 and CVE-2026-47890 (spring-webmvc, CRITICAL) are fixed
only in Spring Framework 7.0.9, which 3.5 cannot use. Neither is reachable here (no XsltView, no SSE view fragments),
so both are accepted in `.trivyignore` until 2027-01-31. Migrate to Boot 4.1 before then.

**Removal rule:** delete an override as soon as the parent manages that version or newer. All three are expected to go with the 4.x migration. Keep this table in sync with the pom.

## Decision

- **Target:** Spring Boot 4.1.x.
- **Proposed review date:** 2026-12-31, when 4.0 support ends. That is a natural checkpoint for re-checking the 4.1 support window before committing.
- **Migrate sooner if either happens:**
  1. A HIGH/CRITICAL finding appears whose only fix needs a dependency line 3.5 cannot use, so an override is impossible.
  2. The override list passes about five entries. Beyond that, the build is effectively a custom BOM.

## Expected migration scope (to confirm in a spike, not yet verified)

Framework-level changes: Spring Framework 7, Jakarta EE 11, Jackson 3 as the default JSON library, Hibernate 7, Testcontainers 2.x, and split-up starter modules.

Parts of this codebase to check first:
- JSON logging via `logstash-logback-encoder`, which is Jackson 2-based.
- `MigrateCommand`'s use of the Flyway API.
- `HermeticTestEnvironment`, which uses Spring Boot's environment post-processor extension point.
- Actuator path and health-group configuration in `og-common.yaml`.
- Micrometer Tracing and the OTLP exporter.

The existing suite (26 tests, including the deploy-sequence and migrate integration tests) is the acceptance gate for the migration.
