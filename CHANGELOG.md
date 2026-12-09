# Changelog

All notable changes to this project. Format based on [Keep a Changelog](https://keepachangelog.com/); versions follow [Semantic Versioning](https://semver.org/).

## [2.1.0] - 2026-11-29

### Added
- Redesigned React portal: split sign-in page with demo accounts, role-aware work queues, status filter chips with counts, search, and a claims board with a mini progress track on every row.
- Claim journey tracker (Filed → In review → Decision → Paid) with dates from the status history, and a "What happens next" panel for each role and status.
- Slide-over claim detail with assignment, decision controls, drag-and-drop document upload and an activity timeline; modal for filing a claim; toast notifications.
- Public Sans and Source Serif 4 bundled as npm packages (no CDN); responsive layout, visible keyboard focus, reduced-motion support.
- 6 new frontend tests for the journey tracker and decision form (26 total).

### Fixed
- `prometheusEndpointExposesBusinessMetrics` returned 404 because Spring Boot turns off metrics export in tests; the integration test now uses `@AutoConfigureObservability`.

## [2.0.0] - 2026-11-29

### Added
- JWT authentication (`POST /api/auth/login`, HS256, 60-minute tokens) using the Spring Security OAuth2 resource server.
- Brute-force protection: account lockout after 5 failed logins in 15 minutes (`429 ACCOUNT_LOCKED`).
- Claim documents: upload, list and download PDF/JPEG/PNG with magic-byte validation, stored locally or in S3.
- Optimistic locking on claims (`409 CONCURRENT_MODIFICATION`).
- Flyway migrations with indexes for every list query.
- Prometheus metrics (`/actuator/prometheus`), including business metrics; Grafana dashboard; Prometheus alert rules.
- Testcontainers test against PostgreSQL 16.
- Terraform for AWS (CloudFront, ALB, ECS Fargate, RDS, S3, Secrets Manager, ECR, GitHub OIDC) and a deploy workflow.
- Architecture docs with diagrams, ADRs and an interview guide.

### Changed
- **Breaking:** HTTP Basic authentication replaced by Bearer tokens.
- Hibernate no longer creates the schema (`ddl-auto=none`).
- Access log shows the authenticated user from the verified token.

### Fixed
- Unknown URLs, wrong HTTP methods and wrong content types return 404/405/415 instead of 500.

## [1.0.0] - 2026-11-28

### Added
- Claims REST API with role-based access (customer, adjuster, admin) and the claim workflow with audit history.
- React UI, structured request/error logging, Docker setup, GitHub Actions CI.
- SDLC documentation: requirements, user stories, test plan, test cases, coding guidelines.
