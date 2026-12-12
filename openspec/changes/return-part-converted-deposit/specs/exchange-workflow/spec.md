## MODIFIED Requirements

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
