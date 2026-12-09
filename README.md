# Insurance Claims Management System

[![CI](https://github.com/srikar149/claims-management-system/actions/workflows/ci.yml/badge.svg)](https://github.com/srikar149/claims-management-system/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3-6DB33F?logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React-18-61DAFB?logo=react&logoColor=black)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)
![Terraform](https://img.shields.io/badge/Terraform-AWS-7B42BC?logo=terraform&logoColor=white)
![License](https://img.shields.io/badge/license-MIT-blue)

A full-stack platform for filing, reviewing and paying insurance claims. Customers submit claims with supporting documents, admins assign them to adjusters, and adjusters move each claim through an enforced workflow with a complete audit trail. It's built to production standards: JWT security, versioned migrations, observability, infrastructure as code and automated deployment to AWS.

![Demo: a customer files a claim, the admin assigns it, the adjuster approves it and the admin pays it](docs/demo.gif)

| Sign in | Admin claims board | Claim detail |
|---|---|---|
| ![Sign-in page](docs/ui-sign-in.png) | ![Claims board](docs/ui-claims.png) | ![Claim detail drawer](docs/ui-claim-detail.png) |

## Highlights

| Area | What's in it |
|---|---|
| **Backend** | Java 21, Spring Boot 3, layered architecture (controller → service → repository), DTO records, Bean Validation, consistent error contract with stable `errorCode`s |
| **Frontend** | React 18 + Vite portal with a claim journey tracker (Filed → In review → Decision → Paid), role-aware work queues, filterable claims board, slide-over claim detail, drag-and-drop uploads; responsive and keyboard accessible |
| **Workflow** | State machine `SUBMITTED → UNDER_REVIEW → APPROVED/REJECTED/INFO_REQUESTED → PAID` with business rules, full audit history, and optimistic locking against lost updates |
| **Security** | JWT (Spring Security OAuth2 resource server, HS256); role- and ownership-based authorization; account lockout after 5 failed logins; BCrypt; no secrets in code |
| **Documents** | PDF/JPEG/PNG uploads with magic-byte validation, 10 MB limit, sanitized names; stored on local disk or encrypted S3 behind one interface |
| **Data** | PostgreSQL with Flyway migrations and query-matched indexes; H2 for zero-setup local runs |
| **Testing** | 85 backend tests, 103 runs (JUnit 5, Mockito, REST Assured, Testcontainers on PostgreSQL 16) + 26 React tests (Vitest); 45 requirement-traced test cases |
| **Observability** | Structured logs with request IDs; Prometheus metrics, including business KPIs; provisioned Grafana dashboard; alert rules validated in CI |
| **Cloud** | Terraform: CloudFront, ALB, ECS Fargate, RDS, S3, Secrets Manager, ECR, Cloud Map; GitHub Actions deploys through OIDC with automatic rollback |
| **SDLC** | Requirements, user stories, test plan, test cases, coding guidelines, ADRs, CHANGELOG, PR/issue templates, Dependabot |

Companion project: **[Incident Monitoring Tool](https://github.com/srikar149/incident-monitor)**. It reads this app's logs, health and metrics and opens prioritized incidents with runbooks.

## Architecture

```mermaid
flowchart LR
    user([Browser]) -->|HTTPS| cf[CloudFront]
    cf -->|static| s3web[(S3: React app)]
    cf -->|"/api/*"| alb[ALB]
    alb --> api["Spring Boot API<br/>ECS Fargate"]
    api --> rds[(RDS PostgreSQL)]
    api --> docs[(S3: documents)]
    api -->|logs| cw[CloudWatch Logs]
    mon["Incident Monitor<br/>ECS Fargate"] -->|logs, health, metrics| cw & api
    prom[Prometheus + Grafana] -.->|scrape, local stack| api
```

More: [component, sequence, state and ER diagrams](docs/architecture.md) · [AWS infrastructure](infra/README.md) · [design decisions (ADRs)](docs/adr/)

## Quick start (macOS)

**Prerequisites:** `brew install maven node@22 && brew install --cask temurin@21`. Docker Desktop is optional.

```bash
# 1. API on http://localhost:8080 (in-memory database, no setup)
cd backend && mvn spring-boot:run

# 2. UI on http://localhost:5173 (second terminal)
cd frontend && npm install && npm run dev
```

Sign in as `admin`, `adjuster1`, `adjuster2` or `customer1`. The password for all of them is `Password123!`. API docs: http://localhost:8080/swagger-ui.html (use **Authorize** with a token from `/api/auth/login`).

### Full stack with observability (Docker)

```bash
# Clone the incident-monitor repo next to this one first
docker compose --profile observability up --build
```

| Service | URL |
|---|---|
| API (PostgreSQL) | http://localhost:8080 |
| Incident Monitor | http://localhost:8000 |
| Prometheus (targets, alerts) | http://localhost:9090 |
| Grafana: *Claims Platform Overview* | http://localhost:3000 (admin / admin) |

### Deploy to AWS
Follow [infra/README.md](infra/README.md): `terraform apply`, set the GitHub variables it outputs, then run the deploy workflow. Costs about $75–80/month while running; `terraform destroy` when you're done.

## API

| Method | Path | Who | Description |
|---|---|---|---|
| POST | `/api/auth/register` | public | Register a customer |
| POST | `/api/auth/login` | public | Get a JWT (`429` after 5 failed attempts) |
| GET | `/api/auth/me` | any | Current user |
| POST | `/api/claims` | customer | Submit a claim |
| GET | `/api/claims?status=&page=&size=` | any | Claims visible to the caller's role |
| GET / PUT | `/api/claims/{id}` | owner / assignee / admin | View; edit while SUBMITTED or INFO_REQUESTED |
| POST | `/api/claims/{id}/assign` | admin | Assign an adjuster |
| POST | `/api/claims/{id}/status` | assigned adjuster / admin | Move through the workflow |
| GET | `/api/claims/{id}/history` | owner / assignee / admin | Audit trail |
| POST / GET | `/api/claims/{id}/documents` | owner / assignee / admin | Upload (multipart) / list |
| GET | `/api/claims/{id}/documents/{docId}` | owner / assignee / admin | Download |
| GET / POST | `/api/admin/users` | admin | List or create users |
| GET | `/actuator/health`, `/actuator/prometheus` | internal | Health and metrics (not routed publicly on AWS) |

```bash
TOKEN=$(curl -s -H 'Content-Type: application/json' -d '{"username":"customer1","password":"Password123!"}' \
  http://localhost:8080/api/auth/login | jq -r .accessToken)

curl -s -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"policyNumber":"POL-482913","type":"AUTO","description":"Rear-ended at a red light","amountClaimed":2500,"incidentDate":"2026-11-20"}' \
  http://localhost:8080/api/claims
```

Every error has the same shape:

```json
{ "timestamp": "2026-11-28T19:05:12Z", "status": 409, "errorCode": "INVALID_STATUS_TRANSITION",
  "message": "Cannot move claim from SUBMITTED to PAID. Allowed: [UNDER_REVIEW]", "path": "/api/claims/7/status" }
```

## Testing

```bash
cd backend && mvn verify      # 103 test runs; coverage report: target/site/jacoco/index.html
cd frontend && npm test       # 26 tests
```

| Suite | Type | Covers |
|---|---|---|
| `ClaimServiceTest`, `DocumentServiceTest` | Unit (Mockito) | Workflow rules, ownership, approval limits, upload validation, storage compensation |
| `TokenServiceTest`, `LoginAttemptServiceTest` | Unit | JWT round-trip, tampered/expired tokens, lockout timing |
| `ClaimStatusTest`, `LocalDocumentStorageTest`, `RequestLoggingFilterTest` | Unit | Every transition, path traversal, log injection |
| `ClaimApiIntegrationTest` | API (REST Assured) | Full lifecycle, login/lockout, documents, 400/401/403/404/405/409/415/422/429, metrics |
| `PostgresIntegrationTest` | Testcontainers | Flyway migrations + workflow on PostgreSQL 16 (skipped without Docker) |
| `*.test.js(x)` | Vitest | API client, role-based actions, journey tracker states, forms, document list |

CI also runs `terraform validate`, `promtool check`, Grafana JSON and compose validation, and the Docker build. See the [test plan](docs/03-test-plan.md) and [test cases](docs/04-test-cases.md).

## Observability

- **Logs:** one access line per request (`requestId`, method, path, status, duration, user) and one `errorCode=...` line per failure. This format is a contract with the incident monitor.
- **Metrics:** HTTP latency histograms, JVM, HikariCP, plus business metrics (`claims_submitted_total{type}`, `claims_status_transitions_total{from,to}`, `auth_login_total{result}`, `claims_documents_uploaded_total`).
- **Dashboard and alerts:** `observability/grafana/dashboards/claims-overview.json` and `observability/prometheus/alerts.yml` (API down, 5xx > 5%, p95 > 2 s, DB pool saturation, login-failure spike).

## Project structure

```
backend/src/main/java/com/srikar/claims
├── config/        App config, request logging filter, demo data
├── domain/        JPA entities (User, Claim, ClaimStatusHistory, ClaimDocument), enums
├── exception/     ErrorCode, exception types, GlobalExceptionHandler
├── repository/    Spring Data JPA
├── security/      JWT config, TokenService, AuthService, LoginAttemptService, SecurityConfig
├── service/       ClaimService, DocumentService, ClaimAccessPolicy, UserService
├── storage/       DocumentStorage (local / S3)
└── web/           Controllers and DTOs
backend/src/main/resources/db/migration   Flyway SQL
frontend/          React app + tests
infra/terraform/   AWS infrastructure
observability/     Prometheus config + alerts, Grafana provisioning + dashboard
docs/              Requirements, user stories, test plan, test cases, guidelines, architecture, ADRs, interview guide
```

## Documentation
[Requirements](docs/01-requirements.md) · [User stories](docs/02-user-stories.md) · [Test plan](docs/03-test-plan.md) · [Test cases](docs/04-test-cases.md) · [Coding guidelines](docs/05-coding-guidelines.md) · [Architecture](docs/architecture.md) · [ADRs](docs/adr/) · [Changelog](CHANGELOG.md) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md)
