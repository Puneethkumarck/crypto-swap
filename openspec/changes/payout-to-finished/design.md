## Context

After #26 the Exchange Workflow ends in `VENUE_ORDER_POSTING_COMPLETED` (or `VENUE_ORDER_COMPLETED` for an order with nothing to record) once the last Venue Order leaves no tradable remainder. Each completed `VenueOrder` holds its gross `proceeds` and `venueFee` in the receive Asset. The fill Postings credited `OWED_TO_GUESTS` the gross proceeds and booked the Venue fee as `VENUE_FEES` debit and `VENUE` credit, so `OWED_TO_GUESTS` in the receive Asset holds the gross proceeds and `VENUE` holds them less the fees.

venue-service (#27) consumes `WithdrawCommand` on `VenueTopics.WITHDRAW_COMMANDS` and answers one `WithdrawalSettledEvent` on `VenueTopics.WITHDRAWAL_STATUS_NOTIFICATIONS`, keyed by the Exchange ID. A completed result carries the Venue's withdrawal ID, the transaction hash and the Venue's fee in the withdrawn Asset. A withdrawal that Binance accepted is never reported failed by a timeout of venue-service's own (ADR-0021).

The Estimate is `send × price × (1 − Venue fee rate) × (1 − Margin) − network fee` (`Pricing`), with the Margin rate from `EstimateProperties.margin` (`Margin` bean).

## Goals / Non-Goals

**Goals:**
- The payout as one more request-and-wait triplet (ADR-0024), started at the end of the conversion, with a configurable timeout and an operator stop.
- Sending at the request, Finished at confirmation (the acceptance criterion), with the Status changes on the Status topic.
- The payout transfer kept on the Exchange; the payout, its network fee and the Margin recorded in one Posting so `OWED_TO_GUESTS` is zero for the Exchange afterwards.
- The guest read and the status page show the payout hash and amount paid out.
- A business test from creation to Finished.

**Non-Goals:**
- The operator's retry of a failed payout or payout Posting, and the return of funds after a failed payout (#40). The Workflow completes at those stops, as #26's do, with a `TODO(#40)`.
- The Finished email (#41): the Notifier consumes the Status topic, which now carries Finished.
- The Ops Console's view of the payout transfer (#45). The Ops Console shows the new Stages through `ExchangeStage`.
- Re-quoting the Margin at the rate the Guest saw: the configured rate at payout time is used, as story 77 makes the Margin configuration.

## Decisions

### Payout amount: net proceeds times (1 − Margin), rounded down to the Asset and to 8 decimals

`payout = roundDown((Σ proceeds − Σ venueFee) × (1 − margin))` over the completed Venue Orders, the same factor `Pricing` builds into the Estimate after the Venue fee. Rounding down (to the receive Asset's decimals and to at most 8 places) never pays more than the proceeds give; the cut-off digits fall into the Margin entry. The 8-place cap is because Binance keeps balances and withdrawal multiples to 8 decimal places at most, and ETH (18 decimals) would otherwise be refused with -4021 (not a multiple). It lives in the domain as one constant beside the payout computation, named for the Venue.

Alternatives: computing the Margin on the gross proceeds (charges Margin on the Venue's fee, which `Pricing` does not); reading a fresh network fee from venue-service to subtract (an HTTP read from an Activity, which ADR-0024's closed list does not admit, and unnecessary since the Venue takes it from the amount).

### The Venue takes the network fee out of the amount

Binance refuses a withdrawal whose amount is not above its fee (-4028, listed in venue-service's refusal codes), and the Estimate subtracts the network fee from what the Guest gets. So the withdrawal is for the payout amount, the Guest receives the payout amount less the fee venue-service reports, and that difference is the "amount paid out" kept on the Exchange and shown to the Guest. No fee needs to be known before the request.

### Margin entry: what was owed to the Guest and not paid out

The payout Posting (`{exchangeId}:PAYOUT_POSTING_TRIGGERED`, in the receive Asset) holds:
- `OWED_TO_GUESTS` debit / `VENUE` credit: the amount paid out;
- `NETWORK_FEES` debit / `VENUE` credit: the fee (omitted when zero);
- `OWED_TO_GUESTS` debit / `MARGIN` credit: gross proceeds − paid out.

This follows #26's precedent of booking what the Guest does not get (the unsellable leftover) as Margin, keeps `VENUE_FEES` and `NETWORK_FEES` as the costs of the Exchange (story 86), and leaves `OWED_TO_GUESTS` at zero. The `MARGIN` credit is gross: it is our Margin plus the Venue and network fees the Estimate charged the Guest, so the Exchange's net earnings are `MARGIN − VENUE_FEES − NETWORK_FEES`. `VENUE` in the receive Asset keeps exactly the Margin amount computed above. One Posting rather than three keeps one triplet and one reference; ledger-service checks the balance per Asset.

### Stages and Statuses

`PAYOUT_TRIGGERED`, `PAYOUT_COMPLETED`, `PAYOUT_FAILED`, `PAYOUT_POSTING_TRIGGERED`, `PAYOUT_POSTING_COMPLETED`, `PAYOUT_POSTING_FAILED`. `PAYOUT_TRIGGERED` and `PAYOUT_FAILED` read as Sending; `PAYOUT_COMPLETED` and the Posting Stages as Finished, because the acceptance criterion makes the confirmed withdrawal Finished. Transitions published as Status changes: into `PAYOUT_TRIGGERED` and into `PAYOUT_FAILED` from the conversion (Exchanging → Sending), and into `PAYOUT_COMPLETED` from `PAYOUT_TRIGGERED` or `PAYOUT_FAILED` (Sending → Finished). Entering `PAYOUT_TRIGGERED` publishes the Status change; the next step, `recordPayout`, records the transfer and publishes `PayoutRequested`, as `sweepSteps` does for the sweep. `PAYOUT_COMPLETED` → `PAYOUT_POSTING_TRIGGERED` publishes `PayoutPostingRequested`.

`isDelayed()` is true for `PAYOUT_FAILED` and false for `PAYOUT_POSTING_FAILED`: once Finished, the Guest has the coins and is not told of a Ledger problem; the ERROR line brings the operator. `fitOf` and `depositProgress` list the new Stages as after confirmation.

A payout amount that is not positive moves the Exchange straight to `PAYOUT_FAILED` with no transfer (as `SWEEP_FAILED` without a sweep), so the Activity returns no wait and the Workflow completes.

### The payout transfer is a JSON column

`PayoutTransfer(reference, amount, recipientAddress, state, venueWithdrawalReference, transactionHash, networkFee, paidOut, failureReason)` with `TransferState`, stored in a `payout` JSON column (`PayoutJson`, amounts as decimal strings), as `SweepJson` is (learning #18). Migration `V8__28_add_exchange_payout.sql`, renumbered past `main` after any merge.

### Workflow

`convert` returning true is followed by `payout(exchangeId)`: `PayoutActivities.requestPayout` returns a `ResultWait` or null (stopped); `await` on `payoutResults` with `payoutTimedOut` past the timeout; `applyPayout` returns the `TransferOutcome`. A failure ends the Workflow (`TODO(#40)`); a completion runs `postPayout` through `PayoutPostingActivities` (request, timed out, apply) on the existing `postingResults` list and Posting timeout. A new signal `payoutSettled(PayoutSignal)` carries the reference, outcome, withdrawal reference, hash, fee and reason.

### Consumer and contracts

`WithdrawalResultConsumer` on its own binding (`venue-withdrawal-status-notifications`, group set, DLQ by key), mapping to `PayoutResult` through `WithdrawalResultMapper`, validated as the spec lists; the dead-letter consumer counts it. The outbox maps `PayoutRequested` to `WithdrawCommand` and `PayoutPostingRequested` to `PostingRequestedEvent`. `exchange-service-api` gains `ExchangeStage` values and `ExchangeResponse.payout` (`PayoutResponse(transactionHash, amount)`, `NON_NULL`), both additive for japicmp; the OpenAPI document and `website/src/api/generated` are regenerated.

### Configuration

`exchange.payout-timeout` from `EXCHANGE_PAYOUT_TIMEOUT`, default `PT2H` (a Binance withdrawal is processed, then waits for confirmations on chain; BTC takes longest), validated positive at start-up like the other timeouts.

## Risks / Trade-offs

- [Binance's fee semantics are unverified] The design relies on the Venue taking the fee out of the amount. If Binance charges it on top, the Guest receives the full payout amount and `VENUE` is short by the fee. → The amount paid out is computed from venue-service's figures in one place (`PayoutTransfer.settled`), and the assumption is written next to it; the check belongs to the vendor sandbox checks (#47), and the pull request, which waits for a human, states it. The Posting still balances either way.
- [8-decimal cap is a Venue fact in the domain] → One named constant with its reason; a unit test pins ETH rounding.
- [A failed payout leaves coins on the Venue owed to the Guest] → It stops for an operator with `delayed` true and an ERROR line; never retried automatically (ADR-0022: venue-service does not send twice under one reference anyway). The retry and return are #40.
- [Payout Posting failure after Finished is invisible to the Guest] → ERROR line naming the Exchange; the Ledger result is still applied late. Tested in the Activity tests.
- [Margin rate may change between Estimate and payout] → Accepted (Non-Goals); the payout uses the configured rate.
- [Funds leave the Venue] → The pull request waits for a human at step 8.3.
