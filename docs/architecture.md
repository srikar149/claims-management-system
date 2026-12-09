# Architecture

## Components

```mermaid
flowchart TB
    subgraph client["Browser"]
        ui["React 18 SPA<br/>(JWT kept in memory)"]
    end

    subgraph api["Spring Boot API"]
        direction TB
        filter["RequestLoggingFilter<br/>request id + access log"]
        sec["Spring Security<br/>JWT resource server, @PreAuthorize"]
        web["Controllers + DTOs<br/>Auth / Claims / Documents / Admin"]
        svc["Services<br/>ClaimService (workflow rules)<br/>DocumentService (validation)<br/>AuthService + LoginAttemptService"]
        repo["Spring Data JPA repositories"]
        store["DocumentStorage<br/>local disk | S3"]
        err["GlobalExceptionHandler<br/>ApiError + errorCode log line"]
        filter --> sec --> web --> svc --> repo
        svc --> store
        web -.-> err
    end

    db[("PostgreSQL<br/>schema by Flyway")]
    s3[("S3 bucket")]
    prom["Prometheus + Grafana"]
    mon["Incident Monitor<br/>(separate repo)"]

    ui -->|"HTTPS /api/*  Bearer JWT"| filter
    repo --> db
    store --> s3
    prom -->|"/actuator/prometheus"| api
    mon -->|"logs + /actuator/health + metrics"| api
```

Layering rule: controllers handle HTTP only, services hold all business rules and authorization checks (ownership, assignment), and repositories handle data access. Entities never leave the service layer; controllers return DTO records.

## Login and an authenticated request

```mermaid
sequenceDiagram
    autonumber
    participant B as Browser
    participant A as AuthController
    participant L as LoginAttemptService
    participant M as AuthenticationManager
    participant T as TokenService
    participant C as ClaimController

    B->>A: POST /api/auth/login {username, password}
    A->>L: checkNotLocked(username)
    alt locked (5 failures in 15 min)
        L-->>B: 429 ACCOUNT_LOCKED
    end
    A->>M: authenticate (BCrypt)
    alt wrong password / unknown user
        A->>L: recordFailure
        A-->>B: 401 INVALID_CREDENTIALS
    end
    A->>T: issue(user)
    T-->>B: 200 {accessToken (HS256, 60 min), user}
    B->>C: GET /api/claims  Authorization: Bearer <jwt>
    Note over C: Resource server verifies signature + expiry,<br/>roles claim -> ROLE_* authorities
    C-->>B: 200 claims visible to this role
```

## Claim lifecycle

```mermaid
stateDiagram-v2
    [*] --> SUBMITTED: customer submits
    SUBMITTED --> UNDER_REVIEW: adjuster assigned and starts review
    UNDER_REVIEW --> APPROVED: approvedAmount ≤ amountClaimed
    UNDER_REVIEW --> REJECTED: note required
    UNDER_REVIEW --> INFO_REQUESTED: note required
    INFO_REQUESTED --> UNDER_REVIEW: customer updates claim
    APPROVED --> PAID: admin only
    REJECTED --> [*]
    PAID --> [*]
```

Every transition writes a `claim_status_history` row (who, when, why) and increments `claims_status_transitions_total{from,to}`.

## Document upload

```mermaid
sequenceDiagram
    participant B as Browser
    participant D as DocumentService
    participant S as DocumentStorage (S3)
    participant DB as PostgreSQL

    B->>D: POST /api/claims/{id}/documents (multipart)
    D->>D: access check, claim not closed, < 20 documents
    D->>D: type allow-list + magic-byte check, ≤ 10 MB, sanitize name
    D->>S: store(claims/{id}/{uuid})
    D->>DB: insert claim_documents (sha256, size, key)
    alt insert fails
        D->>S: delete(key)  (compensation)
    end
    D-->>B: 201 DocumentResponse
```

## Data model

```mermaid
erDiagram
    USERS ||--o{ CLAIMS : "files (customer)"
    USERS ||--o{ CLAIMS : "reviews (adjuster)"
    CLAIMS ||--o{ CLAIM_STATUS_HISTORY : "audit trail"
    CLAIMS ||--o{ CLAIM_DOCUMENTS : attachments

    USERS { bigint id PK
            varchar username UK
            varchar password_hash
            varchar role
            boolean active }
    CLAIMS { bigint id PK
             varchar claim_number UK
             varchar policy_number
             varchar claim_type
             numeric amount_claimed
             numeric amount_approved
             varchar status
             bigint customer_id FK
             bigint adjuster_id FK
             bigint version }
    CLAIM_STATUS_HISTORY { bigint id PK
                           bigint claim_id FK
                           varchar from_status
                           varchar to_status
                           varchar changed_by
                           timestamptz changed_at }
    CLAIM_DOCUMENTS { bigint id PK
                      bigint claim_id FK
                      varchar file_name
                      varchar content_type
                      bigint size_bytes
                      varchar sha256
                      varchar storage_key UK }
```

## Deployment

See [infra/README.md](../infra/README.md) for the AWS architecture (CloudFront, ALB, ECS Fargate, RDS, S3, Secrets Manager, GitHub OIDC) and [docs/adr](adr/) for the reasoning behind each decision.
