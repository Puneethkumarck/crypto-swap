# exchange-workflow Specification

## Purpose

Defines the Exchange's internal Stage and Guest-facing Status, the table of Stage changes the Exchange record allows, and the Exchange Workflow on Temporal that drives the lifecycle from creation (ADR-0005, ADR-0011, ADR-0024).

## Requirements

### Requirement: Every Stage maps to exactly one Status
The Exchange SHALL have an internal Stage and a Guest-facing Status. Every Stage SHALL map to exactly one Status. An Exchange is created in Stage `AWAITING_DEPOSIT`, whose Status is `WAITING`. `DEPOSIT_CONFIRMING` (a deposit is seen and gaining confirmations), `DEPOSIT_CONFIRMED` (it has the confirmations its Asset needs), `DEPOSIT_POSTING_TRIGGERED` (its Posting in the Ledger is requested), `DEPOSIT_POSTING_COMPLETED` (ledger-service recorded it), `DEPOSIT_POSTING_FAILED` (refused, or no result in time; an operator is waited for), `DEPOSIT_SCREENING_TRIGGERED` (its screening is requested), `DEPOSIT_SCREENING_COMPLETED` (a decision arrived) and `DEPOSIT_SCREENING_FAILED` (no decision in time; an operator is waited for) all map to `CONFIRMING`. `SWEEP_TRIGGERED`, `SWEEP_COMPLETED` and `SWEEP_FAILED` (the sweep to the Venue requested, confirmed, or failed, not reported in time, or not requested because the Venue's funding address could not be read), `VENUE_CREDIT_TRIGGERED`, `VENUE_CREDIT_COMPLETED` and `VENUE_CREDIT_FAILED` (the Venue's credit asked about, reported, or not reported in time), `SWEEP_POSTING_TRIGGERED`, `SWEEP_POSTING_COMPLETED` and `SWEEP_POSTING_FAILED` (the sweep's Posting requested, recorded, or refused or not answered in time), `VENUE_ORDER_TRIGGERED`, `VENUE_ORDER_COMPLETED` and `VENUE_ORDER_FAILED` (a Venue Order requested, reported final, or failed, not reported in time, or not requested because the Exchange reached its cap of Venue Orders) and `VENUE_ORDER_POSTING_TRIGGERED`, `VENUE_ORDER_POSTING_COMPLETED` and `VENUE_ORDER_POSTING_FAILED` (a Venue Order's Posting requested, recorded, or refused or not answered in time) all map to `EXCHANGING`. `PAYOUT_TRIGGERED` (the payout's withdrawal requested) and `PAYOUT_FAILED` (the withdrawal failed, was not reported in time, or could not be requested because the payout amount was not positive; an operator is waited for) map to `SENDING`. `PAYOUT_COMPLETED` (the withdrawal confirmed) and `PAYOUT_POSTING_TRIGGERED`, `PAYOUT_POSTING_COMPLETED` and `PAYOUT_POSTING_FAILED` (the payout's Posting requested, recorded, or refused or not answered in time) map to `FINISHED`. `REFUND_TRIGGERED` (the refund of a deposit that cannot be exchanged requested), `REFUND_FAILED` (the refund failed, was not reported in time, or could not be requested because the network fee could not be read; an operator is waited for) and `REFUND_UNAVAILABLE` (the deposit is no larger than the network fee for returning it, so nothing is refunded) map to `FAILED`. `REFUND_ADDRESS_MISSING` (a refund is due and no Refund Address is on file; the Guest is asked for one) maps to `REFUND_PENDING`. `REFUND_COMPLETED` (the refund confirmed) and `REFUND_POSTING_TRIGGERED`, `REFUND_POSTING_COMPLETED` and `REFUND_POSTING_FAILED` (the refund's Posting requested, recorded, or refused or not answered in time) map to `REFUNDED`. `DEPOSIT_HELD` (screening held the deposit for an operator's review) maps to `VERIFYING`. `AWAITING_APPROVAL` (the fresh Estimate before the sweep is worse than the original beyond the threshold; the Guest's answer is waited for) maps to `AWAITING_APPROVAL`. `UNAPPROVED_REFUND_TRIGGERED` (the refund of a deposit whose new Estimate the Guest declined or did not answer in time requested) maps to `REFUND_PENDING`. `HOLDING_MOVE_TRIGGERED`, `HOLDING_MOVE_COMPLETED` and `HOLDING_MOVE_FAILED` (the move of an unclaimed deposit to the holding wallet requested, confirmed, or failed, not reported in time, or not requested because the network fee could not be read; an operator is waited for), `HOLDING_POSTING_TRIGGERED`, `HOLDING_POSTING_COMPLETED` and `HOLDING_POSTING_FAILED` (the move's Posting requested, recorded, or refused or not answered in time) and `HOLDING_REFUND_TRIGGERED` (the refund of the moved deposit from the holding wallet requested) map to `REFUND_PENDING`. `REFUND_SCREENING_TRIGGERED`, `REFUND_SCREENING_COMPLETED` and `REFUND_SCREENING_FAILED` (the Refund Address's screening before a refund requested, proceeded, or refused, held or not answered in time; an operator is waited for) map to `REFUND_PENDING`. The Stages of a converted deposit's return from the Venue map to `FAILED`: `VENUE_SELL_BACK_TRIGGERED`, `VENUE_SELL_BACK_COMPLETED` and `VENUE_SELL_BACK_FAILED` (a sell-back Venue Order requested, reported final, or failed, not reported in time, or leaving a tradable remainder; an operator is waited for), `VENUE_SELL_BACK_POSTING_TRIGGERED`, `VENUE_SELL_BACK_POSTING_COMPLETED` and `VENUE_SELL_BACK_POSTING_FAILED` (its Posting requested, recorded, or refused or not answered in time), `VENUE_RETURN_SHORTFALL_TRIGGERED`, `VENUE_RETURN_SHORTFALL_COMPLETED` and `VENUE_RETURN_SHORTFALL_FAILED` (the shortfall's write-off pending, posted, or rejected; an operator is waited for) and `VENUE_RETURN_SURPLUS_POSTING_TRIGGERED`, `VENUE_RETURN_SURPLUS_POSTING_COMPLETED` and `VENUE_RETURN_SURPLUS_POSTING_FAILED` (the surplus's Posting to `MARGIN` requested, recorded, or refused or not answered in time). `EXPIRED` (no deposit arrived by the deadline) maps to `EXPIRED`. The Status SHALL be one of `WAITING`, `CONFIRMING`, `EXCHANGING`, `SENDING`, `FINISHED`, `AWAITING_APPROVAL`, `VERIFYING`, `FAILED`, `REFUND_PENDING`, `REFUNDED` and `EXPIRED`. Only the Status SHALL leave exchange-service's guest routes.

#### Scenario: Stage-to-Status test
- **WHEN** the Stage-to-Status test runs over every Stage
- **THEN** each Stage maps to exactly one Status, `AWAITING_DEPOSIT` maps to `WAITING`, `DEPOSIT_CONFIRMING`, `DEPOSIT_CONFIRMED`, the three `DEPOSIT_POSTING_*` Stages, `DEPOSIT_SCREENING_TRIGGERED`, `DEPOSIT_SCREENING_COMPLETED` and `DEPOSIT_SCREENING_FAILED` map to `CONFIRMING`, the three `SWEEP_*` Stages other than the sweep Posting's, the three `VENUE_CREDIT_*` Stages, the three `SWEEP_POSTING_*` Stages, the three `VENUE_ORDER_*` Stages other than the Venue Order Posting's and the three `VENUE_ORDER_POSTING_*` Stages map to `EXCHANGING`, `PAYOUT_TRIGGERED` and `PAYOUT_FAILED` map to `SENDING`, `PAYOUT_COMPLETED` and the three `PAYOUT_POSTING_*` Stages map to `FINISHED`, `REFUND_TRIGGERED`, `REFUND_FAILED`, `REFUND_UNAVAILABLE`, the three `VENUE_SELL_BACK_*` Stages other than the sell-back Posting's, the three `VENUE_SELL_BACK_POSTING_*` Stages, the three `VENUE_RETURN_SHORTFALL_*` Stages and the three `VENUE_RETURN_SURPLUS_POSTING_*` Stages map to `FAILED`, `REFUND_ADDRESS_MISSING`, `UNAPPROVED_REFUND_TRIGGERED`, the three `HOLDING_MOVE_*` Stages, the three `HOLDING_POSTING_*` Stages, `HOLDING_REFUND_TRIGGERED` and the three `REFUND_SCREENING_*` Stages map to `REFUND_PENDING`, `AWAITING_APPROVAL` maps to `AWAITING_APPROVAL`, `REFUND_COMPLETED` and the three `REFUND_POSTING_*` Stages map to `REFUNDED`, `DEPOSIT_HELD` maps to `VERIFYING`, and `EXPIRED` maps to `EXPIRED`

### Requirement: The Exchange record allows only listed Stage changes
The Exchange aggregate SHALL hold its Stage changes in one state machine table and SHALL refuse any Stage change the table does not list, with a retryable exception. The record SHALL keep every Stage it has had, with the time from the injected clock. The table lists `AWAITING_DEPOSIT` to `DEPOSIT_CONFIRMING`, `DEPOSIT_CONFIRMING` to `DEPOSIT_CONFIRMED` and to `AWAITING_DEPOSIT`, `DEPOSIT_CONFIRMED` to `DEPOSIT_POSTING_TRIGGERED`, `DEPOSIT_POSTING_TRIGGERED` to `DEPOSIT_POSTING_COMPLETED` and to `DEPOSIT_POSTING_FAILED`, `DEPOSIT_POSTING_FAILED` to `DEPOSIT_POSTING_COMPLETED`, `DEPOSIT_POSTING_COMPLETED` to `DEPOSIT_SCREENING_TRIGGERED`, `DEPOSIT_SCREENING_TRIGGERED` to `DEPOSIT_SCREENING_COMPLETED` and to `DEPOSIT_SCREENING_FAILED`, `DEPOSIT_SCREENING_FAILED` to `DEPOSIT_SCREENING_COMPLETED`, `DEPOSIT_SCREENING_COMPLETED` to `DEPOSIT_HELD`, to `SWEEP_TRIGGERED`, to `SWEEP_FAILED`, to `REFUND_TRIGGERED`, to `REFUND_FAILED`, to `REFUND_UNAVAILABLE`, to `REFUND_ADDRESS_MISSING` and to `AWAITING_APPROVAL`, `AWAITING_APPROVAL` to `SWEEP_TRIGGERED`, to `SWEEP_FAILED`, to `UNAPPROVED_REFUND_TRIGGERED`, to `REFUND_FAILED`, to `REFUND_UNAVAILABLE` and to `REFUND_ADDRESS_MISSING`, `REFUND_ADDRESS_MISSING` to `REFUND_TRIGGERED`, to `UNAPPROVED_REFUND_TRIGGERED`, to `REFUND_FAILED`, to `REFUND_UNAVAILABLE`, to `HOLDING_MOVE_TRIGGERED` and to `HOLDING_MOVE_FAILED`, `HOLDING_MOVE_TRIGGERED` to `HOLDING_MOVE_COMPLETED` and to `HOLDING_MOVE_FAILED`, `HOLDING_MOVE_FAILED` to `HOLDING_MOVE_COMPLETED`, `HOLDING_MOVE_COMPLETED` to `HOLDING_POSTING_TRIGGERED`, `HOLDING_POSTING_TRIGGERED` to `HOLDING_POSTING_COMPLETED` and to `HOLDING_POSTING_FAILED`, `HOLDING_POSTING_FAILED` to `HOLDING_POSTING_COMPLETED`, `HOLDING_POSTING_COMPLETED` and `HOLDING_POSTING_FAILED` each to `HOLDING_REFUND_TRIGGERED`, to `REFUND_FAILED` and to `REFUND_UNAVAILABLE`, `HOLDING_REFUND_TRIGGERED` to `REFUND_COMPLETED` and to `REFUND_FAILED`, `UNAPPROVED_REFUND_TRIGGERED` to `REFUND_COMPLETED` and to `REFUND_FAILED`, `SWEEP_TRIGGERED` to `SWEEP_COMPLETED` and to `SWEEP_FAILED`, `SWEEP_FAILED` to `SWEEP_COMPLETED`, `SWEEP_COMPLETED` to `VENUE_CREDIT_TRIGGERED`, `VENUE_CREDIT_TRIGGERED` to `VENUE_CREDIT_COMPLETED` and to `VENUE_CREDIT_FAILED`, `VENUE_CREDIT_FAILED` to `VENUE_CREDIT_COMPLETED`, `VENUE_CREDIT_COMPLETED` to `SWEEP_POSTING_TRIGGERED`, `SWEEP_POSTING_TRIGGERED` to `SWEEP_POSTING_COMPLETED` and to `SWEEP_POSTING_FAILED`, `SWEEP_POSTING_FAILED` to `SWEEP_POSTING_COMPLETED`, `SWEEP_POSTING_COMPLETED` to `VENUE_ORDER_TRIGGERED`, `VENUE_ORDER_TRIGGERED` to `VENUE_ORDER_COMPLETED` and to `VENUE_ORDER_FAILED`, `VENUE_ORDER_FAILED` to `VENUE_ORDER_COMPLETED`, `VENUE_ORDER_COMPLETED` to `VENUE_ORDER_POSTING_TRIGGERED`, to `VENUE_ORDER_TRIGGERED`, to `VENUE_ORDER_FAILED`, to `PAYOUT_TRIGGERED` and to `PAYOUT_FAILED`, `VENUE_ORDER_POSTING_TRIGGERED` to `VENUE_ORDER_POSTING_COMPLETED` and to `VENUE_ORDER_POSTING_FAILED`, `VENUE_ORDER_POSTING_FAILED` to `VENUE_ORDER_POSTING_COMPLETED`, `VENUE_ORDER_POSTING_COMPLETED` to `VENUE_ORDER_TRIGGERED`, to `VENUE_ORDER_FAILED`, to `PAYOUT_TRIGGERED` and to `PAYOUT_FAILED`, `PAYOUT_TRIGGERED` to `PAYOUT_COMPLETED` and to `PAYOUT_FAILED`, `PAYOUT_FAILED` to `PAYOUT_COMPLETED`, `PAYOUT_COMPLETED` to `PAYOUT_POSTING_TRIGGERED`, `PAYOUT_POSTING_TRIGGERED` to `PAYOUT_POSTING_COMPLETED` and to `PAYOUT_POSTING_FAILED`, `PAYOUT_POSTING_FAILED` to `PAYOUT_POSTING_COMPLETED`, `REFUND_TRIGGERED` to `REFUND_COMPLETED` and to `REFUND_FAILED`, `REFUND_FAILED` to `REFUND_COMPLETED`, `REFUND_COMPLETED` to `REFUND_POSTING_TRIGGERED`, `REFUND_POSTING_TRIGGERED` to `REFUND_POSTING_COMPLETED` and to `REFUND_POSTING_FAILED`, `REFUND_POSTING_FAILED` to `REFUND_POSTING_COMPLETED`, `AWAITING_DEPOSIT` to `EXPIRED` and `EXPIRED` to `DEPOSIT_CONFIRMING`. Before a refund is sent, each of `DEPOSIT_RELEASED`, `DEPOSIT_REFUSED`, `DEPOSIT_SCREENING_COMPLETED`, `SWEEP_FAILED`, `AWAITING_APPROVAL`, `REFUND_ADDRESS_MISSING`, `HOLDING_MOVE_FAILED`, `HOLDING_POSTING_COMPLETED`, `HOLDING_POSTING_FAILED` and `REFUND_FAILED` goes to `REFUND_SCREENING_TRIGGERED`; `REFUND_SCREENING_TRIGGERED` to `REFUND_SCREENING_COMPLETED`, to `REFUND_SCREENING_FAILED` and to `REFUND_FAILED`; `REFUND_SCREENING_FAILED` to `REFUND_SCREENING_COMPLETED`, to `REFUND_SCREENING_TRIGGERED` and to `REFUND_FAILED`; and `REFUND_SCREENING_COMPLETED` to `REFUND_TRIGGERED`, to `UNAPPROVED_REFUND_TRIGGERED`, to `HOLDING_REFUND_TRIGGERED`, to `REFUND_UNAVAILABLE` and to `REFUND_FAILED`. For the return of a converted deposit, `PAYOUT_FAILED` goes to `VENUE_SELL_BACK_TRIGGERED` and to `VENUE_RETURN_ADDRESS_MISSING`; after a part conversion, `VENUE_ORDER_FAILED` goes to `VENUE_SELL_BACK_TRIGGERED`; `VENUE_RETURN_ADDRESS_MISSING` to `VENUE_SELL_BACK_TRIGGERED`; `VENUE_SELL_BACK_TRIGGERED` to `VENUE_SELL_BACK_COMPLETED` and to `VENUE_SELL_BACK_FAILED`; `VENUE_SELL_BACK_FAILED` to `VENUE_SELL_BACK_COMPLETED` and to `VENUE_SELL_BACK_TRIGGERED`; `VENUE_SELL_BACK_COMPLETED` to `VENUE_SELL_BACK_POSTING_TRIGGERED` and to `VENUE_SELL_BACK_FAILED` (a sell-back that sold nothing and left a tradable remainder); `VENUE_SELL_BACK_POSTING_TRIGGERED` to `VENUE_SELL_BACK_POSTING_COMPLETED` and to `VENUE_SELL_BACK_POSTING_FAILED`; `VENUE_SELL_BACK_POSTING_FAILED` to `VENUE_SELL_BACK_POSTING_COMPLETED` and to `VENUE_SELL_BACK_POSTING_TRIGGERED`; `VENUE_SELL_BACK_POSTING_COMPLETED` to `VENUE_SELL_BACK_FAILED`, to `VENUE_RETURN_SHORTFALL_TRIGGERED`, to `VENUE_RETURN_SURPLUS_POSTING_TRIGGERED` and to `REFUND_SCREENING_TRIGGERED`; `VENUE_RETURN_SHORTFALL_TRIGGERED` to `VENUE_RETURN_SHORTFALL_COMPLETED` and to `VENUE_RETURN_SHORTFALL_FAILED`; `VENUE_RETURN_SHORTFALL_FAILED` to `VENUE_RETURN_SHORTFALL_TRIGGERED`; `VENUE_RETURN_SHORTFALL_COMPLETED` to `REFUND_SCREENING_TRIGGERED`; `VENUE_RETURN_SURPLUS_POSTING_TRIGGERED` to `VENUE_RETURN_SURPLUS_POSTING_COMPLETED` and to `VENUE_RETURN_SURPLUS_POSTING_FAILED`; `VENUE_RETURN_SURPLUS_POSTING_FAILED` to `VENUE_RETURN_SURPLUS_POSTING_COMPLETED` and to `VENUE_RETURN_SURPLUS_POSTING_TRIGGERED`; and `VENUE_RETURN_SURPLUS_POSTING_COMPLETED` to `REFUND_SCREENING_TRIGGERED`. A listed change that moves the Status publishes it.

#### Scenario: Transition test
- **WHEN** the transition test tries every pair of Stages
- **THEN** exactly the pairs the table lists are allowed and every other pair is refused

#### Scenario: Stage history
- **WHEN** an Exchange is created
- **THEN** its Stage history holds one entry, `AWAITING_DEPOSIT`, at the creation time

#### Scenario: Stage history after a confirmed deposit
- **WHEN** an Exchange's first deposit already has the confirmations its Asset needs
- **THEN** its Stage history holds `AWAITING_DEPOSIT`, `DEPOSIT_CONFIRMING` and `DEPOSIT_CONFIRMED`, in that order

#### Scenario: Stage history after a held deposit
- **WHEN** an Exchange's confirmed deposit is screened and held
- **THEN** its Stage history ends with `DEPOSIT_CONFIRMED`, `DEPOSIT_POSTING_TRIGGERED`, `DEPOSIT_POSTING_COMPLETED`, `DEPOSIT_SCREENING_TRIGGERED`, `DEPOSIT_SCREENING_COMPLETED` and `DEPOSIT_HELD`, in that order

#### Scenario: Stage history after a swept deposit
- **WHEN** an Exchange's clear deposit is swept, credited on the Venue and its sweep recorded in the Ledger
- **THEN** its Stage history ends with `DEPOSIT_SCREENING_COMPLETED`, `SWEEP_TRIGGERED`, `SWEEP_COMPLETED`, `VENUE_CREDIT_TRIGGERED`, `VENUE_CREDIT_COMPLETED`, `SWEEP_POSTING_TRIGGERED` and `SWEEP_POSTING_COMPLETED`, in that order, and one Status change, to Exchanging, was published after the one to Confirming

#### Scenario: Stage history after a re-priced order
- **WHEN** an Exchange's first Venue Order fills in part, is recorded, and its remainder is sold by a second order
- **THEN** its Stage history after `SWEEP_POSTING_COMPLETED` is `VENUE_ORDER_TRIGGERED`, `VENUE_ORDER_COMPLETED`, `VENUE_ORDER_POSTING_TRIGGERED`, `VENUE_ORDER_POSTING_COMPLETED`, then the same four again, in that order

#### Scenario: Stage history after a late deposit
- **WHEN** an Expired Exchange receives its first deposit
- **THEN** its Stage history holds `AWAITING_DEPOSIT`, `EXPIRED` and `DEPOSIT_CONFIRMING`, in that order, and a Status change to Confirming is published

#### Scenario: Stage history after a dropped deposit
- **WHEN** an Exchange's deposit is dropped while it is gaining confirmations
- **THEN** its Stage history holds `AWAITING_DEPOSIT`, `DEPOSIT_CONFIRMING` and `AWAITING_DEPOSIT`, in that order, and a Status change to Waiting is published

#### Scenario: Stage history after a payout
- **WHEN** an Exchange's last Venue Order's Posting is recorded, its payout is confirmed and the payout's Posting is recorded
- **THEN** its Stage history after `VENUE_ORDER_POSTING_COMPLETED` is `PAYOUT_TRIGGERED`, `PAYOUT_COMPLETED`, `PAYOUT_POSTING_TRIGGERED` and `PAYOUT_POSTING_COMPLETED`, in that order, and two Status changes, to Sending and to Finished, were published after the one to Exchanging

#### Scenario: Stage history after a refund
- **WHEN** an Exchange's screened deposit is outside the pair's limits, its Refund Address is screened and proceeds, its refund is confirmed and the refund's Posting is recorded
- **THEN** its Stage history after `DEPOSIT_SCREENING_COMPLETED` is `REFUND_SCREENING_TRIGGERED`, `REFUND_SCREENING_COMPLETED`, `REFUND_TRIGGERED`, `REFUND_COMPLETED`, `REFUND_POSTING_TRIGGERED` and `REFUND_POSTING_COMPLETED`, in that order, and three Status changes, to Refund Pending, to Failed and to Refunded, were published after the one to Confirming

#### Scenario: Stage history after a Refund Address is given
- **WHEN** an Exchange in `REFUND_ADDRESS_MISSING` is given a Refund Address and its refund is requested
- **THEN** its Stage history ends with `DEPOSIT_SCREENING_COMPLETED`, `REFUND_ADDRESS_MISSING`, `REFUND_SCREENING_TRIGGERED`, `REFUND_SCREENING_COMPLETED` and `REFUND_TRIGGERED`, in that order, and Status changes to Refund Pending and then to Failed were published

#### Scenario: Stage history after an approval
- **WHEN** an Exchange's screened deposit drifts beyond the threshold, the Guest approves and the sweep is requested
- **THEN** its Stage history after `DEPOSIT_SCREENING_COMPLETED` is `AWAITING_APPROVAL` and `SWEEP_TRIGGERED`, in that order, and Status changes to Awaiting Approval and then to Exchanging were published after the one to Confirming

#### Scenario: Stage history after a decline
- **WHEN** an Exchange with a Refund Address in `AWAITING_APPROVAL` is declined, its refund confirmed and its Posting recorded
- **THEN** its Stage history after `DEPOSIT_SCREENING_COMPLETED` is `AWAITING_APPROVAL`, `REFUND_SCREENING_TRIGGERED`, `REFUND_SCREENING_COMPLETED`, `UNAPPROVED_REFUND_TRIGGERED`, `REFUND_COMPLETED`, `REFUND_POSTING_TRIGGERED` and `REFUND_POSTING_COMPLETED`, in that order, and Status changes to Awaiting Approval, to Refund Pending and to Refunded were published after the one to Confirming

#### Scenario: Stage history after a move to the holding wallet and a later claim
- **WHEN** an Exchange in `REFUND_ADDRESS_MISSING` gets no Refund Address before the holding-move timer, its move is confirmed and posted, and a Refund Address is then given and its refund confirmed
- **THEN** its Stage history after `REFUND_ADDRESS_MISSING` is `HOLDING_MOVE_TRIGGERED`, `HOLDING_MOVE_COMPLETED`, `HOLDING_POSTING_TRIGGERED`, `HOLDING_POSTING_COMPLETED`, `REFUND_SCREENING_TRIGGERED`, `REFUND_SCREENING_COMPLETED`, `HOLDING_REFUND_TRIGGERED` and `REFUND_COMPLETED`, in that order, and the only Status change published after the one to Refund Pending is to Refunded

### Requirement: The Exchange Workflow is started through the outbox
Creating an Exchange SHALL write the Exchange record and a Workflow start entry to exchange-service's transactional outbox in one transaction, keyed by the Exchange ID (ADR-0024). After that transaction commits, the outbox relay SHALL start the Exchange Workflow on Temporal with the Exchange ID as its Workflow ID. The relay SHALL retry until the start succeeds. A start that finds a Workflow with that ID already started, whether running or closed, SHALL count as done and SHALL NOT start a second one. A creation that does not commit SHALL start no Workflow.

#### Scenario: Workflow running after creation
- **WHEN** an Exchange is created
- **THEN** a Workflow whose ID is the Exchange ID is soon running on Temporal

#### Scenario: Start retried
- **WHEN** the first attempt to start the Workflow fails
- **THEN** the relay tries again and the Workflow is started once

#### Scenario: Workflow already started
- **WHEN** the start entry is relayed again after its Workflow was started
- **THEN** the relay counts the start as done, and one Workflow with that ID exists

#### Scenario: Refused creation starts nothing
- **WHEN** creation is refused
- **THEN** no start entry is written and no Workflow is started

### Requirement: The Workflow starts in Waiting and arms the expiry timer
The Exchange Workflow SHALL start with the Exchange in Status Waiting. It SHALL wait for a deposit signal or for a durable timer that fires at the Exchange's deposit deadline, whichever comes first, the deadline taken from the start entry rather than from when the start ran, so a start that lags creation does not move the deadline. Once a deposit is recorded, the deadline SHALL no longer apply, unless a drop of that deposit returns the Exchange to Waiting; the deadline then applies again from the start (exchange-deposit). Workflow code SHALL take its time from Temporal.

#### Scenario: Timer armed to the deadline
- **WHEN** a Workflow starts for an Exchange whose deadline is 24 hours away, on Temporal's time-skipping test environment
- **THEN** the Exchange is not expired 23 hours later and is expired 24 hours later

#### Scenario: Start that lags creation
- **WHEN** a Workflow starts 1 hour after its Exchange was created
- **THEN** its timer fires at the Exchange's deadline, 23 hours after the start

#### Scenario: Deadline already passed
- **WHEN** a Workflow starts after its Exchange's deadline
- **THEN** the Exchange is expired at once

#### Scenario: Deposit before the deadline
- **WHEN** a deposit is signalled 2 hours after the start of a Workflow whose deadline is 24 hours away, and its confirmations are not yet reached
- **THEN** the Exchange is not expired, and the Workflow is still running 30 hours after its start, waiting for confirmations

### Requirement: The Workflow applies each deposit signal once, in order
The Workflow SHALL apply deposit signals one at a time, in the order received, each through an Activity that records it. It SHALL ignore a signal for the transfer it last applied whose confirmations are not above those applied. It SHALL end its wait for deposits once an Activity reports the deposit confirmed, and SHALL then have the deposit recorded in the Ledger (exchange-deposit) and, once recorded, screened (exchange-deposit-screening). A proceed decision SHALL be followed by the check of the amount received against the pair's limits (exchange-refund); an amount within them SHALL be followed by the sweep, the Venue's credit and the sweep's Posting (exchange-sweep), and one outside them by the refund and its Posting (exchange-refund); a recorded sweep Posting by the conversion on the Venue (exchange-conversion), and the end of the conversion by the payout and its Posting (exchange-payout). The Workflow completes once a hold or refuse decision is applied, once a refused Posting, a failed sweep or a failed Venue Order is applied, once the sweep could not be requested or the limits could not be read, once the refund could not be requested, failed, or ended with nothing to refund or no Refund Address, once the cap of Venue Orders is reached, or once the payout could not be requested or failed. Once the refund's Posting result or the payout's Posting result is applied, the Workflow runs the Deposit Address cooldown and completes when it is settled (deposit-address-cooldown); the operator's retries are #40 and the operator's review of a held Exchange is #38.

#### Scenario: Confirmations reached
- **WHEN** a Workflow receives deposit signals with 0 and then 2 confirmations for a BTC Exchange
- **THEN** its Activity records each, reports the deposit confirmed after the second, and the Workflow requests the deposit's Posting and waits for its result

#### Scenario: Redelivered signal
- **WHEN** a Workflow receives the same deposit signal twice
- **THEN** its Activity runs once for it

#### Scenario: Screening applied
- **WHEN** the Workflow of a confirmed deposit receives a hold decision for its screening reference
- **THEN** its Activity applies the decision and the Workflow completes

#### Scenario: Proceed continues into the sweep
- **WHEN** the Workflow of a confirmed deposit receives a proceed decision for its screening reference
- **THEN** its Activity applies the decision, the Workflow checks the amount received against the pair's limits and, the amount being within them, requests the sweep and waits for its result, and once the sweep's Posting is recorded it requests the first Venue Order

#### Scenario: Proceed on an amount outside the limits
- **WHEN** the Workflow of a confirmed deposit outside the pair's limits receives a proceed decision for its screening reference
- **THEN** the Workflow requests the refund instead of the sweep and waits for its result, and once the refund is confirmed and its Posting's result applied, the Workflow starts the cooldown

#### Scenario: Conversion ends the Workflow
- **WHEN** a Venue Order leaves no tradable remainder and its Posting is recorded
- **THEN** the Workflow requests the payout and waits for its result, and once the payout is confirmed and its Posting's result applied, the Workflow starts the cooldown

### Requirement: The expiry timer moves a Waiting Exchange to Expired
When the expiry timer fires and the Exchange has recorded no deposit, the Workflow SHALL run an Activity that moves the Exchange to Expired, in one transaction with the Status change's outbox entry. The Activity SHALL read time only from the injected clock. Run again, or on an Exchange that is no longer Waiting, it SHALL change nothing and publish nothing. The deposit deadline is configuration, `EXCHANGE_DEPOSIT_WINDOW`, 24 hours by default.

#### Scenario: No deposit by the deadline
- **WHEN** the expiry timer of a Waiting Exchange fires
- **THEN** the Exchange reads as Expired, its Stage history ends with `EXPIRED` at the time of the injected clock, and one Status change to Expired is published

#### Scenario: Expiry Activity run twice
- **WHEN** the Activity that expires an Exchange runs again
- **THEN** the Exchange and the outbox are as after its first run

#### Scenario: Exchange no longer Waiting
- **WHEN** the Activity that expires an Exchange runs on an Exchange in Confirming
- **THEN** the Exchange stays in Confirming and nothing is published

#### Scenario: Expired end to end
- **WHEN** a business test creates an Exchange with a deposit window of a few seconds and sends no deposit
- **THEN** the public API answers Expired, and the Status topic carries an Expired record keyed by the Exchange ID

### Requirement: The late-deposit window is a Workflow timer
After it expires the Exchange, the Workflow SHALL wait for a deposit signal or for a second durable timer that fires when the late-deposit window ends, measured from the deposit deadline. A deposit in the window SHALL be applied as any deposit is, and the Workflow SHALL then wait for its confirmations. When the window ends with no deposit recorded, the Exchange SHALL stay Expired and the Workflow SHALL run the Deposit Address cooldown (deposit-address-cooldown), completing when it is settled.

#### Scenario: Window still open
- **WHEN** an Exchange expired at its deadline, on Temporal's time-skipping test environment, and 6 days and 23 hours have passed since without a deposit
- **THEN** the Workflow is still running

#### Scenario: Window ends
- **WHEN** 7 days have passed since an Exchange's deadline without a deposit
- **THEN** the Exchange stays Expired and its cooldown starts

#### Scenario: Deposit in the window
- **WHEN** a deposit is signalled 3 days after an Exchange expired
- **THEN** its Activity records the deposit, and the Workflow waits for its confirmations past the end of the window

#### Scenario: Window measured from the deadline
- **WHEN** the expiry Activity runs some time after the deadline, as after a worker outage
- **THEN** the window still ends 7 days after the deadline

### Requirement: The late-deposit window is configuration
The late-deposit window SHALL be read from `EXCHANGE_LATE_DEPOSIT_WINDOW`, 7 days by default. The service SHALL refuse to start when it is not positive.

#### Scenario: Default window
- **WHEN** `EXCHANGE_LATE_DEPOSIT_WINDOW` is not set
- **THEN** the late-deposit window is 7 days

#### Scenario: Invalid window
- **WHEN** `EXCHANGE_LATE_DEPOSIT_WINDOW` is `PT0S`
- **THEN** the service does not start

### Requirement: A deposit that races the expiry timer is applied once
A deposit signal that arrives about the deadline, before the timer fires, while the expiry runs, or after it, SHALL be applied once and in order with the expiry. The Exchange SHALL end in exactly one Stage, in Status Confirming: its Stage history moves from `AWAITING_DEPOSIT` to `DEPOSIT_CONFIRMING`, directly or through `EXPIRED`, and the deposit is recorded once.

#### Scenario: Deposit a second before the deadline
- **WHEN** a deposit is signalled one second before the deadline
- **THEN** the Exchange is in Confirming, its Stage history goes from `AWAITING_DEPOSIT` to `DEPOSIT_CONFIRMING` without `EXPIRED`, one Status change to Confirming is published, and the deposit is recorded once

#### Scenario: Deposit while the expiry runs
- **WHEN** the expiry timer has fired and a deposit is signalled while the Activity that expires the Exchange runs
- **THEN** the deposit is applied after the expiry: the Exchange is in Confirming, its Stage history goes `AWAITING_DEPOSIT`, `EXPIRED`, `DEPOSIT_CONFIRMING`, the Status changes to Expired and then Confirming are published, and the deposit is recorded once

#### Scenario: Deposit a second after the deadline
- **WHEN** a deposit is signalled one second after the deadline
- **THEN** the Exchange is in Confirming, its Stage history goes `AWAITING_DEPOSIT`, `EXPIRED`, `DEPOSIT_CONFIRMING`, and the deposit is recorded once

#### Scenario: Deposit received as the timer fires
- **WHEN** a deposit signal is received in the Workflow task in which the expiry timer fires
- **THEN** the deposit is applied first and the Exchange is not expired

### Requirement: A running Exchange Workflow replays on the current code
exchange-service SHALL keep recorded histories of the Exchange Workflow with its tests, and the fast and full checks SHALL replay every one of them against the current Workflow code. A history that no longer replays SHALL fail the check and name the history. The histories SHALL include at least one finished and one still-running Exchange, Signals, and the amount check with the wait after it.

#### Scenario: Committed histories replay
- **WHEN** the fast check runs on the current Workflow code
- **THEN** every committed history replays without a non-determinism or deserialization failure

#### Scenario: An Activity result of a changed type
- **WHEN** an Activity's result type changes so that a recorded result no longer deserializes, as `checkAmountReceived`'s did in #32
- **THEN** the replay check fails and names the history that holds the old result

#### Scenario: An Activity added before a recorded step
- **WHEN** the Workflow calls a new Activity before a step that a history already recorded
- **THEN** the replay check fails and names that history

#### Scenario: A running Exchange in the histories
- **WHEN** the committed histories are listed
- **THEN** at least one ends with the Workflow still running, waiting on a Signal or a timer

### Requirement: A change that breaks replay is branched once Exchanges outlive a deploy
Once an environment keeps Exchanges in flight across a deploy, a Workflow change that breaks the replay of a committed history SHALL keep that history and branch with `Workflow.getVersion`. A new Workflow type is used only for a rewrite that a branch cannot express. Until then, such a change MAY record the histories again in its own pull request and SHALL say so there. The rule SHALL be written in an ADR.

#### Scenario: Before the first kept environment
- **WHEN** a Workflow change breaks replay and no environment keeps Exchanges across a deploy
- **THEN** its pull request records the histories again and says that it did

#### Scenario: After the first kept environment
- **WHEN** a Workflow change breaks replay after an environment keeps Exchanges across a deploy
- **THEN** the committed history is kept unchanged, the change branches with `Workflow.getVersion`, and the replay check passes on both the old history and a newly recorded one

### Requirement: The Guest-facing Status is the Stage's Status unless an extra deposit is open
The Exchange's Status SHALL be its Stage's Status, except while an extra deposit record counts as open, when it SHALL be Verifying. The guest read SHALL then also answer `ownStatus`, the Stage's Status, and omit it otherwise. Decisions that depend on the Exchange's own progress (the approval answer, the Refund Address, notices, the late-deposit fit) SHALL use the Stage's Status. Every Stage still maps to exactly one Status.

#### Scenario: Awaiting Approval under the overlay
- **WHEN** an Exchange in `AWAITING_APPROVAL` has an open extra deposit record
- **THEN** the guest read answers Status Verifying, `verifyingReason` `IRREGULAR_DEPOSIT`, `ownStatus` Awaiting Approval and its `approval`, and the Guest's approval is accepted

#### Scenario: No overlay
- **WHEN** an Exchange has no extra deposit record counting as open
- **THEN** the guest read answers its Stage's Status and no `ownStatus`

#### Scenario: Screening hold and overlay
- **WHEN** an Exchange in `DEPOSIT_HELD` also has an open extra deposit record
- **THEN** it reads Verifying with `verifyingReason` `DEPOSIT_SCREENING`
