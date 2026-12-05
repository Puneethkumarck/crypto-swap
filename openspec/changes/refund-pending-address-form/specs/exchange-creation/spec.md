# Spec Delta

## MODIFIED Requirements

### Requirement: Reading an Exchange by Exchange ID
exchange-service SHALL answer `GET /v1/guest/exchanges/{exchangeId}`, a public route with no credential, with the Exchange's ID, Status, pair, side, amount to send, Estimate, Deposit Address and deadline, and, once a deposit is recorded, the deposit: its transaction hash, the amount received with its Asset, the confirmations reached and the confirmations needed. Before a deposit is recorded the deposit SHALL be absent. Once the payout is confirmed, the answer SHALL carry the payout: its transaction hash and the amount paid out with its Asset; before, the payout SHALL be absent. Once the Exchange cannot complete and a refund is due (exchange-refund), the answer SHALL carry `failedReason`, `AMOUNT_OUTSIDE_LIMITS` when the amount received was outside the pair's limits, and `refund`: its state, `REFUNDING` while the refund is requested and not confirmed (also while it waits for an operator after a failure, or before the network fee could be read, and once the Guest gave a Refund Address in Refund Pending and before the refund is requested), `REFUNDED` once confirmed, `NOTHING_TO_REFUND` when the deposit is no larger than the network fee for returning it, and `NO_REFUND_ADDRESS` while the Exchange is in Refund Pending and no Refund Address is on file; the amount sent, once the refund transfer is requested; and the refund's transaction hash, once confirmed. Before a refund is due both SHALL be absent. The answer SHALL carry `delayed`, true only while the Exchange waits for an operator because a step took longer than it should or could not go on (a refund that failed, timed out or could not be requested); an Exchange in Refund Pending waits for the Guest, not an operator, and answers false, and, in Verifying, `verifyingReason`: `DEPOSIT_SCREENING` when screening held the deposit; outside Verifying `verifyingReason` SHALL be absent. The answer SHALL NOT carry the Stage, the Recipient or Refund Address, the email, the action secret's hash, the vendor's transfer ID or anything of the screening but that reason. Reading SHALL change nothing and call no other service. An unknown Exchange ID SHALL answer 404 with `CSW-EXC-0019`, and a path value that is not a UUID SHALL answer 400 with `CSW-EXC-0001`.

#### Scenario: Read after creation
- **WHEN** a Guest reads the Exchange they created
- **THEN** the answer is 200 with the same fields as the creation answer, Status `WAITING`, no deposit, `delayed` false and no `verifyingReason`

#### Scenario: Read in Confirming
- **WHEN** a Guest reads an Exchange whose 0.5 BTC deposit has 1 of 2 confirmations
- **THEN** the answer is 200 with Status `CONFIRMING` and the deposit's transaction hash, 0.5 BTC received, 1 confirmation reached and 2 needed

#### Scenario: Read in Verifying
- **WHEN** a Guest reads an Exchange whose deposit screening held it
- **THEN** the answer is 200 with Status `VERIFYING`, `verifyingReason` `DEPOSIT_SCREENING`, `delayed` false and the deposit

#### Scenario: Read while waiting for an operator
- **WHEN** a Guest reads an Exchange whose screening result did not arrive in time
- **THEN** the answer is 200 with Status `CONFIRMING` and `delayed` true

#### Scenario: Read in Sending
- **WHEN** a Guest reads an Exchange whose payout is requested and not yet confirmed
- **THEN** the answer is 200 with Status `SENDING`, `delayed` false and no payout

#### Scenario: Read in Finished
- **WHEN** a Guest reads an Exchange whose payout completed with hash `0xabc`, 1490.256125 USDT paid out
- **THEN** the answer is 200 with Status `FINISHED`, `delayed` false and the payout's hash `0xabc` and amount 1490.256125 USDT, beside the Estimate

#### Scenario: Read while a refund is in flight
- **WHEN** a Guest reads an Exchange whose 0.5 BTC deposit was above the pair's maximum and whose refund of 0.4999 BTC is requested
- **THEN** the answer is 200 with Status `FAILED`, `failedReason` `AMOUNT_OUTSIDE_LIMITS`, `refund` with state `REFUNDING`, amount 0.4999 BTC and no hash, `delayed` false and no Refund Address

#### Scenario: Read once refunded
- **WHEN** a Guest reads an Exchange whose refund completed with hash `0xdef`
- **THEN** the answer is 200 with Status `REFUNDED`, `failedReason` `AMOUNT_OUTSIDE_LIMITS` and `refund` with state `REFUNDED`, the amount sent and the hash `0xdef`

#### Scenario: Read with nothing to refund
- **WHEN** a Guest reads an Exchange whose deposit is no larger than the network fee for returning it
- **THEN** the answer is 200 with Status `FAILED`, `failedReason` `AMOUNT_OUTSIDE_LIMITS`, `refund` with state `NOTHING_TO_REFUND` and no amount or hash, and `delayed` false

#### Scenario: Read with no Refund Address
- **WHEN** a Guest reads an Exchange outside the pair's limits that has no Refund Address on file
- **THEN** the answer is 200 with Status `REFUND_PENDING`, `failedReason` `AMOUNT_OUTSIDE_LIMITS`, `refund` with state `NO_REFUND_ADDRESS`, and `delayed` false

#### Scenario: Read once a Refund Address is given
- **WHEN** a Guest reads an Exchange in Refund Pending whose Refund Address was given and whose refund is not yet requested
- **THEN** the answer is 200 with Status `REFUND_PENDING`, `refund` with state `REFUNDING` and no amount or hash, `delayed` false and no Refund Address

#### Scenario: No refund due
- **WHEN** a Guest reads an Exchange in Exchanging
- **THEN** the answer has no `failedReason` and no `refund`

#### Scenario: Unknown Exchange
- **WHEN** a Guest reads a random UUID that names no Exchange
- **THEN** the answer is 404 with `CSW-EXC-0019`

#### Scenario: Not a UUID
- **WHEN** a Guest reads `/v1/guest/exchanges/abc`
- **THEN** the answer is 400 with `CSW-EXC-0001`

#### Scenario: Stage never shown
- **WHEN** an Exchange is read
- **THEN** the answer has no field for the Stage
