## REMOVED Requirements

### Requirement: The return from the Venue is offered only before any conversion
**Reason**: A return is now also offered after a payout that cannot land (#209); the rule before any conversion moves, unchanged, into "The return from the Venue is offered before any conversion or after a payout that cannot land".
**Migration**: None. The offer before any conversion is unchanged.

## ADDED Requirements

### Requirement: The return from the Venue is offered before any conversion or after a payout that cannot land
A `RETURN` SHALL be offered from `VENUE_ORDER_FAILED` only when the sweep's Posting was recorded, every Venue Order has a result, and every order failed. From `PAYOUT_FAILED` it SHALL be offered only when the payout failed (venue-service reported it failed, also after a timeout) or was never requested because the payout amount was not positive, and in either case only while the completed forward orders' proceeds less their Venue fees are positive, so a sell-back can be placed; after a payout timeout with no result it SHALL NOT be offered, since a late payout could still land. From `VENUE_RETURN_ADDRESS_MISSING` it SHALL be offered only while a Guest's Refund Address is held. Every other Stage, including every Stage of a return already ordered, SHALL answer 409 `CSW-EXC-0037`. The order SHALL be recorded in the operator audit trail as `RETURN_FROM_VENUE`.

#### Scenario: Every order failed
- **WHEN** the sweep Posting was recorded, Venue Order 1 failed and an operator orders a return
- **THEN** the answer is 200 and the return is requested

#### Scenario: Payout failed
- **WHEN** venue-service reported the payout of a fully converted Exchange failed and an operator orders a return
- **THEN** the answer is 200, the order is recorded as `RETURN_FROM_VENUE`, and the sell-back is requested

#### Scenario: Nothing to pay out
- **WHEN** the Exchange stopped because the payout amount was not positive and an operator orders a return
- **THEN** the answer is 200 and the sell-back is requested

#### Scenario: Nothing to sell back
- **WHEN** the completed forward orders' proceeds are no more than their Venue fees and an operator orders a return from `PAYOUT_FAILED`
- **THEN** the answer is 409 with error code `CSW-EXC-0037`

#### Scenario: Payout timed out
- **WHEN** the payout passed `EXCHANGE_PAYOUT_TIMEOUT` with no result and an operator orders a return
- **THEN** the answer is 409 with error code `CSW-EXC-0037`, and once venue-service reports that payout failed a return is offered

#### Scenario: Stop at the Venue credit or the sweep Posting
- **WHEN** an operator orders a return for an Exchange in `VENUE_CREDIT_FAILED` or `SWEEP_POSTING_FAILED`
- **THEN** the answer is 409 with error code `CSW-EXC-0037`

#### Scenario: Order with no result
- **WHEN** the last Venue Order timed out with no result and an operator orders a return
- **THEN** the answer is 409 with error code `CSW-EXC-0037`

#### Scenario: Part converted
- **WHEN** a Venue Order sold part of the deposit, or the Exchange stopped at the cap, and an operator orders a return
- **THEN** the answer is 409 with error code `CSW-EXC-0037`

#### Scenario: Return already under way
- **WHEN** an operator orders a return while the sell-back or its write-off is under way or stopped
- **THEN** the answer is 409 with error code `CSW-EXC-0037`

### Requirement: A converted deposit's return reads as a refund from the order on
From an operator's `RETURN` after the payout, the Exchange SHALL read `failedReason` `EXCHANGE_FAILED` and refund `REFUNDING` with the swept amount in the send Asset in every Stage before the withdrawal, stops included. In the Stages of the sell-back, the shortfall and the surplus it SHALL read Failed, with `delayed` true while stopped for an operator; in the Refund Address's screening it SHALL read Refund Pending, as #40's return does. That amount SHALL NOT move with the sell-back's yield. With no Refund Address on file, the order SHALL move the Exchange to `VENUE_RETURN_ADDRESS_MISSING` as #40's return does: Refund Pending, refund state `NO_REFUND_ADDRESS`, a Guest's address held for the operator; and the sell-back SHALL start once an operator sets a Refund Address or releases the held one with a `RETURN`.

#### Scenario: Return ordered with a Refund Address
- **WHEN** an operator orders the return of an Exchange that swept 0.5 BTC and whose payout failed, with a Refund Address on file
- **THEN** the guest read answers Failed with `failedReason` `EXCHANGE_FAILED` and refund `REFUNDING` of 0.5 BTC

#### Scenario: Return ordered with no Refund Address
- **WHEN** an operator orders the return of such an Exchange with no Refund Address on file
- **THEN** the Exchange reads Refund Pending with refund state `NO_REFUND_ADDRESS`, no sell-back is requested, and an operator's Refund Address starts it

### Requirement: The sell-back is a Venue Order in the reverse direction
The return SHALL sell the receive Asset back for the send Asset with a Venue Order for the completed forward orders' proceeds less their Venue fees, numbered after the forward orders and requested under `{exchangeId}:VENUE_ORDER_TRIGGERED:{n}` on `venue-order-commands`, with its result applied as any Venue Order's. A completed sell-back SHALL request its Posting under `{exchangeId}:VENUE_ORDER_POSTING_TRIGGERED:{n}`, with the legs of any Venue Order's Posting (`OWED_TO_GUESTS` debit and `VENUE` credit for the amount sold, `VENUE` debit and `OWED_TO_GUESTS` credit for the proceeds, `VENUE_FEES` debit and `VENUE` credit for its fee, `OWED_TO_GUESTS` debit and `MARGIN` credit for an unsellable leftover). The first sell-back's Posting SHALL also withhold the forward orders' Venue fees: `OWED_TO_GUESTS` debit and `VENUE_FEES` credit in the receive Asset. Zero figures SHALL be left out.

#### Scenario: Sell-back of a BTC→USDT Exchange
- **WHEN** an operator orders the return of an Exchange whose one forward order sold 1 BTC for 50 000 USDT with a 50 USDT fee
- **THEN** venue-service is sent Venue Order 2 selling 49 950 USDT for BTC under `{exchangeId}:VENUE_ORDER_TRIGGERED:2`

#### Scenario: Sell-back posted
- **WHEN** Venue Order 2 sold 49 950 USDT for 0.98 BTC with a fee of 0.001 BTC
- **THEN** ledger-service is sent the Posting under `{exchangeId}:VENUE_ORDER_POSTING_TRIGGERED:2` with `OWED_TO_GUESTS`→`VENUE` 49 950 USDT, `VENUE`→`OWED_TO_GUESTS` 0.98 BTC, `VENUE_FEES`←`VENUE` 0.001 BTC and `OWED_TO_GUESTS`→`VENUE_FEES` 50 USDT

### Requirement: A stopped sell-back waits for an operator's retry
A rejected sell-back, a sell-back that leaves a tradable remainder once its Posting is recorded, a sell-back with no result by `EXCHANGE_VENUE_ORDER_TIMEOUT`, and a refused or timed-out sell-back Posting SHALL stop the return in `VENUE_SELL_BACK_FAILED` or `VENUE_SELL_BACK_POSTING_FAILED`, logged at ERROR. A `RETRY` SHALL request a timed-out sell-back again under its own reference, place the next numbered sell-back for the same amount after a rejection, and for the tradable remainder after a remainder; a refused Posting is retried under the next numbered reference and a timed-out one under its own. A late result after a timeout SHALL still be applied.

#### Scenario: Remainder retried
- **WHEN** Venue Order 2 sold 40 000 USDT of 49 950 and left a tradable remainder of 9 950 USDT, its Posting is recorded and an operator's retry is carried out
- **THEN** Venue Order 3 selling 9 950 USDT is requested under `{exchangeId}:VENUE_ORDER_TRIGGERED:3`

#### Scenario: Sell-back that sold nothing
- **WHEN** Venue Order 2 completed having sold nothing and left a tradable remainder of 49 950 USDT
- **THEN** the return stops in `VENUE_SELL_BACK_FAILED` with no Posting requested, and a retry requests Venue Order 3 selling 49 950 USDT

#### Scenario: Rejected sell-back retried
- **WHEN** Venue Order 2 failed and an operator's retry is carried out
- **THEN** Venue Order 3 for the same amount is requested

### Requirement: The sell-back's yield settles the shortfall or the surplus
Once the last sell-back's Posting is recorded with no tradable remainder, the yield SHALL be the sum of the sell-backs' proceeds before their own fees. A shortfall (the swept amount less the yield) SHALL be recorded as a pending write-off for the Exchange through the outbox: `LOSSES` debit and `OWED_TO_GUESTS` credit in the send Asset, origin `{exchangeId}:VENUE_RETURN_SHORTFALL`, reason `Converted deposit returned for less than it was swept`, logged at ERROR, and the Exchange SHALL move to `VENUE_RETURN_SHORTFALL_TRIGGERED` and wait, with no timeout. A surplus (the yield less the swept amount) SHALL be posted under `{exchangeId}:VENUE_RETURN_SURPLUS_POSTING_TRIGGERED` (`OWED_TO_GUESTS` debit, `MARGIN` credit, send Asset), with a refusal or `EXCHANGE_POSTING_TIMEOUT` stopping the return in `VENUE_RETURN_SURPLUS_POSTING_FAILED` for an operator's retry. With neither, the return SHALL go on at once.

#### Scenario: Shortfall
- **WHEN** 1 BTC was swept and the sell-back yielded 0.98 BTC
- **THEN** one write-off of 0.02 BTC is `PENDING` for the Exchange with origin `{exchangeId}:VENUE_RETURN_SHORTFALL`, and no withdrawal is requested

#### Scenario: Surplus
- **WHEN** 1 BTC was swept and the sell-back yielded 1.01 BTC
- **THEN** ledger-service is sent `OWED_TO_GUESTS`→`MARGIN` 0.01 BTC under `{exchangeId}:VENUE_RETURN_SURPLUS_POSTING_TRIGGERED`, and once it is recorded the return goes on

### Requirement: The shortfall's write-off result moves the return on
A posted shortfall write-off SHALL signal the Exchange's Workflow, which SHALL move the Exchange to `VENUE_RETURN_SHORTFALL_COMPLETED` and go on to the withdrawal. A rejected one SHALL signal it too and stop the return in `VENUE_RETURN_SHORTFALL_FAILED`, logged at ERROR; a `RETRY` SHALL record a new write-off for the same amount under `{exchangeId}:VENUE_RETURN_SHORTFALL:{n}`, the next number, and wait again. A refused write-off Posting SHALL NOT stop the Exchange: it waits while an operator retries the write-off's Posting (write-offs).

#### Scenario: Write-off rejected, then retried
- **WHEN** an operator rejects the shortfall write-off and then orders a retry of the return
- **THEN** a new write-off is `PENDING` with origin `{exchangeId}:VENUE_RETURN_SHORTFALL:2`, and once it is approved and posted the return goes on

### Requirement: The converted deposit is withdrawn to the Refund Address
Once nothing is left to settle, the return SHALL screen the Refund Address (refund-screening) and withdraw the swept amount under `{exchangeId}:VENUE_RETURN_TRIGGERED`, with its result, retry and Posting as the return before any conversion. A balance refusal at Binance SHALL be a failed return, which waits for an operator's retry once the Venue is funded.

#### Scenario: Returned after the write-off
- **WHEN** the shortfall write-off is posted and screening proceeds
- **THEN** venue-service is sent a withdrawal of the swept 1 BTC to the Refund Address under `{exchangeId}:VENUE_RETURN_TRIGGERED`, and the completed return posts `OWED_TO_GUESTS` down to zero in both Assets

### Requirement: The converted return replays recorded histories
The Workflow change SHALL be guarded by `Workflow.getVersion` and SHALL replay every recorded history (ADR-0030). New histories SHALL cover a return with a shortfall, a sell-back retried, and a write-off rejected then retried. Each Activity of the return SHALL change state once when run twice (ADR-0011).

#### Scenario: Replay
- **WHEN** `ExchangeWorkflowReplayTest` runs
- **THEN** every recorded history replays, the three new ones included

### Requirement: Business tests return a converted deposit
Business tests SHALL return a fully converted deposit whose shortfall is written off through the Ops Console, and a part-filled sell-back retried.

#### Scenario: Shortfall written off
- **WHEN** a payout fails, an operator orders the return, the sell-back yields less than the swept amount, and an operator approves the write-off
- **THEN** the swept amount is withdrawn to the Refund Address and the Exchange reads Refunded
