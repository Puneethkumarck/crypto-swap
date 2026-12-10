# Tasks

## 1. Domain

- [x] 1.1 Add `RetriedPosting`, `PostingRetry` and `PostingRetryOrder`, each with its own unit test of its guards, and verify the tests pass
- [x] 1.2 Add `postingRetries` to `UnassignedDeposit` and the two transitions (`DEPOSIT_POSTING_FAILED → DEPOSIT_POSTING_TRIGGERED`, `RETURN_POSTING_FAILED → RETURN_POSTING_TRIGGERED`). Add `postingRetried(order, clock)` with its status guard (`PostingRetryNotOfferedException`), and `isReplayOf(PostingRetryOrder)` (`IdempotencyException.postingRetryKeyReused`). Verify with `UnassignedDepositTest` cases for:
  - both retries, with their published requests compared whole;
  - every status that is not offered, `DROP_POSTING_FAILED` included;
  - replay and key reuse;
  - a retry refused again giving `…:3`;
  - a deposit retry followed by a return-Posting retry giving `…:1:2`;
  - a return attempt 2 retry giving `…:2:2`;
  - a dropped deposit's retried Posting `POSTED` chaining to the mirror;
  - `awaitedReference()` naming the numbered reference
- [x] 1.3 Add the transition-table test for the two new transitions in the state machine test, and verify it passes
- [x] 1.4 Add `UnassignedDepositCommandHandler.retryPosting`: replay, then guard, then save, publish and the `RETRY_UNASSIGNED_POSTING` action keyed by the key. Add `RETRY_UNASSIGNED_POSTING` to both `OperatorActionType` enums. Verify with `UnassignedDepositCommandHandlerTest` cases:
  - the write;
  - `shouldWriteNothing…` for a replay;
  - 422 key reuse;
  - not offered;
  - not found
- [x] 1.5 Add a `UnassignedDepositPostedHandlerTest` case: a refusal of the earlier reference after a retry changes nothing; `POSTED` for the retried reference completes. Verify it passes

## 2. Persistence

- [x] 2.1 Add `V21__121_unassigned_posting_retry.sql` (child table unique on deposit and key), `UnassignedDepositPostingRetryEmbeddable`, and the entity and mapper fields. Verify with a round trip of a deposit holding both kinds of retry in `UnassignedDepositRepositoryAdapterIntegrationTest`

## 3. Route

- [x] 3.1 Add `OpsRoutes.RETRY_UNASSIGNED_POSTING` and `RetryUnassignedPostingRequest` (reason: `@NotBlank`, at most 255 characters, well-formed Unicode) to `exchange-service-api`, and its invalid-request provider to the service's test fixtures (the return request has no `-api` fixtures either). Add error code `POSTING_RETRY_NOT_OFFERED` (`CSW-EXC-0038`, 409) in `GlobalExceptionHandler`
- [x] 3.2 Add the controller method and mapper (`toPostingRetryOrder`). Pin the route in `RouteAdmissionIntegrationTest`. Verify with `UnassignedDepositControllerIntegrationTest` cases:
  - 200 with the published request and action;
  - replay;
  - 422;
  - 409 `CSW-EXC-0038`;
  - 404;
  - invalid requests through the invalid-request provider;
  - 401;
  - an audit write broken by a temporary check constraint, rolling back;
  - two keys at once
- [x] 3.3 Read the `RETRY_UNASSIGNED_POSTING` action back through `GET /ops/v1/operator-actions?subjectType=UNASSIGNED_DEPOSIT` in `UnassignedDepositControllerIntegrationTest`, as the return's action is read back there, once for a retry and once for a replayed retry, and verify it passes

## 4. Business tests and docs

- [x] 4.1 Add business tests to `UnassignedDepositBusinessTest`: deposit Posting refused, retried and recorded; return Posting refused, retried and recorded; retry from `DEPOSIT_POSTING_COMPLETED` answering 409. Each uses its own transfer ID and address, and verify they pass
- [x] 4.2 Update the exchange-service row of `docs/agents/harness.md`'s Layout table with the retry route, its numbered references and its action. Verify with `grep -n posting-retry docs/agents/harness.md`
- [x] 4.3 Run `make fast` and verify it exits 0
