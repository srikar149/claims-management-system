# 0003: Pluggable document storage with content validation

**Status:** Accepted

## Context
Customers attach photos, repair estimates and police reports to claims. Files are user-controlled input, which makes them a classic attack surface: oversized uploads, executables renamed to `.pdf`, and path traversal in file names. Files shouldn't live in the database, and production storage (S3) differs from local development.

## Decision
- A `DocumentStorage` interface with two implementations chosen by `app.storage.type`:
  - `local`: a directory on disk (development, tests, docker compose).
  - `s3`: a private S3 bucket with server-side encryption. Credentials come from the ECS task role, never from config.
- The database holds metadata only: file name, type, size, SHA-256, storage key, uploader, time.
- **Validation before storage:**
  - Only PDF, JPEG and PNG are allowed.
  - The file's first bytes ("magic number") must match the declared type, so an `.exe` renamed to `.pdf` is rejected with 422.
  - Max 10 MB, enforced both by the servlet multipart limit and in the service.
  - Max 20 documents per claim.
  - File names are reduced to a safe character set; storage keys are server-generated UUIDs (`claims/{claimId}/{uuid}`), so client input never becomes a path.
- **Consistency:** the file is stored first, then the metadata row is inserted. If the insert fails, the stored file is deleted (a compensating action), so no orphaned files are left.
- Downloads go through the API, which applies the same access rules as the claim itself (owner, assigned adjuster or admin).

## Consequences
- **Good:** no code changes between laptop and AWS; storage can be tested with a temp directory; S3 gives durability, versioning and encryption.
- **Trade-off:** downloads stream through the API instead of going straight to S3. Pre-signed S3 URLs would offload that traffic, at the cost of links that work for anyone until they expire.
- **Next step:** malware scanning (for example with Amazon GuardDuty Malware Protection for S3) before a document is marked available.
