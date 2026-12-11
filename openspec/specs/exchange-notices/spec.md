# exchange-notices Specification

## Purpose

The Notifier: how exchange-service tells a Guest who gave an email that their Exchange needs an answer or is finished (ADR-0007, ADR-0009), as a consumer of its own Status topic (ADR-0014).

## Requirements

### Requirement: The Status topic is consumed for email notices
exchange-service SHALL consume `exchange-exchange-status-notifications` on a consumer group of its own, apart from every other consumer of the topic. For each Status change, it SHALL decide from the Exchange record whether one of three notices is due: approval needed, Refund Address needed, or finished.

#### Scenario: Awaiting Approval
- **WHEN** a Status change to `AWAITING_APPROVAL` is consumed for an Exchange with an email that waits for the Guest's answer before its deadline
- **THEN** one approval-needed email is sent to the Exchange's email

#### Scenario: Refund Pending with no Refund Address
- **WHEN** a Status change to `REFUND_PENDING` is consumed for an Exchange with an email that waits for a Refund Address (Stage `REFUND_ADDRESS_MISSING`, none on file)
- **THEN** one Refund-Address-needed email is sent

#### Scenario: Finished
- **WHEN** a Status change to `FINISHED` is consumed for an Exchange with an email
- **THEN** one finished email is sent

#### Scenario: Refund Pending with a refund in flight
- **WHEN** a Status change to `REFUND_PENDING` is consumed for an Exchange whose declined deposit is being refunded to the Refund Address on file
- **THEN** no email is sent and no action token is made

#### Scenario: The Exchange no longer waits
- **WHEN** a Status change to `AWAITING_APPROVAL` is consumed after the Guest has answered or the deadline has passed
- **THEN** no email is sent and no action token is made

#### Scenario: Another Status
- **WHEN** a Status change to `CONFIRMING`, `EXCHANGING`, `SENDING`, `VERIFYING`, `EXPIRED`, `FAILED` or `REFUNDED` is consumed
- **THEN** no email is sent

### Requirement: No email is sent for an Exchange without one
An Exchange created with no email SHALL get no notice and no action token. No log line SHALL carry an email address or an action token.

#### Scenario: No email
- **WHEN** a Status change to `AWAITING_APPROVAL`, `REFUND_PENDING` or `FINISHED` is consumed for an Exchange with no email
- **THEN** the email vendor is not called and no action token is stored

### Requirement: A notice that asks for an answer carries its own action token
An approval-needed or Refund-Address-needed notice SHALL carry a new action token for its Exchange, in a link to the status page on the website's configured origin: `{website-url}/exchanges/{exchangeId}#secret={token}`. A finished notice SHALL carry no token, only the status page link `{website-url}/exchanges/{exchangeId}`.

#### Scenario: Link with a token
- **WHEN** an approval-needed notice is sent
- **THEN** its link is the status page with a token in the `#secret=` fragment, and that token's hash is on file for the Exchange

#### Scenario: Finished link
- **WHEN** a finished notice is sent
- **THEN** its link is the status page with no fragment, and no token is made

### Requirement: Each notice says what the Exchange needs without a configured figure
Each notice SHALL be plain text with its own subject, naming the Exchange ID and saying that the email is used only for notices about this Exchange. The approval notice SHALL give the amount received, the new receive amount and the deadline for the answer. The Refund Address notice SHALL say why a refund is due. The finished notice SHALL give the amount received and the payout's transaction hash. No notice SHALL state a figure that is configuration.

#### Scenario: Approval notice
- **WHEN** an approval-needed notice is sent for 0.5 BTC received, a new Estimate of 9.69054875 ETH and a deadline
- **THEN** its text names the Exchange ID, 0.5 BTC, 9.69054875 ETH, the deadline in UTC, and the link

#### Scenario: Finished notice
- **WHEN** a finished notice is sent
- **THEN** its text names the Exchange ID, the amount the Guest received and the payout's transaction hash

### Requirement: Each Exchange gets each notice at most once
Once a notice is sent to an Exchange, or refused by the vendor for its recipient, exchange-service SHALL record it, and SHALL send no second notice of that kind to that Exchange. A redelivered or replayed Status event SHALL send nothing and make no token. A send whose outcome is unknown SHALL be tried again with a new token; the earlier token stays valid.

#### Scenario: Redelivered Status event
- **WHEN** the same Status change to `FINISHED` is consumed twice
- **THEN** one email is sent

#### Scenario: Retried after a failed send
- **WHEN** the vendor cannot be reached for a notice's first attempt and answers the second
- **THEN** one notice is recorded, and both attempts' tokens are on file

### Requirement: The consumer retries a bounded number of times, then dead-letters with an alert
A send that finds the vendor unavailable (no answer, a 5xx, a 429, an unreadable answer) SHALL be retried a bounded number of times, then dead-lettered. An unreadable or invalid record, one naming no Exchange, and a vendor refusal of our own configuration (a 401, a 422 not about the recipient) SHALL be dead-lettered at once and logged at ERROR. Every dead letter SHALL count on `messaging.dlq.messages`.

#### Scenario: Vendor down
- **WHEN** every attempt to send a notice finds the vendor unavailable
- **THEN** the record is tried the binding's bounded number of times and lands on the dead-letter topic, and the counter tagged with that topic increases by one

#### Scenario: Our credential refused
- **WHEN** the vendor answers 401
- **THEN** the record is dead-lettered at once, logged at ERROR, and counted

#### Scenario: Unreadable record
- **WHEN** a record on the Status topic is not the contract's JSON
- **THEN** it is dead-lettered at once and counted

### Requirement: A recipient the vendor will not deliver to is recorded, not retried
When the vendor refuses a send because of its recipient (an inactive or suppressed address), exchange-service SHALL record the notice as undeliverable, log it at WARN with the Exchange ID and notice kind only, and not retry or dead-letter it. A refusal that does not name the recipient as the fault, such as Postmark's code 300, SHALL be a refusal of ours, dead-lettered rather than recorded.

#### Scenario: Inactive recipient
- **WHEN** the vendor answers 422 with its inactive-recipient error code
- **THEN** the notice is recorded as undeliverable, the record is not retried, and a redelivery sends nothing

#### Scenario: A refusal that does not name the recipient
- **WHEN** the vendor answers 422 with `ErrorCode` 300
- **THEN** the send fails as a refusal of our configuration, logged at ERROR, and no notice is recorded

### Requirement: The email vendor is an outbound adapter, stubbed in tests
Email SHALL be sent through a domain port whose adapter calls the vendor's HTTP API with the sender, the recipient, the subject and the text, with open and link tracking off, so the link in an email is never rewritten through the vendor. The vendor's URL, server token, sender address and the website's URL SHALL be configuration with no default for the token, the sender or the website URL. Tests SHALL stub the vendor with WireMock.

#### Scenario: Request sent to the vendor
- **WHEN** a notice is sent
- **THEN** the vendor receives one POST with the server token header, the configured sender, the Exchange's email as the recipient, the subject, the text body, open tracking off and link tracking `None`

#### Scenario: Missing configuration
- **WHEN** exchange-service starts without the server token, the sender address or the website URL
- **THEN** it does not start and says which property is missing

### Requirement: Business tests play the notices end to end
Business tests SHALL create an Exchange with an email, play the other services' results until the Exchange awaits approval, awaits a Refund Address or finishes, and assert the email the vendor stub received. Where the notice carries a token, they SHALL also act with the token from that email.

#### Scenario: Approval from the email
- **WHEN** a business test drives an Exchange to Awaiting Approval, reads the token from the approval email the stub received, and approves with it through `exchange-service-client`
- **THEN** the answer is 200 and the sweep is requested

#### Scenario: Refund Address from the email
- **WHEN** a business test drives an Exchange with no Refund Address to Refund Pending, reads the token from the email, and gives a Refund Address with it
- **THEN** the answer is 200 and the refund is requested

### Requirement: A notice with a token says its link works for a limited time
An approval-needed or Refund-Address-needed notice SHALL say that its link works for a limited time, without naming the lifetime, and that after that the private link the Guest saved when creating the Exchange still works.

#### Scenario: Token link's limited time
- **WHEN** an approval-needed or Refund-Address-needed notice is sent
- **THEN** its text says the link works for a limited time, names no lifetime, and points to the saved private link for after that

### Requirement: Notices are decided from the Exchange's own Status
The Notifier SHALL decide whether a notice is due from the Exchange's own Status, its Stage's Status, so that a Status record that reads Verifying for an open extra deposit still sends the approval, Refund Address and Finished notices the Exchange's own progress calls for, each at most once.

#### Scenario: Payout under the overlay
- **WHEN** an Exchange with an email and an open extra deposit record completes its payout, and its Status record reads Verifying
- **THEN** one Finished email is sent, and none again when the last record closes and a Finished record is published
