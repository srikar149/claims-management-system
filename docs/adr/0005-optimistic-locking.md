# 0005: Optimistic locking for concurrent claim updates

**Status:** Accepted

## Context
Two people can act on the same claim at the same time. For example, an admin reassigns a claim while the adjuster is approving it, or a customer edits a claim while the adjuster requests more information. Without protection, the last write silently overwrites the first ("lost update").

## Decision
- `Claim` has a `@Version` column. Hibernate adds `WHERE version = ?` to every update and increments the version.
- If another transaction changed the row first, the update affects 0 rows and Spring throws `OptimisticLockingFailureException`. `GlobalExceptionHandler` maps it to **409 `CONCURRENT_MODIFICATION`** ("The claim was changed by someone else. Reload it and try again.").

## Consequences
- **Good:** no database locks are held while a user is deciding; conflicts are rare and resolved by retrying; no data is silently lost.
- **Trade-off:** the client must handle 409 by reloading. The UI already shows the message.
- **Why not pessimistic locking (`SELECT ... FOR UPDATE`)?** It holds row locks for the transaction, risks deadlocks, and isn't needed for low-contention, human-paced workflows like claims.
