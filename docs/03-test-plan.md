# Test Plan: Insurance Claims Management System v2.0

## 1. Objective
Verify that the system meets every functional requirement in `01-requirements.md` and that failures produce correct, consistent error responses and log lines.

## 2. Scope

| In scope | Out of scope |
|---|---|
| REST API (all endpoints), business rules, security rules, validation, error handling, React UI logic | Load testing beyond a smoke check, browser compatibility matrix, penetration testing |

## 3. Test levels and tools

| Level | What is tested | Tool | Location |
|---|---|---|---|
| Unit | Status workflow rules; service-layer business rules with mocked repositories; JWT issue/verify/expiry; lockout timing; document validation (magic bytes, size, names); storage path safety; log-safety helpers | JUnit 5, Mockito, AssertJ | `backend/src/test/.../domain`, `service`, `security`, `storage`, `config` |
| Integration / API | Real HTTP calls against the running app (H2, Flyway): login, lockout, roles, workflow, documents, validation, error codes, metrics endpoint | Spring Boot Test, REST Assured | `backend/src/test/.../web/ClaimApiIntegrationTest.java` |
| Database integration | Flyway migrations and a claim workflow on real PostgreSQL 16 | Testcontainers | `backend/src/test/.../web/PostgresIntegrationTest.java` (skipped if Docker is not running) |
| UI unit | API client (login, uploads), role-based action logic, forms, document list | Vitest, Testing Library | `frontend/src/*.test.*` |
| Infrastructure | Terraform format + validate; Prometheus config and alert rules (`promtool`); Grafana JSON; docker compose | GitHub Actions | `.github/workflows/ci.yml` |
| Manual functional | Test cases in `04-test-cases.md` run through the UI and Swagger | Browser, Swagger UI | n/a |

## 4. Entry criteria
- Code compiles and the CI pipeline runs.
- Requirements and user stories for the sprint are agreed.

## 5. Exit criteria
- 100% of automated tests pass in CI.
- All "Must" test cases in `04-test-cases.md` executed and passed.
- No open Severity 1 or 2 defects.
- Line coverage reported by JaCoCo is reviewed (target: 80%+ on service and web packages).

## 6. Test environment
- Local: Java 21, Maven, Node 22, H2 in-memory DB (`mvn spring-boot:run`, `npm run dev`).
- Docker: PostgreSQL 16 + API via `docker compose up`.
- CI: GitHub Actions (`.github/workflows/ci.yml`) on every push and pull request.

## 7. Test data
Demo users are created at startup by `DataSeeder` (admin, adjuster1, adjuster2, customer1; password `Password123!`). Integration tests create unique customers per test so tests do not depend on each other.

## 8. Defect management

| Severity | Meaning | Example |
|---|---|---|
| S1 Critical | Data loss, security breach, system down | Customer can read another customer's claim |
| S2 High | Core workflow blocked, no workaround | Approval fails for valid input |
| S3 Medium | Feature works incorrectly, workaround exists | Wrong error message text |
| S4 Low | Cosmetic | Badge colour wrong |

Defects are logged as GitHub Issues with steps to reproduce, expected vs actual result, severity and the `X-Request-Id` from the failing response so the matching log line can be found.

## 9. Risks

| Risk | Mitigation |
|---|---|
| Authorization gaps between roles | Dedicated negative tests for each role (TC-SEC-*) |
| Malicious uploads | Magic-byte validation and name sanitization tests (TC-DOC-*) |
| H2 and PostgreSQL behave differently | Same Flyway migrations run on PostgreSQL in CI via Testcontainers |
| Invalid workflow transitions | Parameterized tests over every status pair |
| Log format drift breaks monitoring | Log format documented as a contract in `logback-spring.xml`; monitor has parser tests |
