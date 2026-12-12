# exchange-creation Specification

## Purpose

Lets a Guest, with no account, create an Exchange and read it back by its Exchange ID, through exchange-service's public routes: the Deposit Address to send to, the amount to send, the Estimate and the deadline, made safe to retry.

## Requirements

### Requirement: Creating an Exchange
exchange-service SHALL answer `POST /v1/guest/exchanges`, a public route with no credential (ADR-0012), by creating an Exchange. The request SHALL carry the send Asset, the receive Asset, the side the amount was entered on, the amount as a decimal string, a Recipient Address, an optional Refund Address, an optional email and the action secret the browser made. The answer SHALL be 201 with the Exchange ID, the Status `WAITING`, the pair and side, the amount to send, the Estimate (the amount the Guest will probably receive), the Deposit Address and the deadline for the deposit. The deadline SHALL be the creation time plus the configured deposit window (`application.exchange.deposit-window`, 24 hours by default), from the service's clock. The Exchange SHALL record the channel `web`.

#### Scenario: Exchange created
- **WHEN** a Guest creates an Exchange of 0.5 BTC sent for ETH with a valid Recipient Address, a new idempotency key and an action secret, with the guest-estimate spec's worked quote and Margin, custody-service judges the address valid and assigns the Deposit Address `bc1q-deposit`, and compliance-service decides proceed
- **THEN** the answer is 201 with a new Exchange ID, Status `WAITING`, BTC to ETH on the send side, an amount to send of 0.5 BTC, an Estimate of 9.93905 ETH, the Deposit Address `bc1q-deposit` and a deadline 24 hours after the creation time

#### Scenario: Amount entered on the receive side
- **WHEN** a Guest creates an Exchange to receive 10 ETH for BTC with the same quote and Margin
- **THEN** the amount to send is 0.50306588 BTC and the Estimate is 10 ETH

#### Scenario: Channel recorded
- **WHEN** an Exchange is created through the public route
- **THEN** the Exchange record holds the channel `web`

#### Scenario: Optional fields left out
- **WHEN** a Guest creates an Exchange with no Refund Address and no email
- **THEN** the Exchange is created and no Refund Address is validated

### Requirement: Creation checks the request before it takes a Deposit Address
Before it asks custody-service for a Deposit Address, creation SHALL make a fresh Estimate within the pair's minimum and maximum. It SHALL then have custody-service validate the Recipient Address for the receive Asset and any Refund Address for the send Asset. Finally, it SHALL have compliance-service screen any Refund Address on the send Asset, under the reference `<exchangeId>:REFUND_ADDRESS:CREATION`, and the Recipient Address on the receive Asset, under the reference `<exchangeId>:RECIPIENT_ADDRESS`, so that a replayed creation repeats both references. A refusal at any of these steps SHALL fail creation with its own error code. No Deposit Address SHALL be asked for, and no Exchange SHALL be left behind.

#### Scenario: Invalid Recipient Address
- **WHEN** custody-service judges the Recipient Address not valid for the receive Asset
- **THEN** the answer is 400 with `CSW-EXC-0015` and a message that names the Asset and says whether the format or the network check failed. No screening is made, no Deposit Address is asked for and no Exchange exists

#### Scenario: Invalid Refund Address
- **WHEN** custody-service judges the Refund Address not valid for the send Asset
- **THEN** the answer is 400 with `CSW-EXC-0016`, no Deposit Address is asked for and no Exchange exists

#### Scenario: Refund Address refused by screening
- **WHEN** compliance-service answers refuse, or hold, for the Refund Address
- **THEN** the answer is 400 with `CSW-EXC-0048`, the Recipient Address is not screened, no Deposit Address is asked for and no Exchange exists

#### Scenario: No Refund Address given
- **WHEN** a Guest creates an Exchange with no Refund Address
- **THEN** only the Recipient Address is screened

#### Scenario: Recipient Address refused by screening
- **WHEN** compliance-service answers refuse, or hold, for the Recipient Address
- **THEN** the answer is 400 with `CSW-EXC-0017`, no Deposit Address is asked for and no Exchange exists

#### Scenario: Pair unavailable
- **WHEN** a Guest creates an Exchange with the same Asset on both sides, an unknown Asset, an amount outside the pair's limits or with too many decimals, or while the Venue is unavailable
- **THEN** the answer is the guest-estimate spec's error for that case (`CSW-EXC-0007`, `CSW-EXC-0006`, `CSW-EXC-0010`, `CSW-EXC-0011`, `CSW-EXC-0009` or 503 `CSW-EXC-0012`), and no address is validated or screened and no Exchange exists

#### Scenario: Malformed request
- **WHEN** a request leaves out the Recipient Address, the amount, the side or the action secret, or carries an action secret that is not 43 to 128 base64url characters, an email that is not one plain address (an unquoted local part of at most 64 characters, `@`, and a domain with a dot and a top-level label of at least two letters), or an address longer than 128 characters
- **THEN** the answer is 400 with `CSW-EXC-0001`, and no other service is called

#### Scenario: Email without a dotted domain
- **WHEN** a request carries the email `guest@gmail` or `"guest"@example.com`
- **THEN** the answer is 400 with `CSW-EXC-0001` naming `email` as "must be a well-formed email address", and no other service is called

### Requirement: Other services unavailable at creation
When custody-service or compliance-service cannot be reached, times out, answers 5xx, or reports its own vendor unavailable, creation SHALL answer 503 with `CSW-EXC-0020`. The body SHALL name no service and carry no downstream text (ADR-0019, #80). When custody-service refuses the Deposit Address assignment with 409 `CSW-CUS-0002` because the send Asset's pool is empty, creation SHALL answer 409 with `CSW-EXC-0029` and the message `No Deposit Address for <Asset> is free right now; try again later`, logged at INFO, and no Exchange SHALL be left behind (#46). When either service answers any other 4xx, creation SHALL answer a sanitised 500 with `CSW-EXC-0500`, logged at ERROR. Creation SHALL answer within the configured creation budget (`application.exchange.creation-timeout`, 15 seconds by default), and with 503 `CSW-EXC-0020` past it. The budget SHALL be below `exchange-service-client`'s read timeout, so a caller gets the 503 and not its own timeout. `exchange-service-client` SHALL turn the 503 `CSW-EXC-0020` into an exception the caller may retry, and SHALL send the caller's client address as `X-Client-IP` with each creation.

#### Scenario: custody-service unreachable
- **WHEN** custody-service resets the connection on the address validation
- **THEN** the answer is 503 with `CSW-EXC-0020` and the message `Service Unavailable`, and no Exchange exists

#### Scenario: compliance-service failing
- **WHEN** compliance-service answers 500 to the screening
- **THEN** the answer is 503 with `CSW-EXC-0020`, and no Deposit Address is asked for

#### Scenario: Deposit Address pool empty
- **WHEN** custody-service answers 409 with `CSW-CUS-0002` to the BTC Deposit Address assignment
- **THEN** the answer is 409 with `CSW-EXC-0029` and the message `No Deposit Address for BTC is free right now; try again later`, and no Exchange exists

#### Scenario: Pool empty, then a retry
- **WHEN** a creation was refused with `CSW-EXC-0029`, the pool then has a free address, and the Guest retries with the same `Idempotency-Key` and payload
- **THEN** the Exchange is created

#### Scenario: Deposit Address refused
- **WHEN** custody-service answers the Deposit Address assignment with a 409 carrying another code, a 409 with no readable body, or 422 `CSW-CUS-0003`
- **THEN** the answer is a sanitised 500 with `CSW-EXC-0500`, and no Exchange exists

#### Scenario: Slow dependency through the client
- **WHEN** a dependency answers creation later than the creation budget
- **THEN** `exchange-service-client`'s caller gets the retryable unavailable exception before its own read timeout

#### Scenario: Client sends the client address
- **WHEN** a caller creates an Exchange through `exchange-service-client` with the client address `198.51.100.4`
- **THEN** the request carries `X-Client-IP: 198.51.100.4` beside its `Idempotency-Key`

### Requirement: Creation is idempotent on the web channel
Creation SHALL require an `Idempotency-Key` header that is a random (version 4) UUID, scoped to the web channel because no owner exists (ADR-0012). The key and a hash of the request's payload SHALL be bound to the Exchange ID before any other service is called. A repeat with the same key and the same payload SHALL answer 200 with the same Exchange ID and the Exchange's current answer, and SHALL create nothing more. A repeat with the same key and a different payload SHALL be refused with 422 and `CSW-EXC-0018`. A missing key, or a key that is not a version 4 UUID, SHALL be refused with 400 and `CSW-EXC-0001` before anything is recorded. Two payloads SHALL count as the same when every field is equal, the amount compared by value.

#### Scenario: Replay returns the same Exchange
- **WHEN** a Guest repeats a successful creation with the same key and payload
- **THEN** the answer is 200 with the same Exchange ID, Deposit Address, amounts and deadline, and no other service is called again

#### Scenario: Same key, different payload
- **WHEN** a Guest repeats a creation with the same key and a different Recipient Address
- **THEN** the answer is 422 with `CSW-EXC-0018`, and the first Exchange is unchanged

#### Scenario: Key that is not a UUID
- **WHEN** a Guest creates an Exchange with the key `not-a-uuid`, or with a time-based (version 1) UUID
- **THEN** the answer is 400 with `CSW-EXC-0001`, and no other service is called

#### Scenario: Missing key
- **WHEN** a Guest creates an Exchange with no `Idempotency-Key` header
- **THEN** the answer is 400 with `CSW-EXC-0001`

#### Scenario: Retry after a failure part-way through creation
- **WHEN** creation fails after custody-service has assigned a Deposit Address, and the Guest retries with the same key and payload
- **THEN** the retry asks custody-service for the Deposit Address under the same Exchange ID, so it gets the same address, and one Exchange is created

#### Scenario: Concurrent duplicates
- **WHEN** two creations with the same key and payload run at the same time
- **THEN** both answer with the same Exchange ID, and one Exchange exists

### Requirement: The Exchange ID is random
The Exchange ID SHALL be a random (version 4) UUID, never time-based, so status pages cannot be guessed (ADR-0012). Internal identifiers SHALL stay time-based.

#### Scenario: Random Exchange ID
- **WHEN** an Exchange is created
- **THEN** its Exchange ID is a version 4 UUID, and its internal id is a time-ordered UUID

### Requirement: The action secret is kept only as a hash
exchange-service SHALL store only a SHA-256 hash of the action secret. No response, whether new, replayed or read, SHALL contain the action secret or its hash. No log line SHALL contain them (ADR-0009, ADR-0012).

#### Scenario: Secret never returned
- **WHEN** an Exchange is created, replayed and read
- **THEN** no answer body contains the action secret or its hash, and the Exchange record holds the hash and not the secret

### Requirement: Reading an Exchange by Exchange ID
exchange-service SHALL answer `GET /v1/guest/exchanges/{exchangeId}`, a public route with no credential, with the Exchange's ID, Status, pair, side, amount to send, Estimate, Deposit Address and deadline, and, once a deposit is recorded, the deposit: its transaction hash, the amount received with its Asset, the confirmations reached and the confirmations needed. Before a deposit is recorded the deposit SHALL be absent. Once the payout is confirmed, the answer SHALL carry the payout: its transaction hash and the amount paid out with its Asset; before, the payout SHALL be absent. Once the Exchange cannot complete and a refund is due (exchange-refund), the answer SHALL carry `failedReason`, `AMOUNT_OUTSIDE_LIMITS` when the amount received was outside the pair's limits, `ESTIMATE_DECLINED` when the Guest declined the new Estimate in Awaiting Approval and `APPROVAL_TIMED_OUT` when they did not answer it in time (exchange-approval), and `refund`: its state, `REFUNDING` while the refund is requested and not confirmed (also while it waits for an operator after a failure, or before the network fee could be read, and once the Guest gave a Refund Address in Refund Pending and before the refund is requested), `REFUNDED` once confirmed, `NOTHING_TO_REFUND` when the deposit is no larger than the network fee for returning it, and `NO_REFUND_ADDRESS` while the Exchange is in Refund Pending and no Refund Address is on file; the amount sent, once the refund transfer is requested; and the refund's transaction hash, once confirmed. Before a refund is due both SHALL be absent. In Awaiting Approval the answer SHALL carry `approval`: the new Estimate, as the amount received and the new receive amount, each with its Asset, the deadline for the Guest's answer, and the answer once given (`APPROVED` or `DECLINED`); the original Estimate is the amount to send and the Estimate already carried. Outside Awaiting Approval `approval` SHALL be absent. The answer SHALL carry `delayed`, true only while the Exchange waits for an operator because a step took longer than it should or could not go on (a refund that failed, timed out or could not be requested); an Exchange in Refund Pending waits for the Guest, not an operator, and answers false, and, in Verifying, `verifyingReason`: `DEPOSIT_SCREENING` when screening held the deposit; outside Verifying `verifyingReason` SHALL be absent. The answer SHALL NOT carry the Stage, the Recipient or Refund Address, the email, the action secret's hash, the vendor's transfer ID or anything of the screening but that reason. Reading SHALL change nothing and call no other service. An unknown Exchange ID SHALL answer 404 with `CSW-EXC-0019`, and a path value that is not a UUID SHALL answer 400 with `CSW-EXC-0001`.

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

#### Scenario: Read in Awaiting Approval
- **WHEN** a Guest reads an Exchange created to send 1 BTC for an Estimate of 60000 USDT whose fresh Estimate for the 1 BTC received is 58700 USDT
- **THEN** the answer is 200 with Status `AWAITING_APPROVAL`, the amount to send 1 BTC and the Estimate 60000 USDT, `approval` with the amount received 1 BTC, the new receive amount 58700 USDT, the deadline and no answer, and `delayed` false

#### Scenario: Read once answered
- **WHEN** a Guest reads an Exchange in Awaiting Approval whose Guest approved and whose sweep is not yet requested
- **THEN** the answer is 200 with Status `AWAITING_APPROVAL` and `approval` answer `APPROVED`

#### Scenario: Read after a decline
- **WHEN** a Guest reads an Exchange whose Guest declined the new Estimate and whose refund is requested
- **THEN** the answer is 200 with Status `REFUND_PENDING`, `failedReason` `ESTIMATE_DECLINED`, `refund` with state `REFUNDING` and the amount sent, no `approval`, and `delayed` false

#### Scenario: Read after no answer
- **WHEN** a Guest reads an Exchange whose answer's deadline passed and whose refund is requested
- **THEN** the answer is 200 with Status `REFUND_PENDING` and `failedReason` `APPROVAL_TIMED_OUT`

#### Scenario: No approval outside Awaiting Approval
- **WHEN** a Guest reads an Exchange in Exchanging
- **THEN** the answer has no `approval`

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

### Requirement: Public routes
The creation and read routes SHALL be under `/v1/guest/**`, and the public-route test SHALL pin them (ADR-0012). The committed OpenAPI document SHALL describe them, and the website's generated client SHALL be regenerated from it. The same test SHALL pin the admitted lists, public `/v1/guest/**`, internal `/internal/v1/**` and ops `/ops/v1/**` (ADR-0017, ADR-0025), and every ops route the controllers map; the OpenAPI document SHALL describe the guest routes only.

#### Scenario: Routes pinned
- **WHEN** the route admission test lists the routes the controllers map
- **THEN** `POST /v1/guest/exchanges`, `GET /v1/guest/exchanges/{exchangeId}` and `POST /v1/guest/exchanges/{exchangeId}/approval` are among the admitted guest routes

#### Scenario: Admitted lists pinned
- **WHEN** the route admission test reads the admitted lists
- **THEN** they are exactly `/v1/guest/**`, `/internal/v1/**` and `/ops/v1/**`, and the mapped routes are the guest routes plus `GET /ops/v1/creation-pauses`, `POST /ops/v1/creation-pauses/pause`, `POST /ops/v1/creation-pauses/resume` and `GET /ops/v1/operator-actions`

#### Scenario: Ops routes left out of the guest document
- **WHEN** the OpenAPI drift test generates the guest API's document
- **THEN** it describes no path under `/ops/`

### Requirement: An unusable screening answer counts as compliance-service unavailable
When compliance-service answers the Recipient Address screening with a body that cannot be read (any 2xx or 3xx status), or with one that lacks the decision or the Exchange ID, creation SHALL treat compliance-service as unavailable and answer 503 with `CSW-EXC-0020` (ADR-0019, #115). A decision about another Exchange ID SHALL stay a sanitised 500 with `CSW-EXC-0500`, logged at ERROR.

#### Scenario: Screening answer without a decision
- **WHEN** compliance-service answers the screening 200 with the Exchange ID but no decision
- **THEN** creation answers 503 with `CSW-EXC-0020` and the message `Service Unavailable`, and no Deposit Address is asked for

#### Scenario: Screening answer that cannot be read
- **WHEN** compliance-service answers the screening 200, or a 3xx, with a body that is not JSON
- **THEN** creation answers 503 with `CSW-EXC-0020`

#### Scenario: Decision about another Exchange
- **WHEN** compliance-service answers the screening with a decision about another Exchange ID
- **THEN** creation answers a sanitised 500 with `CSW-EXC-0500` logged at ERROR, and no Deposit Address is asked for

### Requirement: The screening is retried while compliance-service is unavailable
The Recipient Address screening SHALL be tried up to three times, with the standard's read back-off, while compliance-service is unavailable (no answer, a 5xx, or an answer that cannot be used), before creation answers 503. A 4xx or a decision about another Exchange SHALL be tried once. Repeating is safe: compliance-service answers a repeated screening of an Exchange ID, Asset and address with the decision it recorded.

#### Scenario: Unavailable on every try
- **WHEN** compliance-service answers every screening 500, or 200 without a decision
- **THEN** the screening is tried three times in all, and creation answers 503 with `CSW-EXC-0020`

#### Scenario: compliance-service recovers within the retries
- **WHEN** compliance-service answers the screening 503 once and then decides proceed
- **THEN** the screening is tried twice and creation goes on with the decision proceed

#### Scenario: Refusals are not repeated
- **WHEN** compliance-service answers the screening 400, or with a decision about another Exchange
- **THEN** the screening is tried once
