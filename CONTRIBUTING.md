# Contributing

## Workflow
1. Open or pick a GitHub issue (user story or bug).
2. Branch from `main`: `feature/<issue>-short-name` or `fix/<issue>-short-name`.
3. Make the change with tests, following [docs/05-coding-guidelines.md](docs/05-coding-guidelines.md).
4. Run everything locally (below), then open a pull request using the template.
5. Merge when CI is green and the PR is reviewed. Deploys run automatically from `main`.

## Run the checks locally (macOS)

```bash
cd backend && mvn verify                  # unit + API tests, JaCoCo report in target/site/jacoco
cd frontend && npm test && npm run build
cd infra/terraform && terraform fmt -recursive && terraform validate
```

`PostgresIntegrationTest` needs Docker Desktop running; without Docker it's skipped.

## Commit messages
Imperative mood, reference the issue: `Add document upload size limit (#42)`.

## Database changes
Add a new Flyway migration `V<n>__<description>.sql`. Never edit one that's already merged.
