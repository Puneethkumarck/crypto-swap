# Tasks

## 1. Domain: Stages, sweep transfer and timeouts

- [x] 1.1 Add the nine `SWEEP_*`, `VENUE_CREDIT_*` and `SWEEP_POSTING_*` Stages mapping to Exchanging, their table entries, and the `fitOf`, `depositProgress` and `isDelayed` cases; extend `ExchangeTest`'s Stage-to-Status and transition tests first and see them pass
- [x] 1.2 Add `SweepTransfer` and `TransferState`, `SweepTimeout` and `VenueCreditTimeout` (positive), with unit tests
- [x] 1.3 Add `Exchange.sweepSteps` (Stage change with the Status event, then `recordSweep` with `SweepRequested`), `sweepResultSteps` (completed records hash and fee; failed fails the Stage and the transfer; a late failed result after a timeout fails only the transfer), `failSweep`, `requestVenueCredit`, `venueCreditSteps`, `failVenueCredit`, `requestSweepPosting`, `sweepPostingSteps`, `failSweepPosting`, and the events `SweepRequested`, `VenueCreditRequested`, `SweepPostingRequested`; `ExchangeTest` covers each step, each no-op once the step is left, and the Stage history of a swept deposit

## 2. Domain: commands, port and handlers

- [x] 2.1 Add the `FundingAddressProvider` port and `SweepRequester` (reads the Exchange, skips the read once triggered, otherwise reads the address and calls the command handler); unit tests for the first run, a rerun that asks venue-service nothing, and a failing provider that changes nothing
- [x] 2.2 Add to `ExchangeCommandHandler` `requestSweep`, `applySweep`, `sweepTimedOut`, `requestVenueCredit`, `applyVenueCredit`, `venueCreditTimedOut`, `requestSweepPosting`, `applySweepPosting`, `sweepPostingTimedOut`, each logging Stage changes and ERROR for an operator stop, each a no-op when run again; `ExchangeCommandHandlerTest` covers saves, published events in order and reruns
- [x] 2.3 Add `TransferSettled` and `VenueCredited` domain events, their `EventHandler`s signalling the Workflow, and `transferSettled`/`venueCredited` on `ExchangeWorkflowSignals`; handler unit tests

## 3. Infrastructure: persistence, outbox, venue client, Temporal

- [x] 3.1 Add `V5__24_add_exchange_sweep.sql`, `SweepJson`, the entity column and mapper; a repository integration test round-trips a sweep with and without hash and fee (amounts compared after the round trip)
- [x] 3.2 Map `SweepRequested` to `RequestTransferCommand`, `VenueCreditRequested` to `WatchDepositCommand`, `SweepPostingRequested` to `PostingRequestedEvent` (`Sweep to the Venue`; `VENUE`/`CUSTODY` for the amount, `NETWORK_FEES`/`CUSTODY` for a fee in its Asset), schedule them in `OutboxEventPublisher`, and route both new contracts in `application.yml`; `ExchangeEventMapperTest`, `OutboxEventPublisherTest` and `ExchangeOutboxHandlerIntegrationTest` prove topic, key and body
- [x] 3.3 Add `VenueServiceFundingAddressAdapter` with failure translation as `VenueServiceTermsAdapter`; WireMock integration tests for an address, a 503, a 500 and an answer for another Asset
- [x] 3.4 Add `SweepActivities`, `VenueCreditActivities`, `SweepPostingActivities` with implementations, `TransferSignal` and `CreditSignal`, the two signal methods, `TemporalExchangeWorkflowSignals` support, and register the Activities; unit tests for the Activities and the signal adapter
- [x] 3.5 Continue `ExchangeWorkflowImpl` after proceed into the sweep, the credit and the sweep Posting through one wait helper, removing `TODO(#24)`; `ExchangeWorkflowImplTest` covers the full path, a failed sweep, each timeout with a late result, a result before the wait, a result twice and a result for another reference

## 4. Application: consumers and configuration

- [x] 4.1 Add `TransferResultConsumer` with its mapper (no Exchange ID dropped and acknowledged; completed without hash, or fee without Asset, dead-lettered at once) and `VenueCreditConsumer` with its mapper, the bindings, dead-letter topics and the dead-letter consumer's destinations; mapper unit tests and consumer integration tests (signal reached, returned deposit dropped, unreadable record dead-lettered and counted)
- [x] 4.2 Add `sweep-timeout` and `venue-credit-timeout` to `ExchangeProperties`, `application.yml` and `application-test.yml`, wire the value types, and extend `ResultTimeoutPropertiesIntegrationTest` (and every properties test that sets the result timeouts) for defaults and invalid values

## 5. Business tests and docs

- [x] 5.1 Add the venue-service funding-address stub and helper steps to `ExchangeBusinessTestHelper` (sweep request, custody result, watch request, credit, sweep Posting), update `ExchangeDepositScreeningBusinessTest`'s clear-deposit case to Exchanging, and add `ExchangeSweepBusinessTest` for the swept-and-credited path and the failed sweep
- [x] 5.2 Update the exchange-service row of `docs/agents/harness.md` for the sweep, the credit, the sweep Posting, the new topics and timeouts; verify `make check-changed` exits 0

## 6. Funding-address read: ADR amendment, bounded retries, operator stop (decision on #24, option a)

- [x] 6.1 Amend ADR-0024's Consequences to list the Venue's funding address, read by the Activity that requests the sweep (side-effect free, must be fresh, answered within venue-service's budget or 503, ADR-0019), and ADR-0008's ADR-0024 refinement note to match; drop the ADR-0014 argument from `FundingAddressProvider`, `VenueServiceFundingAddressAdapter`, `SweepRequester` and the `harness.md` row
- [x] 6.2 Add the `DEPOSIT_SCREENING_COMPLETED` to `SWEEP_FAILED` transition (Status change published) and `Exchange.failSweepRequest`; extend `ExchangeTest`'s transition, Status and delayed tests first
- [x] 6.3 Add `ExchangeCommandHandler.sweepUnrequested(exchangeId, cause)`: stops a screened Exchange in `SWEEP_FAILED` with the Status change and an ERROR log and returns no wait; returns the sweep's wait when the sweep was requested; changes nothing when already stopped; `ExchangeCommandHandlerTest` covers the three cases
- [x] 6.4 Add `SweepActivities.sweepUnrequested` and its implementation; run `requestSweep` on a stub with `doNotRetry` for `VenueServiceClientException` and `VenueServiceResponseException` and at most 10 attempts, and on its final failure have the Workflow call `sweepUnrequested`, then wait for the sweep's result when it returns a wait and end otherwise; `ExchangeWorkflowImplTest` proves a 4xx and an answer for another Asset stop after one attempt, a 503 stops after 10, and a returned wait continues into the sweep's wait
- [x] 6.5 Check the 4xx case in `VenueServiceFundingAddressAdapterIntegrationTest` (already there: `shouldReportARefusedQueryAsInternal`), and add a business test in which venue-service refuses the read: the guest read answers Exchanging with `delayed` true, no transfer request is published and the Workflow completes
- [x] 6.6 Update the `harness.md` exchange-service row for the bound and the stop; `make check-changed` exits 0
