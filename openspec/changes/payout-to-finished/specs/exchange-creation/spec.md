## MODIFIED Requirements

### Requirement: Reading an Exchange by Exchange ID
exchange-service SHALL answer `GET /v1/guest/exchanges/{exchangeId}`, a public route with no credential, with the Exchange's ID, Status, pair, side, amount to send, Estimate, Deposit Address and deadline, and, once a deposit is recorded, the deposit: its transaction hash, the amount received with its Asset, the confirmations reached and the confirmations needed. Before a deposit is recorded the deposit SHALL be absent. Once the payout is confirmed, the answer SHALL carry the payout: its transaction hash and the amount paid out with its Asset; before, the payout SHALL be absent. The answer SHALL carry `delayed`, true only while the Exchange waits for an operator because a step took longer than it should, and, in Verifying, `verifyingReason`: `DEPOSIT_SCREENING` when screening held the deposit; outside Verifying `verifyingReason` SHALL be absent. The answer SHALL NOT carry the Stage, the Recipient or Refund Address, the email, the action secret's hash, the vendor's transfer ID or anything of the screening but that reason. Reading SHALL change nothing and call no other service. An unknown Exchange ID SHALL answer 404 with `CSW-EXC-0019`, and a path value that is not a UUID SHALL answer 400 with `CSW-EXC-0001`.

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

#### Scenario: Unknown Exchange
- **WHEN** a Guest reads a random UUID that names no Exchange
- **THEN** the answer is 404 with `CSW-EXC-0019`

#### Scenario: Not a UUID
- **WHEN** a Guest reads `/v1/guest/exchanges/abc`
- **THEN** the answer is 400 with `CSW-EXC-0001`

#### Scenario: Stage never shown
- **WHEN** an Exchange is read
- **THEN** the answer has no field for the Stage
