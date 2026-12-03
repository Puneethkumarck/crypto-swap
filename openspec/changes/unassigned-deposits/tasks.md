## 1. ledger-service: a Posting with no Exchange

- [ ] 1.1 `ledger-service-api`: add `OWED_TO_UNKNOWN_SENDERS` to `Account`; make `exchangeId` nullable and add a nullable `depositAddress` (1 to 128 characters) to `PostingRequestedEvent` and `PostingProcessedEvent`; update the `-api` fixtures and `PostingRequestedEventTest`
- [ ] 1.2 Domain, test-first: `Account.OWED_TO_UNKNOWN_SENDERS` (credit); `PostingRequest` takes a nullable Exchange ID and Deposit Address and refuses neither; its fingerprint is unchanged for a request with an Exchange ID and no Deposit Address and covers the Deposit Address; `Posting`, `PostingRefusal` and `PostingResult` carry both
- [ ] 1.3 Persistence: Flyway `V3__44_posting_deposit_address.sql` (nullable `exchange_id`, `deposit_address VARCHAR(128) NULL` on `posting` and `posting_refusal`); entities and mappers; repository adapter integration test of a Posting and a refusal with a Deposit Address and no Exchange ID
- [ ] 1.4 Outbox key: the Exchange ID, else the Deposit Address; consumer tests: a request with only a Deposit Address is posted and its result keyed by it; a request with neither is dead-lettered and counted; a balances read shows `OWED_TO_UNKNOWN_SENDERS`
- [ ] 1.5 Business test: a Posting request with a Deposit Address and no Exchange ID gets a `POSTED` result keyed by the Deposit Address

## 2. exchange-service domain: the unassigned deposit

- [ ] 2.1 `UnassignedDeposit` aggregate test-first: `createNew`, confirmations rise, confirmed, Posting triggered/completed/failed, dropped, return requested (amount less withheld fee, refused when not above it, replay and key reuse), return completed/failed, return Posting triggered/completed/failed; its state machine transition test; `StatusHistory`, `DepositReturn`, `UnassignedDepositChangeResult`, `UnassignedDepositStateMachineException`, `UnassignedDepositStateUpdater`, events (`UnassignedDepositPostingRequested`, `UnassignedDepositReturnRequested`) and the derived key and references
- [ ] 2.2 Fixtures in `testFixtures` that walk the state machine (`UnassignedDepositFixtures`), with a fixture builder over `createNew`
- [ ] 2.3 Handlers test-first: `UnassignedDepositNotifiedHandler` (create, rise, confirm and request the Posting, ignore a dropped or later deposit, retryable on a concurrent first insert), `UnassignedDepositDroppedHandler` (drop while confirming, drop before the deposit, ERROR after the Posting), `UnassignedDepositPostedHandler` (posted, refused with ERROR, stale ignored, unknown key not found), `UnassignedDepositReturnSettledHandler` (completed: hash, fee and Posting requested, WARN without a fee; failed: reason, ERROR when a fee was paid; stale ignored)
- [ ] 2.4 `DepositNotifiedHandler`, `DepositDroppedHandler` and the Posting result path hand an event with no Exchange ID to the unassigned deposit handlers; unit tests updated
- [ ] 2.5 Return: `NetworkFeeProvider` port; `UnassignedDepositReturnService` (404, replay, 409, address check, fee for BTC and ETH only) and `UnassignedDepositCommandHandler.requestReturn` (lock, re-check, change, outbox, operator action in one transaction); unit tests; `OperatorActionType.RETURN_UNASSIGNED_DEPOSIT` and `SubjectType.UNASSIGNED_DEPOSIT` in the domain and in `exchange-service-api`
- [ ] 2.6 `UnassignedDepositQueryHandler` with `ListUnassignedDepositsQuery` and its page; unit test

## 3. exchange-service persistence

- [ ] 3.1 Flyway `V5__44_unassigned_deposit.sql`: `exchange_unassigned_deposit` (unique public ID, (transfer ID, Deposit Address) and key; status column; version; JSON return), its history table, `exchange_unassigned_deposit_view`, and `exchange_operator_action.subject_type` widened to 32
- [ ] 3.2 Entity, history embeddable, return JSON, view entity, mapper and `UnassignedDepositRepositoryAdapter` (`findByKey`, `findByTransferAndAddress`, `getAndLock`, `findAll` page, `save` translating a stale version or the unique keys to `ConcurrentChangeException`); integration test

## 4. exchange-service messaging

- [ ] 4.1 Outbox: `OutboxEventPublisher` keys the unassigned deposit's Posting requests and transfer request by the Deposit Address; `ExchangeEventMapper` builds the deposit Posting, the return Posting (entries as design.md) and the `RequestTransferCommand`; mapper unit tests; outbound route for `RequestTransferCommand`
- [ ] 4.2 Deposit notification and drop consumers: integration tests that a notification and a drop with no Exchange ID reach the unassigned deposit and are not dead-lettered
- [ ] 4.3 Posting result consumer: a result with only a Deposit Address goes to the unassigned deposit; one with neither ID is dead-lettered; integration tests
- [ ] 4.4 `TransferResultConsumer` on `custody.transfer-results.v1` with bounded retries, its dead-letter topic (logged and counted), and `transferResult` in the function definition; mapper and integration tests (completed, failed, other kind skipped, unreadable and hash-less dead-lettered)
- [ ] 4.5 `CustodyServiceNetworkFeeAdapter` (`@Retryable` on unavailable; unusable answers 503; 4xx sanitised 500) with a `NetworkFeeStubDefinition`; integration test

## 5. exchange-service Ops Console routes

- [ ] 5.1 `exchange-service-api`: `OpsRoutes.UNASSIGNED_DEPOSITS` and `RETURN_UNASSIGNED_DEPOSIT`, `UnassignedDepositResponse`, `DepositReturnResponse`, `UnassignedDepositStatus`, `ReturnUnassignedDepositRequest`; error codes 23 to 26 and their exception mappings
- [ ] 5.2 `UnassignedDepositController` (list and return) with an invalid-request provider in `testFixtures`; controller integration tests for every scenario of the two route requirements, the replay, the key reuse, two returns at once, and a failed action write rolling back (temporary check constraint)
- [ ] 5.3 `RouteAdmissionIntegrationTest` pins the two routes; the operator-actions read of subject type `UNASSIGNED_DEPOSIT` is tested

## 6. Business tests

- [ ] 6.1 exchange-service `UnassignedDepositBusinessTest`: a confirmed BTC deposit with no Exchange ID through its Posting, the return (address check and fee estimate stubbed), the completed transfer and the return Posting, asserting the list and the three records on their topics keyed by the Deposit Address

## 7. Docs and checks

- [ ] 7.1 Amend ADR-0014's exception; add `OWED_TO_UNKNOWN_SENDERS` to CONTEXT.md's Ledger entry; update the exchange-service and ledger-service rows of `docs/agents/harness.md`; rewrite the learnings entry "A Posting needs an Exchange ID"
- [ ] 7.2 `make check-changed` passes on the committed branch
