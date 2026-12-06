# Spec Delta

## MODIFIED Requirements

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
