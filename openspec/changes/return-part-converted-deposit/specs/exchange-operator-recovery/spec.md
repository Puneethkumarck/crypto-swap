## RENAMED Requirements

- FROM: `### Requirement: The return from the Venue is offered before any conversion or after a payout that cannot land`
- TO: `### Requirement: The return from the Venue is offered before any conversion, after a part conversion, or after a payout that cannot land`

- FROM: `### Requirement: Business tests return a converted deposit`
- TO: `### Requirement: Business tests return a converted or part-converted deposit`

## MODIFIED Requirements

### Requirement: The return from the Venue is offered before any conversion, after a part conversion, or after a payout that cannot land
A `RETURN` SHALL be offered from `VENUE_ORDER_FAILED` only when the sweep's Posting was recorded and every forward Venue Order has a result, and then either every order failed (the return before any conversion) or at least one forward order sold part of the deposit while the completed forward orders' proceeds less their Venue fees are positive (the return of a part-converted deposit, which sells back as after the payout). From `PAYOUT_FAILED` it SHALL be offered only when the payout failed (venue-service reported it failed, also after a timeout) or was never requested because the payout amount was not positive, and in either case only while the completed forward orders' proceeds less their Venue fees are positive, so a sell-back can be placed; after a payout timeout with no result it SHALL NOT be offered, since a late payout could still land. From `VENUE_RETURN_ADDRESS_MISSING` it SHALL be offered only while a Guest's Refund Address is held. Every other Stage, including every Stage of a return already ordered, SHALL answer 409 `CSW-EXC-0037`. The order SHALL be recorded in the operator audit trail as `RETURN_FROM_VENUE`.

#### Scenario: Every order failed
- **WHEN** the sweep Posting was recorded, Venue Order 1 failed and an operator orders a return
- **THEN** the answer is 200 and the return is requested with no sell-back

#### Scenario: Part converted
- **WHEN** Venue Order 1 sold 0.3 BTC of 0.5 BTC, Venue Order 2 for the 0.19 BTC tradable remainder failed, and an operator orders a return
- **THEN** the answer is 200, the order is recorded as `RETURN_FROM_VENUE`, and Venue Order 3 selling the proceeds back is requested

#### Scenario: Stopped at the cap
- **WHEN** the Exchange stopped at the cap with a tradable remainder after its orders sold part of the deposit, and an operator orders a return
- **THEN** the answer is 200 and the sell-back is requested

#### Scenario: Orders that sold nothing
- **WHEN** the Exchange stopped at the cap and no forward order sold anything
- **THEN** a return answers 409 with error code `CSW-EXC-0037`

#### Scenario: Sold, but nothing to sell back
- **WHEN** a forward order sold part of the deposit, its proceeds are no more than its Venue fee, and the next order failed
- **THEN** a return answers 409 with error code `CSW-EXC-0037`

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

#### Scenario: Return already under way
- **WHEN** an operator orders a return while the sell-back or its write-off is under way or stopped
- **THEN** the answer is 409 with error code `CSW-EXC-0037`

### Requirement: A converted deposit's return reads as a refund from the order on
From an operator's `RETURN` after the payout or after a part conversion, the Exchange SHALL read `failedReason` `EXCHANGE_FAILED` and refund `REFUNDING` with the swept amount in the send Asset in every Stage before the withdrawal, stops included. In the Stages of the sell-back, the shortfall and the surplus it SHALL read Failed, with `delayed` true while stopped for an operator; in the Refund Address's screening it SHALL read Refund Pending, as #40's return does. That amount SHALL NOT move with the sell-back's yield. With no Refund Address on file, the order SHALL move the Exchange to `VENUE_RETURN_ADDRESS_MISSING` as #40's return does: Refund Pending, refund state `NO_REFUND_ADDRESS`, a Guest's address held for the operator; and the sell-back SHALL start once an operator sets a Refund Address or releases the held one with a `RETURN`.

#### Scenario: Return ordered with a Refund Address
- **WHEN** an operator orders the return of an Exchange that swept 0.5 BTC and whose payout failed, with a Refund Address on file
- **THEN** the guest read answers Failed with `failedReason` `EXCHANGE_FAILED` and refund `REFUNDING` of 0.5 BTC

#### Scenario: Part-converted return ordered with a Refund Address
- **WHEN** an operator orders the return of an Exchange that swept 0.5 BTC and sold 0.3 BTC of it before its next order failed, with a Refund Address on file
- **THEN** the guest read answers Failed with `failedReason` `EXCHANGE_FAILED` and refund `REFUNDING` of 0.5 BTC

#### Scenario: Return ordered with no Refund Address
- **WHEN** an operator orders the return of such an Exchange with no Refund Address on file
- **THEN** the Exchange reads Refund Pending with refund state `NO_REFUND_ADDRESS`, no sell-back is requested, and an operator's Refund Address starts it

### Requirement: The sell-back's yield settles the shortfall or the surplus
Once the last sell-back's Posting is recorded with no tradable remainder, the yield SHALL be the sum of the sell-backs' proceeds before their own fees, plus the send Asset still owed to the Guest: the swept amount less what the forward orders sold and less any leftover they posted to `MARGIN`. A forward leftover already posted to `MARGIN` SHALL stay there and so be part of the shortfall. A shortfall (the swept amount less the yield) SHALL be recorded as a pending write-off for the Exchange through the outbox: `LOSSES` debit and `OWED_TO_GUESTS` credit in the send Asset, origin `{exchangeId}:VENUE_RETURN_SHORTFALL`, reason `Converted deposit returned for less than it was swept`, logged at ERROR, and the Exchange SHALL move to `VENUE_RETURN_SHORTFALL_TRIGGERED` and wait, with no timeout. A surplus (the yield less the swept amount) SHALL be posted under `{exchangeId}:VENUE_RETURN_SURPLUS_POSTING_TRIGGERED` (`OWED_TO_GUESTS` debit, `MARGIN` credit, send Asset), with a refusal or `EXCHANGE_POSTING_TIMEOUT` stopping the return in `VENUE_RETURN_SURPLUS_POSTING_FAILED` for an operator's retry. With neither, the return SHALL go on at once.

#### Scenario: Shortfall
- **WHEN** 1 BTC was swept and the sell-back yielded 0.98 BTC
- **THEN** one write-off of 0.02 BTC is `PENDING` for the Exchange with origin `{exchangeId}:VENUE_RETURN_SHORTFALL`, and no withdrawal is requested

#### Scenario: Surplus
- **WHEN** 1 BTC was swept and the sell-back yielded 1.01 BTC
- **THEN** ledger-service is sent `OWED_TO_GUESTS`→`MARGIN` 0.01 BTC under `{exchangeId}:VENUE_RETURN_SURPLUS_POSTING_TRIGGERED`, and once it is recorded the return goes on

#### Scenario: Part-converted shortfall with a forward leftover
- **WHEN** 0.5 BTC was swept, Venue Order 1 sold 0.3 BTC and posted a 0.01 BTC leftover to `MARGIN`, Venue Order 2 failed, and the sell-back yielded 0.29 BTC
- **THEN** the yield is 0.48 BTC (0.29 sold back and 0.19 never sold), one write-off of 0.02 BTC is `PENDING`, and the 0.01 BTC stays in `MARGIN`

### Requirement: The converted return replays recorded histories
Each return branch of the Workflow SHALL record a `Workflow.getVersion` marker on entry and SHALL replay every recorded history (ADR-0030); a recorded history takes the branch its recorded Activity results chose. New histories SHALL cover a return with a shortfall, a sell-back retried, a write-off rejected then retried, a part-converted deposit returned after a rejected order, and a deposit returned after a stop at the cap. The recorded returns before any conversion SHALL still replay into the return with no sell-back. Each Activity of the return SHALL change state once when run twice (ADR-0011).

#### Scenario: Replay
- **WHEN** `ExchangeWorkflowReplayTest` runs
- **THEN** every recorded history replays, the new ones included

### Requirement: Business tests return a converted or part-converted deposit
Business tests SHALL return a fully converted deposit whose shortfall is written off through the Ops Console, a part-filled sell-back retried, and a part-converted deposit whose shortfall is written off.

#### Scenario: Shortfall written off
- **WHEN** a payout fails, an operator orders the return, the sell-back yields less than the swept amount, and an operator approves the write-off
- **THEN** the swept amount is withdrawn to the Refund Address and the Exchange reads Refunded

#### Scenario: Part-converted deposit returned
- **WHEN** a forward order part-fills, the next order is rejected, an operator orders the return, the sell-back yields less than the swept amount, and an operator approves the write-off
- **THEN** the swept amount is withdrawn to the Refund Address and the Exchange reads Refunded
