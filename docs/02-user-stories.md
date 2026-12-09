# User Stories and Acceptance Criteria

Format: *As a [role], I want [goal] so that [benefit].* Acceptance criteria use Given / When / Then.

## Epic 1: Account access

**US-01: Register** (FR-01)
As a new customer, I want to create an account so that I can file claims online.
- Given a unique username and valid details, when I register, then my account is created with role CUSTOMER (201).
- Given a username that already exists, when I register, then I get 409 `USERNAME_TAKEN`.

**US-02: Sign in** (FR-02, FR-16, FR-17)
As any user, I want to sign in so that I only see what I am allowed to see.
- Given correct credentials, when I log in, then I receive a Bearer token valid for 60 minutes and my profile.
- Given wrong credentials or an unknown username, when I log in, then I get 401 "Invalid username or password".
- Given no token or an invalid token, when I call a protected endpoint, then I get 401.

**US-10: Brute-force protection** (FR-18)
As the security team, I want accounts locked after repeated failed logins so that passwords can't be guessed.
- Given 5 failed logins within 15 minutes, when anyone tries again, then they get 429 `ACCOUNT_LOCKED`, even with the correct password, until 15 minutes have passed.

## Epic 2: Filing claims

**US-03: Submit a claim** (FR-03, FR-04)
As a customer, I want to submit a claim so that my loss can be reviewed.
- Given valid claim data, when I submit, then the claim is created with status SUBMITTED and a claim number like `CLM-20261128-4F7K2Q`.
- Given an invalid policy number, a future incident date or a non-positive amount, when I submit, then I get 400 with a message for each invalid field.

**US-04: Track my claims** (FR-05, FR-06)
As a customer, I want to see a list of my claims and their status so that I know where each one stands.
- Given claims filed by me and by other customers, when I list claims, then I only see mine.
- Given I open another customer's claim by id, then I get 403.

**US-05: Respond to an information request** (FR-07)
As a customer, I want to update my claim when the adjuster asks for more information so that review can continue.
- Given my claim is INFO_REQUESTED, when I update it, then it moves back to UNDER_REVIEW and the change appears in its history.
- Given my claim is UNDER_REVIEW, when I try to update it, then I get 422.

## Epic 3: Reviewing claims

**US-06: Assign an adjuster** (FR-08)
As an admin, I want to assign claims to adjusters so that work is distributed.
- Given an active adjuster, when I assign them, then the claim shows that adjuster.
- Given a user who is not an adjuster, when I assign them, then I get 422.

**US-07: Review and decide** (FR-09 to FR-12)
As an adjuster, I want to approve, reject or request information on my assigned claims so that customers get a timely decision.
- Given a claim assigned to me in UNDER_REVIEW, when I approve with an amount no greater than the amount claimed, then it becomes APPROVED.
- Given I reject without a note, then I get 422.
- Given a claim not assigned to me, when I try to change its status, then I get 403.
- Given a SUBMITTED claim, when anyone tries to approve it directly, then I get 409 `INVALID_STATUS_TRANSITION`.

**US-08: Mark as paid** (FR-13)
As an admin, I want to mark approved claims as paid so that the claim is closed.
- Given an APPROVED claim, when an adjuster tries to mark it PAID, then they get 403; when an admin does, it becomes PAID.

**US-11: Supporting documents** (FR-19 to FR-21)
As a customer, I want to attach photos and estimates to my claim so that the adjuster has the evidence they need.
- Given an open claim I own, when I upload a PDF under 10 MB, then it's listed on the claim and downloadable with its original (sanitized) name.
- Given a file named `.pdf` that isn't really a PDF, when I upload it, then I get 422 `INVALID_DOCUMENT`.
- Given another customer's claim, when I try to download its documents, then I get 403.

**US-12: Safe concurrent edits** (FR-22)
As an adjuster, I want to be told if someone else changed a claim while I was working on it so that I never overwrite their change.
- Given two users save the same claim version, then the second gets 409 `CONCURRENT_MODIFICATION`.

**US-09: Audit trail** (FR-14)
As an auditor or customer, I want to see every status change so that decisions are transparent.
- Given a claim that went SUBMITTED → UNDER_REVIEW → APPROVED → PAID, when I view its history, then I see four entries in that order with who made each change.

## Sprint plan (2-week sprints, tracked as GitHub Issues)

| Sprint | Stories |
|---|---|
| 1 | US-01, US-02, US-03, project setup, CI pipeline |
| 2 | US-04, US-06, US-07, error handling, logging |
| 3 | US-05, US-08, US-09, React UI, Docker, test pass and bug fixing |
| 4 | US-10 (JWT + lockout), US-11 (documents), US-12 (optimistic locking), Flyway migrations |
| 5 | Observability (Prometheus, Grafana), Terraform AWS environment, deploy pipeline |
