# Test Cases

Status column: fill in after each execution cycle (Pass / Fail / Blocked). "Auto" names the automated test that covers the case.

| ID | Req | Title | Preconditions | Steps | Expected result | Priority | Auto |
|---|---|---|---|---|---|---|---|
| TC-AUTH-01 | FR-01 | Register new customer | Username not taken | POST `/api/auth/register` with valid data | 201, role CUSTOMER | Must | `newCustomer()` helper |
| TC-AUTH-02 | FR-01 | Duplicate username | User exists | Register same username | 409 `USERNAME_TAKEN` | Must | `duplicateUsernameIsConflict` |
| TC-AUTH-03 | FR-02 | No token | n/a | GET `/api/claims` without `Authorization` | 401 | Must | `requestWithoutTokenIsUnauthorized` |
| TC-AUTH-04 | FR-17 | Wrong password | User exists | POST `/api/auth/login` with wrong password | 401 `INVALID_CREDENTIALS` | Must | `wrongPasswordIsUnauthorized` |
| TC-AUTH-05 | FR-16 | Successful login | Demo user | POST `/api/auth/login` | 200, `tokenType` Bearer, `expiresIn` 3600, user role | Must | `loginReturnsBearerTokenAndUser` |
| TC-AUTH-06 | FR-02 | Invalid / tampered token | n/a | Call API with a bad Bearer token | 401 | Must | `invalidTokenIsUnauthorized`, `tokenSignedWithAnotherSecretIsRejected` |
| TC-AUTH-07 | FR-16 | Expired token | Token older than TTL | Call API | 401 | Must | `expiredTokenIsRejected` |
| TC-AUTH-08 | FR-17 | Unknown user | n/a | Log in as a username that doesn't exist | Same 401 message as wrong password | Must | `unknownUserGetsTheSameErrorAsWrongPassword` |
| TC-AUTH-09 | FR-18 | Lockout | New user | 5 wrong logins, then wrong and correct password | 401 ×5, then 429 `ACCOUNT_LOCKED` for both | Must | `accountLocksAfterFiveFailedLogins`, `LoginAttemptServiceTest` |
| TC-AUTH-10 | FR-18 | Lock expires | Locked user | Wait 15 minutes | Login allowed again | Should | `locksAfterMaxFailuresAndUnlocksAfterTheLockPeriod` |
| TC-CLM-01 | FR-03, FR-04 | Submit valid claim | Logged in as customer | POST `/api/claims` | 201, status SUBMITTED, claim number matches `CLM-\d{8}-[A-Z2-9]{6}`, `Location` header set | Must | `fullClaimLifecycle` |
| TC-CLM-02 | FR-03 | Submit invalid claim | Logged in as customer | Bad policy number, short description, negative amount, future date | 400 `VALIDATION_FAILED` with an error for each field | Must | `invalidClaimReturnsFieldErrors` |
| TC-CLM-03 | FR-03 | Malformed JSON | Logged in | POST broken JSON | 400 `MALFORMED_REQUEST` | Should | `malformedJsonIsBadRequest` |
| TC-CLM-04 | FR-05 | Customer sees only own claims | Two customers with one claim each | GET `/api/claims` as customer A | Only A's claim returned | Must | `customerListSeesOnlyOwnClaims` |
| TC-CLM-05 | FR-05 | Customer cannot read others' claim | Claim owned by B | GET `/api/claims/{id}` as A | 403 | Must | `customerCannotReadAnotherCustomersClaim` |
| TC-CLM-06 | n/a | Unknown claim | n/a | GET `/api/claims/987654` as admin | 404 `CLAIM_NOT_FOUND` with path | Must | `unknownClaimIsNotFound` |
| TC-CLM-06b | NFR-02 | Unknown endpoint / wrong method / wrong content type | Logged in | GET `/api/does-not-exist`; DELETE `/api/claims`; POST `/api/claims` as text/plain | 404 `ENDPOINT_NOT_FOUND`; 405 `METHOD_NOT_ALLOWED`; 415 `UNSUPPORTED_MEDIA_TYPE` (never 500) | Must | `unknownEndpointIs404NotServerError`, `wrongHttpMethodIs405`, `missingContentTypeIs415` |
| TC-CLM-07 | FR-07 | Edit while submitted | Own claim SUBMITTED | PUT new description/amount | 200, values updated, status unchanged | Must | `ownerCanEditSubmittedClaim` |
| TC-CLM-08 | FR-07 | Edit while under review | Own claim UNDER_REVIEW | PUT | 422 | Must | `cannotEditClaimUnderReview` |
| TC-DOC-01 | FR-19, FR-21 | Upload, list, download | Own open claim | Upload PDF; list; download | 201 with sanitized name; list has 1; download bytes identical with `Content-Disposition` | Must | `documentsCanBeUploadedListedAndDownloaded` |
| TC-DOC-02 | FR-20 | Disguised file | Own open claim | Upload text bytes declared as PDF | 422 `INVALID_DOCUMENT` | Must | `disguisedFilesAreRejected`, `rejectsDisallowedOrMismatchedFiles` |
| TC-DOC-03 | FR-21 | Other customer's document | Claim owned by A | B downloads A's document | 403 | Must | `documentsCanBeUploadedListedAndDownloaded` |
| TC-DOC-04 | FR-19 | Size and count limits | n/a | Upload > 10 MB; 21st document | 413 `PAYLOAD_TOO_LARGE`; 422 | Must | `rejectsEmptyAndOversizedFiles`, `perClaimLimitIsEnforced` |
| TC-DOC-05 | FR-20 | Path traversal in name | n/a | Upload `../../etc/passwd` | Stored as `passwd`; key is server-generated | Must | `sanitizesFileNames`, `refusesKeysThatEscapeTheBaseDirectory` |
| TC-DOC-06 | FR-19 | Storage failure | Storage down | Upload | 503 `STORAGE_UNAVAILABLE`; no DB row; no orphan file on DB failure | Should | `storageFailureIsReportedAs503`, `failedDatabaseInsertRemovesTheStoredFile` |
| TC-WF-01 | FR-08 | Assign adjuster | Admin, claim SUBMITTED | POST `/assign` with adjuster id | 200, adjuster shown | Must | `fullClaimLifecycle` |
| TC-WF-02 | FR-08 | Assign non-adjuster | Admin | Assign a customer's id | 422 | Must | `rejectsNonAdjuster` |
| TC-WF-03 | FR-10 | Review without adjuster | Claim unassigned | Admin sets UNDER_REVIEW | 422 "Assign an adjuster" | Must | `cannotStartReviewWithoutAdjuster` |
| TC-WF-04 | FR-09, FR-11 | Approve within limit | Assigned, UNDER_REVIEW | Approve with amount ≤ claimed | 200, APPROVED, approved amount stored | Must | `fullClaimLifecycle` |
| TC-WF-05 | FR-11 | Approve above claimed | Assigned, UNDER_REVIEW | Approve with amount > claimed | 422 | Must | `approvedAmountCannotExceedClaimed` |
| TC-WF-06 | FR-12 | Reject without note | Assigned, UNDER_REVIEW | Reject with blank note | 422 | Must | `rejectRequiresNote` |
| TC-WF-07 | FR-07, FR-12 | Info request round trip | Assigned, UNDER_REVIEW | Adjuster requests info; customer updates | Status INFO_REQUESTED then UNDER_REVIEW | Must | `infoRequestedThenCustomerUpdateReturnsClaimToReview` |
| TC-WF-08 | FR-09 | Invalid transition | Claim SUBMITTED | Admin sets PAID | 409 `INVALID_STATUS_TRANSITION` | Must | `invalidTransitionIsConflict` |
| TC-WF-09 | FR-13 | Adjuster marks paid | Claim APPROVED | Adjuster sets PAID | 403 | Must | `onlyAdminCanMarkPaid` |
| TC-WF-10 | FR-14 | Audit history | Claim taken to PAID | GET `/history` | 4 entries in order SUBMITTED, UNDER_REVIEW, APPROVED, PAID | Must | `fullClaimLifecycle` |
| TC-SEC-01 | FR-09 | Customer changes status | Own claim | POST `/status` | 403 `ACCESS_DENIED` | Must | `customerCannotApproveClaims` |
| TC-SEC-02 | FR-05 | Unassigned adjuster | Claim assigned to adjuster1 | adjuster2 changes status | 403 | Must | `adjusterNotAssignedIsForbidden` |
| TC-SEC-03 | FR-15 | Admin endpoints | Logged in as adjuster | GET `/api/admin/users` | 403 | Must | `nonAdminCannotUseAdminEndpoints` |
| TC-SEC-04 | NFR-01 | Password and token not logged | Any authenticated request | Inspect `logs/claims-app.log` | Only the username appears | Must | `neverLogsTheAuthorizationHeader` |
| TC-SEC-05 | NFR-03 | Log injection | Username containing newline | Send request | Log line has the newline stripped | Should | `stripsCharactersThatCouldForgeLogLines` |
| TC-OBS-01 | NFR-04 | Request id | Any request | Check response headers | `X-Request-Id` present and matches log line | Should | `meReturnsCurrentUserAndResponsesCarryRequestId` |
| TC-OBS-03 | NFR-08 | Prometheus metrics | App running, one claim submitted | GET `/actuator/prometheus` | Contains `claims_submitted_total` and `http_server_requests_seconds_bucket` | Should | `prometheusEndpointExposesBusinessMetrics` |
| TC-DB-01 | NFR-09 | Migrations on PostgreSQL | Docker running | Start app against PostgreSQL 16 | Flyway applies V1; login and claim submission work | Must | `PostgresIntegrationTest` |
| TC-OBS-02 | NFR-03 | Health endpoint | App running | GET `/actuator/health` without auth | 200 `{"status":"UP"}` | Must | `healthEndpointIsPublic` |
| TC-UI-01 | FR-09 | UI shows correct actions per role | n/a | Open claim as each role | Customer: none; assigned adjuster: decision actions; admin: PAID on approved | Should | `api.test.js` |
