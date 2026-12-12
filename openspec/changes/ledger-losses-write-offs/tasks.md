# Tasks

## 1. ledger-service: the `LOSSES` account

- [ ] 1.1 `AccountTest`: expect `LOSSES` with normal side debit; add `LOSSES` to `Account` (domain, `Counts.WHAT_WE_LOSE`) and to `ledger-service-api`'s `Account`
- [ ] 1.2 Add a `LOSSES` Posting to the ledger-service fixtures (`PostingFixtures` in `testFixtures` and in `ledger-service-api`'s fixtures) and a `PostingTest` case posting `LOSSES` debit against `CUSTODY` credit
- [ ] 1.3 Business test in `PostingRequestBusinessTest`: a request debiting `LOSSES` 0.01 BTC and crediting `CUSTODY` 0.01 BTC is posted, its `POSTED` result published, and `BalanceBusinessTest` (or the same test) reads `LOSSES` in BTC as `0.010000000000000000`

## 2. exchange-service: the write-off aggregate

- [ ] 2.1 Add `LOSSES` to both `LedgerAccount` enums (domain and `exchange-service-api`), and `WRITE_OFF` to `SubjectType`, and `APPROVE_WRITE_OFF`, `REJECT_WRITE_OFF`, `RETRY_WRITE_OFF_POSTING` to `OperatorActionType`; fix any mapper or exhaustive-switch test that lists them
- [ ] 2.2 `WriteOffTest` (test-first) and `domain.writeoff.model.core`: `WriteOff` with `Status`, static `StateMachine`, `StatusHistory`, `WriteOffOrder`/`WriteOffAction`, `createNew` guards (subject, positive amount, credited account not `LOSSES`), `entries()`, `postingReference`/`awaitedReference`, `isPostingReference`, `isReplayOf`, `approved`, `rejected`, `postingRetried` (409 exception when not offered), `posted(outcome)`; `WriteOffChangeResult`, `WriteOffPostingRequested` event, `WriteOffStateMachineException`, `WriteOffNotFoundException`, `WriteOffActionNotOfferedException`, `IdempotencyException.writeOffKeyReused`; a `WriteOffFixtures` in `testFixtures` building write-offs in each status through the transitions
- [ ] 2.3 Add `WriteOff` transitions to the state machine transition tests that list every aggregate's table, if such a list exists

## 3. exchange-service: persistence

- [ ] 3.1 `V27__186_add_exchange_write_off.sql`: `exchange_write_off`, `exchange_write_off_history`, `exchange_write_off_order`, `exchange_write_off_view`
- [ ] 3.2 `WriteOffRepository` port (`save`, `getAndLock`, `findByPublicId`, `findByOrigin`, `findAll(ListWriteOffsQuery)`) and its JPA adapter with entities and MapStruct mapper; `WriteOffRepositoryAdapterIntegrationTest` round-trips each status with history and orders, finds by origin, refuses a second origin, and pages the view newest first

## 4. exchange-service: domain handlers

- [ ] 4.1 `WriteOffCommandHandlerTest` (test-first) and `WriteOffCommandHandler.record`: saves `PENDING`, logs ERROR, answers the existing write-off for a known origin without saving
- [ ] 4.2 `WriteOffCommandHandler.approve`, `reject`, `retryPosting`: lock, replay check, change, save, publish, keyed `OperatorAction`; tests for each, for the replay (`shouldWriteNothing...`), the 409, the 404 and the 422
- [ ] 4.3 `WriteOffPostedHandlerTest` (test-first) and `WriteOffPostedHandler`: posted and refused results, ERROR on refusal, a result for another reference or a moved-on write-off ignored, a result applied twice writing nothing, unknown write-off and mismatched subject throwing `WriteOffNotFoundException`
- [ ] 4.4 `WriteOffQueryHandler` with `WriteOffSummary` and `WriteOffPage` for the list

## 5. exchange-service: messaging

- [ ] 5.1 `ExchangeEventMapper.toPostingRequest(WriteOffPostingRequested)` and the `OutboxEventPublisher` case keyed by Exchange ID or Deposit Address; unit tests in `ExchangeEventMapperTest` and the publisher's test
- [ ] 5.2 `PostingResultMapper.toWriteOff` and `PostingResultConsumer` routing a write-off reference first; `PostingResultConsumer` test that a write-off reference with an Exchange ID and one with only a Deposit Address reach `WriteOffPostedHandler`, and Exchange and unassigned results still reach theirs
- [ ] 5.3 `WriteOffNotFoundException` listed as not retryable for the Posting result binding, as `UnassignedDepositNotFoundException` is

## 6. exchange-service: Ops routes

- [ ] 6.1 `ErrorCodes` `WRITE_OFF_NOT_FOUND` (46) and `WRITE_OFF_ACTION_NOT_OFFERED` (47) and their `GlobalExceptionHandler` mappings
- [ ] 6.2 `WriteOffController` (`GET /ops/v1/write-offs`, `POST .../{writeOffId}/approval`, `/rejection`, `/posting-retry`) with `WriteOffOrderRequest`, `WriteOffResponse`, `WriteOffPageResponse` in `exchange-service-api` and their fixtures, and the controller mapper
- [ ] 6.3 `WriteOffControllerIntegrationTest`: approve (request published, action recorded), Deposit Address keying, reject, the 409s (including approve after reject), 404, 400s, 401, replay, key reused 422, action write failure rolling back, list and paging
- [ ] 6.4 `WriteOffFlowIntegrationTest` (full context, Kafka): insert a pending write-off, approve, publish `REFUSED`, retry, publish `POSTED` for `…:2`, see `POSTING_COMPLETED`, two Posting requests and the trail; a late result for the first reference changes nothing
- [ ] 6.5 Pin the four routes in `RouteAdmissionIntegrationTest`; add a `WRITE_OFF` read-back to `OperatorActionControllerIntegrationTest`
- [ ] 6.6 Add the four routes to the `exchange-service-client` if its other Ops routes are there

## 7. Docs

- [ ] 7.1 `docs/adr/0031-losses-are-written-off-after-an-operator-approves.md`
- [ ] 7.2 `CONTEXT.md`: `LOSSES` in the Ledger entry and a **Write-off** term
- [ ] 7.3 `docs/agents/harness.md`: ledger-service and exchange-service rows of the Layout table; grep the docs for "eight accounts"
