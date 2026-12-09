# Coding Guidelines

These guidelines apply to every change. Reviewers check them in each pull request.

## Structure
- **Layers:** `web` (controllers + DTOs) → `service` (business rules, transactions) → `repository` (Spring Data JPA) → `domain` (entities, enums). Controllers contain no business logic.
- **DTOs at the boundary:** entities are never returned from controllers. Use Java `record` DTOs with Bean Validation annotations.
- **Authorization:** role checks use `@PreAuthorize` on controllers; ownership and assignment checks live in the service so they apply everywhere.

## Naming
- Classes `PascalCase`, methods and fields `camelCase`, constants `UPPER_SNAKE_CASE`.
- REST paths are plural nouns (`/api/claims`), with actions as sub-resources (`/api/claims/{id}/status`).

## Database
- Every schema change is a new Flyway migration `backend/src/main/resources/db/migration/V<n>__<description>.sql`. Never edit a migration that has been merged.
- Write SQL that runs on both PostgreSQL and H2; `PostgresIntegrationTest` proves it on PostgreSQL.
- Add an index for every new query pattern that filters or sorts large tables.

## Security
- No secrets in code or `application.yml` defaults for production; use environment variables injected from Secrets Manager.
- Treat every client value as untrusted: validate DTOs with Bean Validation, sanitize file names, never build file paths or SQL from input.

## Errors
- Throw a subclass of `ApiException` with an `ErrorCode` for expected failures. Never return `null` to signal an error.
- Add new error codes to `ErrorCode`; never change the meaning of an existing code (the monitoring tool depends on them).

## Logging
- Use SLF4J with `key=value` pairs: `log.info("event=CLAIM_SUBMITTED claimNumber={} user={}", ...)`.
- Never log passwords, full `Authorization` headers or personal data beyond the username.
- `INFO` for business events, `WARN` for client errors (4xx), `ERROR` with the exception for server errors (5xx).

## Testing
- Every new business rule gets a unit test in `ClaimServiceTest` and, if it changes an HTTP response, an API test in `ClaimApiIntegrationTest`.
- Test names describe behaviour: `approvedAmountCannotExceedClaimed`, not `test3`.

## Git and reviews
- Branch per issue: `feature/US-07-approve-claim`, `fix/123-wrong-status-code`.
- Commit messages: imperative mood, reference the issue (`Add approval amount validation (#14)`).
- A pull request needs green CI and one review before merge.
