# Tasks

Each task is written test-first: the named test fails before the code and passes after.

## 1. Contracts

- [ ] 1.1 Add `WithdrawCommand`, `WithdrawalSettledEvent`, `WithdrawalOutcome` and the three topic names to `venue-service-api` (D5); `WithdrawCommandTest` proves the constraints with an `InvalidWithdrawCommandProvider` fixture (missing fields, non-positive or oversized amount, blank, long, spaced and non-ASCII addresses) and `WithdrawalContractFixtures` builds valid commands; verify with `make fast`.

## 2. Domain

- [ ] 2.1 Add the `Withdrawal` aggregate with its state machine, status history, external status, claim, send attempt, `accept`, `fail`, `complete`, `recordFailedCheck`/park and `matches` (D1, D2); `WithdrawalTest` covers every transition, the undeclared ones (`WithdrawalStateMachineException`), the external status map, reason bounding, fee rounding up, and the one-day resend horizon.
- [ ] 2.2 Add the `RequestWithdrawal` domain request, `WithdrawalSettled` event, `WithdrawalChangeResult`, exceptions (`WithdrawalRaceException`, `WithdrawalUnsettledException`, `SendNotTakenException`, `WithdrawalStateMachineException`, `WithdrawalRuleViolationException`, `WithdrawalNotFoundException`, `IdempotencyException.referenceUsedForAnotherWithdrawal`), the ports `WithdrawalRepository`, `VenueWithdrawals` (send, find, status) with `VenueWithdrawalSend`/`VenueWithdrawalStatus` results, and `WithdrawalClaim`/`WithdrawalLimits`; unit tests for each value type's guards.
- [ ] 2.3 Add `WithdrawalCommandHandler` (record, recordSendAttempt, accept, fail, unclaim, complete, failFromVenue, recordFailedCheck) with outbox publish on settle; `WithdrawalCommandHandlerTest` covers a new record, a reused reference, a redelivery after acceptance, a live claim, a resumed claim and each settle.
- [ ] 2.4 Add `WithdrawalService` (D2, D2a): look-up before any resend, resend horizon, refusal of a first vs a later send, not taken (forget only a first attempt), claim kept after an unknown send and given up otherwise; `WithdrawalServiceTest` covers each branch.
- [ ] 2.5 Add `WithdrawalConfirmationService` (D4) with its cursor; `WithdrawalConfirmationServiceTest` covers pending, completed, failed, unusable (counted, parked at the limit), Venue down and paging.

## 3. Persistence

- [ ] 3.1 Add `V3__27_create_venue_withdrawal.sql`, the entity, status history embeddable, JPA repository, MapStruct mapper and `WithdrawalRepositoryAdapter` (reference race translated, paging by status); `WithdrawalEntityMapperTest` round-trips every field and `WithdrawalRepositoryAdapterIntegrationTest` proves the reference race, optimistic locking and paging.

## 4. Binance adapter and stubs

- [ ] 4.1 Add `withdraw` and `withdrawHistory` to `BinanceClient` and `BinanceResponses`, and `BinanceWithdrawalAdapter` (D2, D3, D4): accepted, refused (400 codes), not taken, unknown, the history window, and the status mapping; add `WithdrawStubDefinition` and `WithdrawHistoryStubDefinition` to the stubs; `BinanceWithdrawalAdapterIntegrationTest` covers each answer, the signed request with `withdrawOrderId`, the window parameters, and a send made once when the connection closes without an answer (`Fault.EMPTY_RESPONSE`).

## 5. Application wiring

- [ ] 5.1 Add `WithdrawConsumer` and `WithdrawDeadLetterConsumer`, `WithdrawMapper`, the `withdraw` bindings (five attempts, 1/3/9/27 s, `max.poll.records: 1`, dead-letter topic), the outbound route, `WithdrawalProperties` (claim) and the poll's properties, beans and `WithdrawalConfirmationPollJob`; the event in `OutboxEventPublisher` and `WithdrawalEventMapper`; both test profiles (claim 7 s, scaled waits, poll held back in integration tests and fast in business tests). Tests: `WithdrawMapperTest`, `WithdrawalEventMapperTest`, `OutboxEventPublisherTest`, `WithdrawalConfirmationPollJobTest`, `WithdrawalRetryBudgetTest`, `WithdrawConsumerIntegrationTest` (invalid commands dead-lettered at once).

## 6. Business tests and docs

- [ ] 6.1 `WithdrawalBusinessTest` drives every case of the stub requirement through Kafka: completed with hash and fee, refused first send, reported cancelled/rejected/failed, redelivered and delivered twice, unknown send kept under its claim then looked up, unavailable Venue dead-lettered and counted, invalid command, and a withdrawal pending past eight days (advanced clock or the domain service with a fixed clock).
- [ ] 6.2 Update the venue-service row in `docs/agents/harness.md` and verify `make check` exits 0.

## Workflow follow-up

- Review, learnings, archive and the pull request are later steps of `/work-issue`; the pull request stays open for a human because the change sends funds out.
