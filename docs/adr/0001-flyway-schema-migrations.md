# 0001: Flyway owns the database schema

**Status:** Accepted

## Context
The first version let Hibernate create tables (`ddl-auto: update`). That's convenient, but it can't rename or drop columns, can't backfill data, can't be reviewed in a pull request, and behaves differently on H2 and PostgreSQL. Production schema changes need to be versioned, repeatable and reviewed.

## Decision
- All schema changes are SQL migrations in `backend/src/main/resources/db/migration` (`V1__initial_schema.sql`, `V2__...`). Flyway applies them on startup and records them in `flyway_schema_history`.
- Hibernate only maps the schema: `spring.jpa.hibernate.ddl-auto=none`.
- Migrations use SQL that works on both PostgreSQL (production) and H2 (local runs and fast tests).
- Indexes match the query patterns in `ClaimRepository`: role-scoped lists sorted by `created_at DESC`.
- `PostgresIntegrationTest` runs the migrations against real PostgreSQL 16 (Testcontainers) on every CI build.

## Consequences
- **Good:** schema changes are reviewed like code; every environment ends up identical; rollouts are predictable.
- **Cost:** every entity change needs a matching migration. A forgotten migration fails at runtime, so the Testcontainers test is the guard.
- **Rule:** never edit an applied migration. Always add a new `V<n>__description.sql`.

## Alternatives considered
- **Liquibase:** similar capabilities, but XML/YAML changelogs are harder to review than plain SQL.
- **`ddl-auto: update`:** rejected for the reasons above.
