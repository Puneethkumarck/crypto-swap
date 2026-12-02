# Design

## Context

See proposal.md for the motivation. Today the Exchange Workflow (`ExchangeWorkflowImpl`) records deposit signals through `DepositActivities` until the deposit is confirmed, then returns. The Exchange aggregate's state machine lists `AWAITING_DEPOSIT → DEPOSIT_CONFIRMING → DEPOSIT_CONFIRMED`; each transition's action yields at most one `StateChangedEvent`, which `OutboxEventPublisher` turns into one outbox entry. The outbox relay sends every non-start entry through the Kafka binder to the topic `EventRouting` names for its contract class. compliance-service already consumes `DepositScreeningRequest` and publishes `DepositScreeningDecision` (#20); ledger-service already consumes `PostingRequestedEvent` and publishes `PostingProcessedEvent` (#19). Both contracts live in their services' `-api` modules.

ADR-0024 governs: an Activity writes the Stage and the request in one transaction; the result is a signal applied once; each wait has a configurable timeout after which the Exchange stops for an operator, the Guest is told it is taking longer, and a late result is still applied. The Architecture standard's triplet rule (`_TRIGGERED`, then `_COMPLETED` or `_FAILED`) and its one-event-per-transition shape apply to the Exchange record.

## Goals / Non-Goals

**Goals:**
- Screen every confirmed deposit before anything else happens to it, and hold a flagged one in Verifying.
- Record the deposit in the Ledger as owed to the Guest, as a triplet whose result the Workflow waits for.
- Never guess a result: a lost request or result stops the Exchange for an operator, and the Workflow keeps waiting.
- Prove idempotency at the consumer, the signal and each Activity.

**Non-Goals:**
- The operator's actions: retrying a failed Posting or a timed-out screening request (#40, which adds `DEPOSIT_POSTING_FAILED → DEPOSIT_POSTING_TRIGGERED` and `DEPOSIT_SCREENING_FAILED → DEPOSIT_SCREENING_TRIGGERED`), and releasing or refunding a held Exchange (#38). The Workflow completes after a result is applied; those issues add what it waits for next.
- The sweep after a proceed (#24), which moves the Status to Exchanging.
- Verifying for irregular deposits (#39); it will add its own `verifyingReason`.
- A refund on a refuse decision: refunds are #30. A refuse is held for an operator instead.

## Decisions

### Stages: two triplets, Posting then screening, plus a held Stage reached through the completed one

`DEPOSIT_CONFIRMED → DEPOSIT_POSTING_TRIGGERED → DEPOSIT_POSTING_COMPLETED | DEPOSIT_POSTING_FAILED`, `DEPOSIT_POSTING_FAILED → DEPOSIT_POSTING_COMPLETED` (a late recorded result), then `DEPOSIT_POSTING_COMPLETED → DEPOSIT_SCREENING_TRIGGERED → DEPOSIT_SCREENING_COMPLETED | DEPOSIT_SCREENING_FAILED`, `DEPOSIT_SCREENING_FAILED → DEPOSIT_SCREENING_COMPLETED` (a late result), and `DEPOSIT_SCREENING_COMPLETED → DEPOSIT_HELD`. `DEPOSIT_SCREENING_COMPLETED` means "a decision arrived"; a hold or refuse then takes the second step to `DEPOSIT_HELD`. All but `DEPOSIT_HELD` map to Confirming, so the hold path publishes exactly one Status change (to Verifying) and the proceed path none.

Alternatives: `_FAILED` for a hold (a hold is not a failure of the step, and the timeout needs `_FAILED`); a direct `TRIGGERED → HELD` (breaks the triplet the standard asks for); mapping `_COMPLETED` to Exchanging (the hold path would flash Exchanging before Verifying, and #24 says Exchanging starts with the sweep). A refused Posting goes to `DEPOSIT_POSTING_FAILED` as a timeout does: the step failed and an operator acts (ADR-0024 never guesses), so the deposit is not screened until #40 retries it. The Posting comes first because the coins are at custody and owed to the Guest whatever screening decides; a refund (#30) moves them out of the same liability. Running the two in parallel would need two waits and a Stage per combination. The review of #21 rejected the first design, which published the Posting as the confirmation's action and waited for no result: the Architecture standard's triplet rule and ADR-0024's wait apply to every request, and a Non-Goal cannot waive them (ADR-0010). The longest Stage name is 27 characters, within the `VARCHAR(32)` columns, so no migration.

### One event per transition: each request on its trigger

`DEPOSIT_CONFIRMED → DEPOSIT_POSTING_TRIGGERED` gets the action `DepositPostingRequested` (the Posting), `DEPOSIT_POSTING_COMPLETED → DEPOSIT_SCREENING_TRIGGERED` gets `DepositScreeningRequested`, `DEPOSIT_SCREENING_COMPLETED → DEPOSIT_HELD` gets the Status change. No transition needs two outbox entries, so `ExchangeChangeResult` and the `ExchangeStateUpdater` stay as they are. Each reference is `{exchangeId}:{Stage}` of the transition that publishes it, as #3 asks (ADR-0011): `:DEPOSIT_POSTING_TRIGGERED` for the Posting, `:DEPOSIT_SCREENING_TRIGGERED` for the screening.

### Activities

`PostingActivities` and `ScreeningActivities` on the same worker, each implemented by a Spring bean calling `ExchangeCommandHandler`. The Posting's mirror the screening's: `requestPosting(exchangeId) → ResultWait` (`DEPOSIT_CONFIRMED → DEPOSIT_POSTING_TRIGGERED`, nothing once past it), `applyPosting(exchangeId, outcome)` (`POSTED` from `_TRIGGERED` or `_FAILED` to `_COMPLETED`; `REFUSED` from `_TRIGGERED` to `_FAILED`, logged at ERROR; anything else changes nothing) and `postingTimedOut(exchangeId)`.

- `requestScreening(exchangeId) → ResultWait(reference, timeout)` (a `Duration`, which Temporal's data converter writes as it writes the start entry's `Instant`): moves `DEPOSIT_POSTING_COMPLETED → DEPOSIT_SCREENING_TRIGGERED` and publishes the request; when the Exchange has already passed that Stage it changes nothing. It returns the configured timeout, so Workflow code reads no configuration and `ExchangeWorkflowStart` (whose old rows are in the outbox) gets no new field. The value is recorded in the Workflow's history, so replay stays deterministic.
- `applyScreening(exchangeId, decision)`: from `_TRIGGERED` or `_FAILED`, takes the Exchange to `_COMPLETED`, and on hold or refuse on to `DEPOSIT_HELD`, through `ExchangeStateUpdater`; from any other Stage changes nothing. This is what makes the Activity's unbounded retries safe: `ExchangeStateMachineException` is retryable, and a second run must not hit it.
- `screeningTimedOut(exchangeId)`: `_TRIGGERED → _FAILED`, logged at ERROR with the Exchange ID ("waits for an operator"); from any other Stage nothing, so a result applied just before the timer is not overwritten.

The Activities use the deposit Activity's options (30 s start-to-close, retried until they succeed, at most a minute apart).

### Workflow

After the deposit loop, the Workflow calls `requestPosting` and waits for the Posting result the same way as for screening below, with `postingTimedOut` on its timeout; a `REFUSED` result ends the Workflow (the operator's retry is #40). After `POSTED` it calls `requestScreening`, then `Workflow.await(timeout, () -> a buffered result has the reference)`. On timeout it calls `screeningTimedOut` and awaits the result with no timeout. It then applies the first buffered result with that reference through `applyScreening` and returns. The `depositPosted(PostingSignal)` and `depositScreened(ScreeningSignal)` signal handlers only append to a list, so a result signalled before the wait begins is kept; results for other references are never applied. A redelivery after the Workflow returned meets a closed Workflow and is dropped.

### Signals and the consumer

`ExchangeWorkflowSignals` gains `depositPosted(exchangeId, reference, outcome)` and `depositScreened(exchangeId, reference, decision)`. A `postingResult` binding reads `${RESOURCE_NAME_PREFIX:}ledger-posting-results` into `PostingProcessedEvent` through `PostingResultMapper` to a domain `DepositPosted` and `DepositPostedHandler`, on the same terms as the screening binding below; the Posting ID and a refusal's reason stay with ledger-service. `TemporalExchangeWorkflowSignals` shares its "drop if closed, retry if not started or unreachable" logic between the two signals. A new `depositScreeningResult` binding reads `compliance-deposit-screening-results` (`KAFKA_TOPIC_DEPOSIT_SCREENING_RESULTS`, compliance-service's variable and default) into `DepositScreeningDecision`, extends `PayloadValidatingConsumer`, maps through MapStruct to a domain `DepositScreened`, and hands it to `DepositScreenedHandler`, which signals. The contract has no validation annotations, so the mapper `requireNonNull`s each field; a null becomes a non-retryable failure and the record is dead-lettered at once. The binding copies the deposit notification binding: `group`, five attempts with backoff, `enable-dlq`, plain-key `retryable-exceptions`, one record per poll. The dead-letter consumer binding reads every consumed topic's dead-letter topic (a comma-separated `destination`), keeping its group; its counters already cover every inbound topic.

### Outbound routes

`EventRouting.outbound` gains `DepositScreeningRequest` → `compliance-deposit-screening-requests` (`KAFKA_TOPIC_DEPOSIT_SCREENING_REQUESTS`) and `PostingRequestedEvent` → `${RESOURCE_NAME_PREFIX:}ledger-posting-requests`, the names the acting services read. `OutboxEventPublisher` maps the two new domain events through `ExchangeEventMapper` (Asset by name; amounts as `BigDecimal`, which the outbox's JSON writes plain). exchange-service's build adds `com.cryptoswap.ledger:ledger-service-api`, which the root composite build substitutes, and its test fixtures; the result fixtures (`PostingFixtures.posted`, `refused`; `DepositScreeningFixtures.decisionOn`) are added to the `-api` modules, so exchange-service's tests build no contract by hand.

### Guest read: `delayed` and `verifyingReason`

`Exchange.isDelayed()` is true in `DEPOSIT_POSTING_FAILED` and `DEPOSIT_SCREENING_FAILED`; `Exchange.verifyingReason()` is `DEPOSIT_SCREENING` in `DEPOSIT_HELD`, otherwise null. Both are derived from the Stage, so nothing new is stored. `ExchangeResponse` gains `boolean delayed` and `@Nullable VerifyingReason verifyingReason` (a new `-api` enum, absent from the JSON when null); `GuestMapper` maps them; the committed OpenAPI document is regenerated by `OpenApiDriftIntegrationTest` and the website client by `npm run generate:api` with the pinned Node. japicmp is skipped while no baseline is published, so the record's new components break no check. #40 reuses `delayed` for the steps after the sweep.

Alternative: website copy alone for the reason. Rejected: #39 sends Exchanges to Verifying for other reasons, and the page cannot tell them apart from the Status.

### Status page

In Verifying, the page shows a notice with the reason's copy (a neutral sentence for an unknown or missing reason) and a support line with `supportMailto(SUPPORT_EMAIL, {message: "My Exchange is held for a review.", exchangeId})`, so the subject and body carry the Exchange ID. The taking-longer notice shows whenever `delayed` is true. No configured figure (the timeout) appears in the copy.

### Configuration

`application.exchange.posting-timeout: ${EXCHANGE_POSTING_TIMEOUT:PT30M}` and `application.exchange.screening-timeout: ${EXCHANGE_SCREENING_TIMEOUT:PT30M}` on `ExchangeProperties`, each refused at start-up when not positive. ledger-service answers within seconds, so its timeout too catches only a request or result lost between the services. Thirty minutes: compliance-service answers within seconds, and an unavailable vendor already answers hold, so the timeout catches a request or result lost between services.

## Risks / Trade-offs

- [A result arriving between the timer firing and `screeningTimedOut` committing] → `screeningTimedOut` only moves `_TRIGGERED`; the Workflow still applies the buffered result next, and `_FAILED → _COMPLETED` is allowed. A test applies a result after the timeout.
- [An operator learns of a failed step only from the ERROR log until #36 lists Exchanges by Stage] → the ERROR line carries the Exchange ID and the request's reference, which names the Stage; the Ops Console view is #36.
- [Workflows running before this deploy] → those still waiting for deposits replay unchanged history and take the new path once confirmed; those already completed are not touched (none exist outside tests).
