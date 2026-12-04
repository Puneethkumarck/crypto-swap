# Tasks

## 1. Contracts

- [x] 1.1 `exchange-service-api`: add the six `PAYOUT_*` values to `ExchangeStage` and `PayoutResponse(transactionHash, amount)` as an optional `payout` on `ExchangeResponse` (`NON_NULL`); verify with `./gradlew :exchange-service:exchange-service-api:check` (japicmp passes as additive)

## 2. Domain

- [x] 2.1 `PayoutTransfer` (requested, settled from a `PayoutResult`, amount paid out = amount − fee, guards) and `PayoutResult` (completed needs hash and fee, fee not negative, in the amount's Asset and below it); unit tests `PayoutTransferTest`, `PayoutResultTest`
- [x] 2.2 Payout amount: net proceeds of every completed order times (1 − Margin), rounded down to the Asset and to at most 8 decimals; unit tests (`ExchangePayoutTest`) for one order of ETH capped at 8 decimals (8.07470021 ETH), two orders (7.7929992 ETH), a USDT payout rounded to its 6 decimals (1491.206301 USDT) and a Margin of zero
- [x] 2.3 Exchange: the six Stages with their Statuses, the transitions in the table (Status changes into `PAYOUT_TRIGGERED`, into `PAYOUT_FAILED` from the conversion, and into `PAYOUT_COMPLETED`), `payoutSteps` (Status change then `recordPayout` publishing `PayoutRequested`), `stopPayout` for a non-positive amount, `payoutResultSteps`/`settlePayout`, `failPayout`, `awaitsPayout`, `requestPayoutPosting` publishing `PayoutPostingRequested`, `payoutPostingSteps`, `failPayoutPosting`, `isDelayed` (`PAYOUT_FAILED` only), `fitOf`/`depositProgress`; `ExchangeTest` covers Stage-to-Status, the transition table, each step and each step run twice
- [x] 2.4 `PayoutPostingRequested` carries paid out, fee and Margin (gross proceeds − paid out); `ExchangeTest` and `ExchangePayoutTest` assert 8.07430021 / 0.0004 / 0.04909979 ETH, Margin plus paid out being the gross proceeds of 8.1234 ETH
- [x] 2.5 `ExchangeCommandHandler`: `requestPayout` (returns the wait, or none after stopping at a non-positive amount with an ERROR line), `applyPayout` (ERROR line on failure), `payoutTimedOut`, `requestPayoutPosting`, `applyPayoutPosting` (ERROR on refusal), `payoutPostingTimedOut`; `PayoutTimeout` value; `ExchangeCommandHandlerTest` nested group with each Activity run twice
- [x] 2.6 `PayoutSettledHandler` and `ExchangeWorkflowSignals.payoutSettled`; `PayoutSettledHandlerTest`

## 3. Infrastructure

- [x] 3.1 `payout` JSON column: `PayoutJson`, entity and mapper, migration `V8__28_add_exchange_payout.sql`; `ExchangeEntityMapperTest` and `ExchangeRepositoryAdapterIntegrationTest` read a completed payout back
- [x] 3.2 Outbox: `PayoutRequested` to `WithdrawCommand` on the withdraw command topic and `PayoutPostingRequested` to `PostingRequestedEvent`, keyed by the Exchange ID; `ExchangeEventMapperTest`, `OutboxEventPublisherTest`, `ExchangeOutboxHandlerIntegrationTest`
- [x] 3.3 Workflow: `PayoutActivities`, `PayoutPostingActivities` and their implementations, `PayoutSignal` with its mapper, `payoutSettled` signal, the payout and payout Posting after `convert` in `ExchangeWorkflowImpl`, registration in `TemporalConfiguration`, `TemporalExchangeWorkflowSignals`; `ExchangeWorkflowImplTest` (confirmed, failed, not positive, timeout then late completed and late failed, Posting refused and timed out, redelivered and other-reference results), Activity and mapper unit tests
- [x] 3.4 `EXCHANGE_PAYOUT_TIMEOUT` (`exchange.payout-timeout`, default `PT2H`, positive) in `ExchangeProperties` and `application.yml`; `ResultTimeoutPropertiesIntegrationTest` refuses zero and negative

## 4. Application

- [x] 4.1 `WithdrawalResultConsumer` with `WithdrawalResultMapper` on its own binding (group, DLQ by key, non-retryable contract breaks), dead-letter counting in `DeadLetterConsumer`; `WithdrawalResultMapperTest`, `WithdrawalResultConsumerTest`, `WithdrawalResultConsumerIntegrationTest` (signalled, closed Workflow dropped, each contract break dead-lettered at once and counted)
- [x] 4.2 Guest read: `GuestMapper` answers `payout` once the payout transfer is completed; `GuestExchangeController` tests for Sending (no payout) and Finished (hash and amount); OpenAPI document regenerated and `OpenApiDriftIntegrationTest` passes

## 5. Website

- [x] 5.1 Regenerate `website/src/api/generated` from the OpenAPI document; the status page shows the payout's hash (linked by the receive Asset's network) and the amount received beside the Estimate; `ExchangeStatus.test.tsx` covers a USDT and a BTC payout, an unknown network, Sending and Exchanging without a payout; run through Gradle (`./gradlew :website:check`)

## 6. Business tests and docs

- [x] 6.1 `ExchangePayoutBusinessTest`: creation to Finished asserting every request published (with references and figures), the withdrawal to the Recipient Address, the payout Posting entries, the Status topic (Confirming, Exchanging, Sending, Finished) and the public API's Finished answer with the payout; a failed withdrawal answers Sending with `delayed` true and publishes no payout Posting; `ExchangeConversionBusinessTest` updated for the payout that now follows
- [x] 6.2 `docs/agents/harness.md` rows that describe the conversion's end and the Exchange's Stages mention the payout; `make fast` passes
- [x] 6.3 `make check-changed` exits 0 on the committed tree
