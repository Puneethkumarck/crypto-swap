# Tasks

## 1. Decision record and contracts

- [x] 1.1 Amend ADR-0024 ("a fresh Estimate before the sweep": the limits read and the fee read, their conditions, `SWEEP_FAILED` and `REFUND_FAILED` stops, reuse by #32); bring ADR-0008's refinement note and `FundingAddressProvider`'s comment in line
- [x] 1.2 `exchange-service-api`: the eight `REFUND_*` values in `ExchangeStage`; `FailedReason`, `RefundState`, `RefundResponse(state, amount, transactionHash)`; `failedReason` and `refund` last on `ExchangeResponse` (`NON_NULL`) with the 12- and 13-argument constructors kept; fixtures in its `testFixtures`; `./gradlew :exchange-service:exchange-service-api:check` passes japicmp

## 2. Domain

- [x] 2.1 `Asset.paysItsOwnNetworkFee()` (`UnassignedDeposit.paysItsOwnFee` delegates to it), `RefundReason`, `RefundTransfer` (requested with amount and withheld, settled from a `TransferResult`, guards: positive amount, withheld not negative and in the amount's Asset, completed has a hash) and `RefundTimeout`; unit tests `RefundTransferTest`, `RefundTimeoutTest`, and the `Asset` rule
- [x] 2.2 `AmountCheck` and the check of the amount received (`AmountReceivedChecker`): answers from the record once the sweep is triggered or a refund reason recorded; otherwise reads `Estimator.limits(pair)` and compares inclusively; unit tests for within, equal to minimum, equal to maximum, below, above, the pair asked for, and no read after the sweep or once a refund is due
- [x] 2.3 Exchange: the eight Stages with their Statuses, the transitions in the table (Status changes into the four Failed Stages from `DEPOSIT_SCREENING_COMPLETED` and into `REFUND_COMPLETED`), `refundReason` and `refund` fields, `refundSteps` (Status change then `recordRefund` publishing `RefundRequested`), `stopRefundUnavailable`, `stopWithoutRefundAddress`, `failRefundRequest`, `refundResultSteps`/`settleRefund`, `failRefund`, `awaitsRefund`, `requestRefundPosting` publishing `RefundPostingRequested`, `refundPostingSteps`, `failRefundPosting`, `isDelayed` (`REFUND_FAILED`, `REFUND_ADDRESS_MISSING`), `fitOf`/`depositProgress`; `ExchangeTest` covers Stage-to-Status, the transition table and each step; `ExchangeRefundTest` covers the amounts (0.4999 BTC sent, 0.0001 withheld; 50 USDT whole; deposit equal to the fee) and each step run twice
- [x] 2.4 `RefundPostingRequested` carries deposit, sent, withheld and the reported fee; tests assert the figures of the BTC and the USDT scenarios
- [x] 2.5 `RefundFeeProvider` port and `RefundRequester` (answer from the record, no Refund Address, fee for BTC and ETH only, then the command handler); `RefundRequesterTest`
- [x] 2.6 `ExchangeCommandHandler`: `refundWait`, `requestRefund` (`REFUND_UNAVAILABLE` at a deposit not above the fee, INFO line; otherwise the refund steps), `stopWithoutRefundAddress` (ERROR line), `refundUnrequested` (wait, nothing, or `REFUND_FAILED` with an ERROR line), `applyRefund` (ERROR line on failure; returns nothing, as `applySweep`), `refundTimedOut`, `requestRefundPosting`, `applyRefundPosting` (ERROR on refusal), `refundPostingTimedOut`; `ExchangeCommandHandlerTest` nested `RefundTests` with each Activity run twice

## 3. Infrastructure

- [x] 3.1 `CustodyServiceRefundFeeAdapter` with the call and the usability test shared with `CustodyServiceNetworkFeeAdapter` through a package-private helper: 4xx and unusable answers are `DependencyRefusedException`, no answer, 5xx, vendor unavailable and a broken-off body are `DependencyUnavailableException`, no `@Retryable`; `CustodyServiceRefundFeeAdapterIntegrationTest` on WireMock (each class of answer, one call per refusal)
- [x] 3.2 `refund_reason` and `refund` JSON columns: `RefundJson`, entity and mapper, migration `V9__30_add_exchange_refund.sql`; `ExchangeEntityMapperTest` and `ExchangeRepositoryAdapterIntegrationTest` read a completed refund back
- [x] 3.3 Outbox: `RefundRequested` to a `REFUND` `RequestTransferCommand` on the transfer request topic and `RefundPostingRequested` to `PostingRequestedEvent` (no `MARGIN`), keyed by the Exchange ID; `ExchangeEventMapperTest`, `OutboxEventPublisherTest`, `ExchangeOutboxHandlerIntegrationTest`
- [x] 3.4 Workflow: `SweepActivities.checkAmountReceived`, `RefundActivities` (`requestRefund`, `refundUnrequested`, `applyRefund`, `refundTimedOut`) and `RefundPostingActivities` with implementations; `REFUND_REQUEST` options (10 attempts, `DependencyRefusedException` not retried); the check between screening and the sweep and the refund path in `ExchangeWorkflowImpl`; registration in `TemporalConfiguration`; `ExchangeWorkflowImplTest` (within → sweep; outside → refund confirmed and Posted; refusal of the quote tried once then `sweepUnrequested`; quote unavailable 10 times; refund request refused once then `refundUnrequested`; unavailable 10 times; refund requested by an earlier attempt; null wait completes; failed refund; timeout then late completed and late failed; Posting refused and timed out; redelivered and other-reference results), Activity unit tests
- [x] 3.5 `EXCHANGE_REFUND_TIMEOUT` (`exchange.refund-timeout`, default `PT2H`, positive) in `ExchangeProperties`, `application.yml` and the test profiles; `ResultTimeoutPropertiesIntegrationTest` refuses zero and negative; the other properties integration tests set it

## 4. Application

- [x] 4.1 Guest read: `GuestMapper` answers `failedReason` and `refund` as design.md maps them; `GuestMapperTest` and `GuestExchangeControllerIntegrationTest` for refunding, refunded, nothing to refund, no Refund Address and no refund due; OpenAPI document regenerated and `OpenApiDriftIntegrationTest` passes

## 5. Website

- [x] 5.1 Regenerate `website/src/api/generated`; `guest-api.ts` narrows `failedReason` and `refund`; the status page's Failed section (reason, what happens next per state, fee and Margin note, support link without a Refund Address, unknown reason) and Refunded section (amount, hash linked by the refund Asset's network); `ExchangeStatus.test.tsx` covers each scenario of the status page spec; run through Gradle (`./gradlew :website:check`)

## 6. Business tests and docs

- [x] 6.1 `ExchangeRefundBusinessTest`: 0.5 BTC above a 0.1 BTC maximum refunded less the fee estimate to the Refund Address, Failed then Refunded on the public API and the Status topic, the refund Posting's entries; a deposit equal to the fee estimate ends with `NOTHING_TO_REFUND` and publishes no transfer or Posting; an Exchange with no Refund Address ends with `NO_REFUND_ADDRESS`, `delayed` true; a redelivered refund result requests one Posting
- [x] 6.2 `docs/agents/harness.md`'s exchange-service row describes the check, the refund and the amended ADR; `make fast` passes
- [x] 6.3 `make check-changed` exits 0 on the committed tree
