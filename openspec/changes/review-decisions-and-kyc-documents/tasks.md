# Tasks

## 1. Contracts (`compliance-service-api`)

- [x] 1.1 Add `ReviewOutcome`, `ReviewDecisionRequest` (`@NotNull` outcome, `@NotBlank @Size(max = 128)` operator), `KycDocumentLinkRequest` (`@NotBlank @Size(max = 256)` document reference, operator as above), `ReviewDecisionResponse` and `KycDocumentLinkResponse`; add `reviewDecisions` and `kycDocuments` lists to `ComplianceRecordResponse`; verify with validation tests over an `Invalid{Request}Provider` in `testFixtures`, beside `ReviewFixtures` for both requests
- [x] 1.2 Add `recordReviewDecision` and `linkKycDocument` to `ComplianceServiceClient` and its Feign interface, sending the `Idempotency-Key` header; verify with `ComplianceServiceClientTest` that the path, header and body are sent, no `Authorization` header is, and a 422 becomes a `ComplianceServiceException` carrying the `ApiError`

## 2. Domain and persistence

- [x] 2.1 Add `domain.review` with `ReviewOutcome`, `ReviewDecision` and `KycDocumentLink` (append-only records, `createNew`, time truncated to microseconds by the caller's clock), `IdempotencyException` and `DuplicateIdempotencyKeyException`; verify with model unit tests (null fields refused, `createNew` sets fresh ids)
- [x] 2.2 Add the `ReviewRecordRepository` port, `ReviewQueryHandler` and `ReviewCommandHandler` (`@Transactional`, clock-stamped), and `ReviewService` that returns the entry on record for the same payload, throws `IdempotencyException` for another, and re-reads after a `DuplicateIdempotencyKeyException`; verify with BDDMockito unit tests for every branch, the command handler's by what it saved
- [x] 2.3 Add Flyway `V3__37_create_review_decision_and_kyc_document.sql` (unique `(exchange_id, idempotency_key)`, byte-wise collation, an index on `(exchange_id, decided_at)` and `(exchange_id, linked_at)`), JPA entities, repositories, MapStruct mappers and `ReviewRecordRepositoryAdapter` that maps a breach of the unique key to `DuplicateIdempotencyKeyException`; verify with mapper unit tests and an integration test on MySQL (round trip, oldest first, duplicate key refused, same key on another Exchange accepted)
- [x] 2.4 Extend `ComplianceRecord` and `ComplianceRecordQueryHandler` with the two lists; verify with `ComplianceRecordQueryHandlerTest`
- [x] 2.5 Prove the race with an integration test of `ReviewService` that records the same decision from two threads at once and gets one row, two equal answers and one of them marked created

## 3. Routes (`application`)

- [x] 3.1 Add the two `POST` routes to `InternalComplianceRecordController` with the `Idempotency-Key` header read by an `IdempotencyKeyArgumentResolver` (`[!-~]{3,36}`), the request mappers and the response mapping of the record's new lists; verify with `InternalComplianceRecordControllerIntegrationTest` (201 and recorded, replay 200 with the same time, 422 `CSW-CMP-0008`, every invalid input 400 `CSW-CMP-0001`, path not a UUID) and mapper unit tests
- [x] 3.2 Add `IDEMPOTENCY_KEY_REUSED` (`CSW-CMP-0008`) to `ErrorCodes`, and to `GlobalExceptionHandler` the 422 answer and the 400 `CSW-CMP-0001` answers for a missing header and a header failing its pattern; verify with `ErrorCodesTest` and the controller test above
- [x] 3.3 Pin the two new routes in `RouteAdmissionIntegrationTest`; verify it passes

## 4. Business tests and docs

- [x] 4.1 Add `ReviewBusinessTest` through `compliance-service-client`: a release decision recorded, retried with one entry on record, reused key refused with 422; a KYC document linked; the compliance record read showing a Recipient Address screening, the decision and the link; verify `make check` runs it green
- [x] 4.2 Update the compliance-service row of `docs/agents/harness.md` to name review decisions and KYC document links; verify by reading the row
- [x] 4.3 Run `make check` and verify it exits 0

## Workflow follow-up

- Review by fresh agents, learnings, archive and the pull request are later steps of `/work-issue`.
