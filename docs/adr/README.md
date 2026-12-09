# Architecture Decision Records

Short records of significant design decisions: the context, what was decided, and the trade-offs accepted. Format: [Michael Nygard's ADR template](https://cognitect.com/blog/2011/11/15/documenting-architecture-decisions).

| # | Decision | Status |
|---|---|---|
| [0001](0001-flyway-schema-migrations.md) | Flyway owns the database schema | Accepted |
| [0002](0002-jwt-authentication-and-lockout.md) | Stateless JWT authentication with login lockout | Accepted |
| [0003](0003-document-storage.md) | Pluggable document storage (local disk / S3) with content validation | Accepted |
| [0004](0004-aws-deployment-architecture.md) | CloudFront + ALB + ECS Fargate + RDS, without a NAT gateway | Accepted |
| [0005](0005-optimistic-locking.md) | Optimistic locking for concurrent claim updates | Accepted |
| [0006](0006-observability.md) | Metrics in Prometheus, logs in the incident monitor | Accepted |
