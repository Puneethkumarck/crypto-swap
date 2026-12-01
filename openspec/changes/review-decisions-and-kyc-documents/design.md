# Design

## Context

compliance-service already keeps the screening half of the compliance record (`address_screening`, `deposit_screening`) and answers `GET /internal/v1/compliance-records/{exchangeId}` (#11, #20). Both screening entries are append-only records with no lifecycle (`AddressScreening`, `DepositScreening`). See proposal.md for why the review half is needed now.

Constraints that shape the approach:

- **ADR-0014** names exactly these two operator actions as synchronous state changes on compliance-service, "because the decision must be on record before the state machine applies it", each carrying an idempotent reference. The Architecture standard's line that no other state change crosses services synchronously is overridden there (ADR-0010: the ADR wins). The issue's owner comment and the parent spec's Ops Console section say the same.
- **ADR-0017**: the routes live under `/internal/v1/**`, admitted by the private network; operator access to exchange-service's Ops Console is still open (#35), so compliance-service cannot authenticate the operator.
- **Architecture standard, idempotency keys**: a POST that starts an irreversible operation requires an `Idempotency-Key` header of 3 to 36 characters, stored with a unique constraint on (owner, key); the request that creates the entry answers 201 (Coding standard, REST controllers) and a repeat with the same payload answers the original with 200; a different payload throws `IdempotencyException`, answered 422.

## Goals / Non-Goals

**Goals:**
- Record a review decision and a KYC document link once per Exchange and key, race-safe through the database.
- Return both in the compliance record read and through `compliance-service-client`.

**Non-Goals:**
- Checking the Exchange's existence or Status: compliance-service holds no Exchange data, and exchange-service applies the decision only after this call answers.
- Publishing an event about a review: nothing consumes one, and exchange-service applies the decision from the call's answer. An event would make the entry a standard aggregate (learning #23); it is not one.
- Authenticating the operator, storing the KYC document itself, or an exchange-service caller (the Ops Console comes with #35 and later issues).

## Decisions

### Append-only entries, like the screenings
`ReviewDecision` and `KycDocumentLink` are records in a new `domain.review` package with an internal time-based `id`, a time-based `publicId`, the Exchange ID, the idempotency key, their fields and the recorded time; each made by `createNew`, with a package-private builder, as `DepositScreening` is. They have no lifecycle, so no state machine, status history or `ChangeResult`, which the Architecture standard requires only of an aggregate with states. Alternative: a full aggregate; rejected, as nothing moves between states and nothing reads a status.

### Outcome is its own enum
`ReviewOutcome { RELEASE, REFUND }`, in the domain and in `-api`. The screening `Decision` (proceed, hold, refuse) is the Compliance policy's answer, not an operator's, and stretching it would let a review say "hold".

### Idempotency key in a header, scoped to the Exchange
Both routes take the standard's `Idempotency-Key` header, 3 to 36 visible ASCII characters (`[!-~]{3,36}`, so no spaces that a proxy could trim), read and checked by an `IdempotencyKeyArgumentResolver` in `application.controller.record.argumentresolver` for a parameter marked `@IdempotencyKeyHeader` (Coding standard, REST controllers), registered by `WebConfiguration`. The tables have a unique key on (`exchange_id`, `idempotency_key`), the key column compared byte for byte (`utf8mb4_0900_bin`) as the screening references are. exchange-service can use the Stage name, or a short counter, as the key, since the Exchange ID is already the owner. Alternative: an idempotent `reference` in the body unique across Exchanges, as deposit screening requests carry; rejected because the standard governs HTTP POSTs and a 36-character limit cannot hold an Exchange ID plus a Stage.

What counts as "the same payload": the outcome and the operator for a decision; the document reference and the operator for a KYC link. A difference in any of them throws `IdempotencyException`, answered 422 with the new code `CSW-CMP-0008` (`IDEMPOTENCY_KEY_REUSED`).

### Race-safe recording, as deposit screening does it
`ReviewService` (domain, not transactional) reads the entry by Exchange ID and key through `ReviewQueryHandler`; if one is there it compares and returns it or throws. Otherwise `ReviewCommandHandler.recordDecision` (`@Transactional`) saves through the repository port, whose adapter calls `saveAndFlush` and turns a breach of the unique key into `DuplicateIdempotencyKeyException`. The service catches that outside the failed transaction, reads the winner again and compares, so of two concurrent identical calls one answers 201 and the other 200, with one row, and a concurrent different one gets 422. The adapter recognises the key by its name in the `DataIntegrityViolationException`'s most specific cause, as `ComplianceRecordRepositoryAdapter.saveDeposit` does (under JPA it is never a `DuplicateKeyException`, learning #19), and rethrows any other integrity failure.

### Time from the injected clock, truncated to microseconds
The recorded time is `clock.instant().truncatedTo(MICROS)`, so the first answer and a replay's answer (read back from `DATETIME(6)`) are equal on Linux too (learning #17).

### Routes on the existing compliance record controller
`POST /internal/v1/compliance-records/{exchangeId}/review-decisions` and `.../kyc-documents` sit beside the `GET` in `InternalComplianceRecordController`, so the record's read and writes share one resource. Bodies: `ReviewDecisionRequest(outcome, operator)` and `KycDocumentLinkRequest(documentReference, operator)`; answers `ReviewDecisionResponse` and `KycDocumentLinkResponse` with the Exchange ID, the key, the fields and the time. `ReviewService` answers a `RecordedEntry` that says whether this request created the entry or found it on record (a replay, or a concurrent request that won the key); the controller answers 201 for the first and 200 for the second. A missing header (`MissingRequestHeaderException`, thrown by the resolver) and a header that breaks its pattern (`InvalidIdempotencyKeyException`) are answered 400 `CSW-CMP-0001` with the header named in the errors, instead of the generic `CSW-CMP-0006`. The header is checked before the body. `RouteAdmissionIntegrationTest` pins the two new routes.

### Compliance record read
`ComplianceRecord` gains `reviewDecisions` and `kycDocuments`, read by `ComplianceRecordQueryHandler` through the review repository port, oldest first (`decided_at` or `linked_at`, then `id`). `ComplianceRecordResponse` gains the two lists. The `-api` module has no published baseline yet (`complianceServiceApiBaselineVersion` is empty), so adding record components is not compared by japicmp, and no other service uses the response yet.

### Bounds
Operator: not blank, at most 128 characters. Document reference: not blank, at most 256 characters (a mail archive path or message ID). Both columns are `utf8mb4_0900_bin`.

## Risks / Trade-offs

- [The operator string is whatever exchange-service sends] → stated in the spec; operator authentication is decided with #35, and the column holds what the Ops Console's identity will be.
- [The key is per Exchange, so a caller reusing a key across the two routes is not detected] → each route has its own table and key space; a decision and a KYC link under the same key are both recorded, which is harmless.
- [Two different decisions for one Exchange under two keys are both recorded] → intended: an Exchange can enter Verifying more than once (a second deposit); the record keeps every decision, and exchange-service applies only the one it asked for.

## Migration Plan

Flyway `V3__37_create_review_decision_and_kyc_document.sql` adds two new tables; nothing existing changes. Rolling back the service leaves the tables unused.
