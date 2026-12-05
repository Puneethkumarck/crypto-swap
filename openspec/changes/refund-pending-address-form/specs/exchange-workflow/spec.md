# Spec Delta

## MODIFIED Requirements

### Requirement: Every Stage maps to exactly one Status
The Exchange SHALL have an internal Stage and a Guest-facing Status. Every Stage SHALL map to exactly one Status. An Exchange is created in Stage `AWAITING_DEPOSIT`, whose Status is `WAITING`. `DEPOSIT_CONFIRMING` (a deposit is seen and gaining confirmations), `DEPOSIT_CONFIRMED` (it has the confirmations its Asset needs), `DEPOSIT_POSTING_TRIGGERED` (its Posting in the Ledger is requested), `DEPOSIT_POSTING_COMPLETED` (ledger-service recorded it), `DEPOSIT_POSTING_FAILED` (refused, or no result in time; an operator is waited for), `DEPOSIT_SCREENING_TRIGGERED` (its screening is requested), `DEPOSIT_SCREENING_COMPLETED` (a decision arrived) and `DEPOSIT_SCREENING_FAILED` (no decision in time; an operator is waited for) all map to `CONFIRMING`. `SWEEP_TRIGGERED`, `SWEEP_COMPLETED` and `SWEEP_FAILED` (the sweep to the Venue requested, confirmed, or failed, not reported in time, or not requested because the Venue's funding address could not be read), `VENUE_CREDIT_TRIGGERED`, `VENUE_CREDIT_COMPLETED` and `VENUE_CREDIT_FAILED` (the Venue's credit asked about, reported, or not reported in time), `SWEEP_POSTING_TRIGGERED`, `SWEEP_POSTING_COMPLETED` and `SWEEP_POSTING_FAILED` (the sweep's Posting requested, recorded, or refused or not answered in time), `VENUE_ORDER_TRIGGERED`, `VENUE_ORDER_COMPLETED` and `VENUE_ORDER_FAILED` (a Venue Order requested, reported final, or failed, not reported in time, or not requested because the Exchange reached its cap of Venue Orders) and `VENUE_ORDER_POSTING_TRIGGERED`, `VENUE_ORDER_POSTING_COMPLETED` and `VENUE_ORDER_POSTING_FAILED` (a Venue Order's Posting requested, recorded, or refused or not answered in time) all map to `EXCHANGING`. `PAYOUT_TRIGGERED` (the payout's withdrawal requested) and `PAYOUT_FAILED` (the withdrawal failed, was not reported in time, or could not be requested because the payout amount was not positive; an operator is waited for) map to `SENDING`. `PAYOUT_COMPLETED` (the withdrawal confirmed) and `PAYOUT_POSTING_TRIGGERED`, `PAYOUT_POSTING_COMPLETED` and `PAYOUT_POSTING_FAILED` (the payout's Posting requested, recorded, or refused or not answered in time) map to `FINISHED`. `REFUND_TRIGGERED` (the refund of a deposit that cannot be exchanged requested), `REFUND_FAILED` (the refund failed, was not reported in time, or could not be requested because the network fee could not be read; an operator is waited for) and `REFUND_UNAVAILABLE` (the deposit is no larger than the network fee for returning it, so nothing is refunded) map to `FAILED`. `REFUND_ADDRESS_MISSING` (a refund is due and no Refund Address is on file; the Guest is asked for one) maps to `REFUND_PENDING`. `REFUND_COMPLETED` (the refund confirmed) and `REFUND_POSTING_TRIGGERED`, `REFUND_POSTING_COMPLETED` and `REFUND_POSTING_FAILED` (the refund's Posting requested, recorded, or refused or not answered in time) map to `REFUNDED`. `DEPOSIT_HELD` (screening held the deposit for an operator's review) maps to `VERIFYING`. `EXPIRED` (no deposit arrived by the deadline) maps to `EXPIRED`. The Status SHALL be one of `WAITING`, `CONFIRMING`, `EXCHANGING`, `SENDING`, `FINISHED`, `AWAITING_APPROVAL`, `VERIFYING`, `FAILED`, `REFUND_PENDING`, `REFUNDED` and `EXPIRED`. Only the Status SHALL leave exchange-service's guest routes.

#### Scenario: Stage-to-Status test
- **WHEN** the Stage-to-Status test runs over every Stage
- **THEN** each Stage maps to exactly one Status, `AWAITING_DEPOSIT` maps to `WAITING`, `DEPOSIT_CONFIRMING`, `DEPOSIT_CONFIRMED`, the three `DEPOSIT_POSTING_*` Stages, `DEPOSIT_SCREENING_TRIGGERED`, `DEPOSIT_SCREENING_COMPLETED` and `DEPOSIT_SCREENING_FAILED` map to `CONFIRMING`, the three `SWEEP_*` Stages other than the sweep Posting's, the three `VENUE_CREDIT_*` Stages, the three `SWEEP_POSTING_*` Stages, the three `VENUE_ORDER_*` Stages other than the Venue Order Posting's and the three `VENUE_ORDER_POSTING_*` Stages map to `EXCHANGING`, `PAYOUT_TRIGGERED` and `PAYOUT_FAILED` map to `SENDING`, `PAYOUT_COMPLETED` and the three `PAYOUT_POSTING_*` Stages map to `FINISHED`, `REFUND_TRIGGERED`, `REFUND_FAILED` and `REFUND_UNAVAILABLE` map to `FAILED`, `REFUND_ADDRESS_MISSING` maps to `REFUND_PENDING`, `REFUND_COMPLETED` and the three `REFUND_POSTING_*` Stages map to `REFUNDED`, `DEPOSIT_HELD` maps to `VERIFYING`, and `EXPIRED` maps to `EXPIRED`

### Requirement: The Exchange record allows only listed Stage changes
The Exchange aggregate SHALL hold its Stage changes in one state machine table and SHALL refuse any Stage change the table does not list, with a retryable exception. The record SHALL keep every Stage it has had, with the time from the injected clock. The table lists `AWAITING_DEPOSIT` to `DEPOSIT_CONFIRMING`, `DEPOSIT_CONFIRMING` to `DEPOSIT_CONFIRMED` and to `AWAITING_DEPOSIT`, `DEPOSIT_CONFIRMED` to `DEPOSIT_POSTING_TRIGGERED`, `DEPOSIT_POSTING_TRIGGERED` to `DEPOSIT_POSTING_COMPLETED` and to `DEPOSIT_POSTING_FAILED`, `DEPOSIT_POSTING_FAILED` to `DEPOSIT_POSTING_COMPLETED`, `DEPOSIT_POSTING_COMPLETED` to `DEPOSIT_SCREENING_TRIGGERED`, `DEPOSIT_SCREENING_TRIGGERED` to `DEPOSIT_SCREENING_COMPLETED` and to `DEPOSIT_SCREENING_FAILED`, `DEPOSIT_SCREENING_FAILED` to `DEPOSIT_SCREENING_COMPLETED`, `DEPOSIT_SCREENING_COMPLETED` to `DEPOSIT_HELD`, to `SWEEP_TRIGGERED`, to `SWEEP_FAILED`, to `REFUND_TRIGGERED`, to `REFUND_FAILED`, to `REFUND_UNAVAILABLE` and to `REFUND_ADDRESS_MISSING`, `REFUND_ADDRESS_MISSING` to `REFUND_TRIGGERED`, to `REFUND_FAILED` and to `REFUND_UNAVAILABLE`, `SWEEP_TRIGGERED` to `SWEEP_COMPLETED` and to `SWEEP_FAILED`, `SWEEP_FAILED` to `SWEEP_COMPLETED`, `SWEEP_COMPLETED` to `VENUE_CREDIT_TRIGGERED`, `VENUE_CREDIT_TRIGGERED` to `VENUE_CREDIT_COMPLETED` and to `VENUE_CREDIT_FAILED`, `VENUE_CREDIT_FAILED` to `VENUE_CREDIT_COMPLETED`, `VENUE_CREDIT_COMPLETED` to `SWEEP_POSTING_TRIGGERED`, `SWEEP_POSTING_TRIGGERED` to `SWEEP_POSTING_COMPLETED` and to `SWEEP_POSTING_FAILED`, `SWEEP_POSTING_FAILED` to `SWEEP_POSTING_COMPLETED`, `SWEEP_POSTING_COMPLETED` to `VENUE_ORDER_TRIGGERED`, `VENUE_ORDER_TRIGGERED` to `VENUE_ORDER_COMPLETED` and to `VENUE_ORDER_FAILED`, `VENUE_ORDER_FAILED` to `VENUE_ORDER_COMPLETED`, `VENUE_ORDER_COMPLETED` to `VENUE_ORDER_POSTING_TRIGGERED`, to `VENUE_ORDER_TRIGGERED`, to `VENUE_ORDER_FAILED`, to `PAYOUT_TRIGGERED` and to `PAYOUT_FAILED`, `VENUE_ORDER_POSTING_TRIGGERED` to `VENUE_ORDER_POSTING_COMPLETED` and to `VENUE_ORDER_POSTING_FAILED`, `VENUE_ORDER_POSTING_FAILED` to `VENUE_ORDER_POSTING_COMPLETED`, `VENUE_ORDER_POSTING_COMPLETED` to `VENUE_ORDER_TRIGGERED`, to `VENUE_ORDER_FAILED`, to `PAYOUT_TRIGGERED` and to `PAYOUT_FAILED`, `PAYOUT_TRIGGERED` to `PAYOUT_COMPLETED` and to `PAYOUT_FAILED`, `PAYOUT_FAILED` to `PAYOUT_COMPLETED`, `PAYOUT_COMPLETED` to `PAYOUT_POSTING_TRIGGERED`, `PAYOUT_POSTING_TRIGGERED` to `PAYOUT_POSTING_COMPLETED` and to `PAYOUT_POSTING_FAILED`, `PAYOUT_POSTING_FAILED` to `PAYOUT_POSTING_COMPLETED`, `REFUND_TRIGGERED` to `REFUND_COMPLETED` and to `REFUND_FAILED`, `REFUND_FAILED` to `REFUND_COMPLETED`, `REFUND_COMPLETED` to `REFUND_POSTING_TRIGGERED`, `REFUND_POSTING_TRIGGERED` to `REFUND_POSTING_COMPLETED` and to `REFUND_POSTING_FAILED`, `REFUND_POSTING_FAILED` to `REFUND_POSTING_COMPLETED`, `AWAITING_DEPOSIT` to `EXPIRED` and `EXPIRED` to `DEPOSIT_CONFIRMING`. A listed change that moves the Status publishes it.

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
- **WHEN** an Exchange's screened deposit is outside the pair's limits, its refund is confirmed and the refund's Posting is recorded
- **THEN** its Stage history after `DEPOSIT_SCREENING_COMPLETED` is `REFUND_TRIGGERED`, `REFUND_COMPLETED`, `REFUND_POSTING_TRIGGERED` and `REFUND_POSTING_COMPLETED`, in that order, and two Status changes, to Failed and to Refunded, were published after the one to Confirming

#### Scenario: Stage history after a Refund Address is given
- **WHEN** an Exchange in `REFUND_ADDRESS_MISSING` is given a Refund Address and its refund is requested
- **THEN** its Stage history ends with `DEPOSIT_SCREENING_COMPLETED`, `REFUND_ADDRESS_MISSING` and `REFUND_TRIGGERED`, in that order, and Status changes to Refund Pending and then to Failed were published
