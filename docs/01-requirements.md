# Software Requirements Specification: Insurance Claims Management System

| Item | Value |
|---|---|
| Version | 2.0 |
| Status | Baselined |
| Author | Srikar Vuppala |

## 1. Purpose
Insurance customers need a simple way to file claims and track their progress. Claims staff need a controlled workflow to assign, review and decide claims, with a full audit trail. This document defines what version 1.0 of the system must do.

## 2. Scope
In scope: customer self-registration, token-based login with brute-force protection, claim submission and editing, supporting documents, adjuster assignment, review workflow (approve / reject / request information), payment marking, audit history, a web UI, a REST API, operational metrics and cloud deployment.

Out of scope for v2.0: payment processing integration, email notifications, policy administration, multi-factor authentication, malware scanning of uploads.

## 3. Users and roles

| Role | Description |
|---|---|
| Customer | Files claims and tracks their own claims. Can edit a claim before review starts or when more information is requested. |
| Adjuster | Reviews the claims assigned to them and decides them. |
| Admin | Manages users, assigns adjusters, sees all claims, marks approved claims as paid. |

## 4. Functional requirements

| ID | Requirement | Priority |
|---|---|---|
| FR-01 | A visitor can register as a customer with username, password, full name and email. Usernames are unique. | Must |
| FR-02 | All API operations other than registration, login, health and API docs require a valid access token. | Must |
| FR-03 | A customer can submit a claim with policy number (format `POL-123456`), type (AUTO, HOME, HEALTH, LIFE), description (10–2000 chars), amount (0.01–1,000,000.00) and incident date (not in the future). | Must |
| FR-04 | The system assigns each claim a unique, human-readable claim number (`CLM-YYYYMMDD-XXXXXX`) and sets status SUBMITTED. | Must |
| FR-05 | Customers see only their own claims; adjusters see only claims assigned to them; admins see all claims. | Must |
| FR-06 | Claim lists can be filtered by status and are paginated (max 100 per page). | Should |
| FR-07 | A customer can edit description and amount while the claim is SUBMITTED or INFO_REQUESTED. Editing an INFO_REQUESTED claim returns it to UNDER_REVIEW. | Must |
| FR-08 | An admin can assign an active adjuster to any claim that is not REJECTED or PAID. | Must |
| FR-09 | Claim status changes must follow the workflow: SUBMITTED → UNDER_REVIEW → APPROVED / REJECTED / INFO_REQUESTED; INFO_REQUESTED → UNDER_REVIEW; APPROVED → PAID. | Must |
| FR-10 | Review cannot start until an adjuster is assigned. | Must |
| FR-11 | Approving requires an approved amount greater than 0 and not greater than the amount claimed. | Must |
| FR-12 | Rejecting or requesting information requires a note explaining why. | Must |
| FR-13 | Only an admin can mark a claim PAID. | Must |
| FR-14 | Every status change is recorded with previous status, new status, user, note and timestamp, and can be viewed by anyone who can view the claim. | Must |
| FR-15 | An admin can list users by role and create users with any role. | Should |
| FR-16 | A user logs in with username and password and receives a signed access token (JWT) valid for 60 minutes. | Must |
| FR-17 | Unknown usernames and wrong passwords return the same error, so valid usernames can't be discovered. | Must |
| FR-18 | After 5 failed logins within 15 minutes, the account is locked for 15 minutes (HTTP 429), even for the correct password. | Must |
| FR-19 | Anyone who can view a claim can attach PDF, JPEG or PNG documents (max 10 MB each, 20 per claim) while the claim is open. | Must |
| FR-20 | Uploaded files whose content doesn't match the declared type are rejected. File names are sanitized. | Must |
| FR-21 | Documents can be listed and downloaded by anyone who can view the claim, and by no one else. | Must |
| FR-22 | If two users update the same claim concurrently, the second update is rejected with HTTP 409 instead of overwriting the first. | Must |

## 5. Non-functional requirements

| ID | Requirement |
|---|---|
| NFR-01 Security | Passwords are stored as BCrypt hashes. Passwords and tokens never appear in logs or API responses. JWT secret is at least 256 bits and never committed to source control. |
| NFR-02 Errors | Every error response has the same JSON shape (`status`, `errorCode`, `message`, `path`, optional `fieldErrors`). |
| NFR-03 Observability | Each request writes one access-log line (`requestId`, method, path, status, duration, user). Each failure writes one structured error line with an `errorCode`. A health endpoint is exposed for monitoring. |
| NFR-04 Traceability | Each response carries an `X-Request-Id` header that matches the log line for that request. |
| NFR-05 Performance | API p95 response time under 500 ms for single-claim operations under normal load. |
| NFR-06 Portability | Runs locally with zero setup (in-memory H2) and in Docker with PostgreSQL. |
| NFR-07 Quality | Automated unit, integration (H2 and PostgreSQL via Testcontainers) and UI tests run on every push via CI. |
| NFR-08 Metrics | Request rate, errors, latency histograms, connection pool, JVM and business metrics are exposed in Prometheus format. |
| NFR-09 Schema | Database schema changes are versioned migrations (Flyway) applied automatically and identically in every environment. |
| NFR-10 Deployability | The whole AWS environment is reproducible from Terraform; deployments are automated, zero-downtime and roll back automatically on failure. |

## 6. Assumptions and constraints
- All traffic is HTTPS in production (TLS terminated at CloudFront).
- One currency (USD) is supported.
