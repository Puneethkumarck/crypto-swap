# action-link-reissue Specification

## Purpose

TBD - created by archiving change operator-reissues-action-link. Update Purpose after archive.

## Requirements

### Requirement: An operator emails a Guest a new action link
`POST /ops/v1/exchanges/{exchangeId}/action-link` with an operator's key, an `Idempotency-Key`, an `email` and a `reason` SHALL make a new action token for the Exchange with purpose `OPERATOR_REISSUE`, store its hash, and email the address a link `{website-url}/exchanges/{exchangeId}#secret={token}`. It SHALL answer 200 with the Exchange ID and the outcome `SENT`.

#### Scenario: Link sent to an Exchange waiting for a Refund Address
- **WHEN** an operator reissues the link of an Exchange in Refund Pending with no Refund Address, to `guest@example.com`
- **THEN** the answer is 200 with outcome `SENT`, one token with purpose `OPERATOR_REISSUE` is on file for the Exchange, and Postmark gets one email to that address whose link carries a token matching that hash

#### Scenario: The Exchange already has an email
- **WHEN** an operator reissues the link of an Exchange created with an email, to another address
- **THEN** the email goes to the address the operator entered, and the Exchange's email is unchanged

### Requirement: The operator never sees the token
The answer SHALL carry no token, token hash or link. No log line, event, error body or operator action SHALL carry the token, its hash or the email address.

#### Scenario: Answer
- **WHEN** an operator reissues a link
- **THEN** the answer holds only the Exchange ID and the outcome

### Requirement: The link lets the Guest act
A reissued token SHALL stand in for the action secret as a notice's does: with it the Guest SHALL approve or decline an open approval, or give a Refund Address while one is wanted. Reissuing SHALL revoke no earlier token and not the action secret.

#### Scenario: Refund Address given with a reissued token
- **WHEN** a Guest gives a Refund Address with the token from a reissued email
- **THEN** the answer is 200 and the refund is requested

#### Scenario: Approval answered with a reissued token
- **WHEN** a Guest approves or declines with the token from a reissued email while the approval is open
- **THEN** the answer is 200

#### Scenario: Earlier credentials still work
- **WHEN** a Guest answers with the action secret their browser made, after a reissue
- **THEN** the answer is 200

### Requirement: A link is reissued only while the Exchange waits for the Guest
The reissue SHALL be refused with 409 and error code `CSW-EXC-0034`, making no token and sending nothing, unless the Exchange's approval is open or it is in Refund Pending with no Refund Address. An unknown Exchange SHALL answer 404 `CSW-EXC-0019`.

#### Scenario: Exchange that waits for nothing
- **WHEN** an operator reissues the link of an Exchange that is Waiting, Finished, or in Refund Pending with a Refund Address on file
- **THEN** the answer is 409 `CSW-EXC-0034`, no token is made, no email is sent and no operator action is recorded

### Requirement: The email says why it came and what to do
The email SHALL be plain text. It SHALL say that support sent it at the Guest's request and to ignore it if they did not ask, give the Exchange ID, say what the Exchange waits for (the new receive amount and the deadline for an approval, or that a Refund Address is needed), carry the link and say to keep it private. It SHALL say that the address was used only to send this link, and state no configured figure.

#### Scenario: Email for a Refund Address
- **WHEN** a link is reissued for an Exchange waiting for a Refund Address
- **THEN** the email's subject and text say a Refund Address is needed, and name the Exchange ID and the link

### Requirement: The order, the action and the outcome are recorded
The order (key, address, reason) and the operator action SHALL commit together before any token is made or email sent (ADR-0026). The token's hash SHALL commit before the email is sent. The outcome (`SENT` with the vendor's message ID, or `UNDELIVERABLE`) SHALL be recorded once the vendor answers. The address SHALL not become the Exchange's email.

#### Scenario: Action cannot be recorded
- **WHEN** the operator action cannot be written
- **THEN** the answer is 500, no order is kept, no token is made and no email is sent

#### Scenario: Recipient refused
- **WHEN** Postmark refuses the address as inactive
- **THEN** the answer is 200 with outcome `UNDELIVERABLE`, and the outcome is recorded

### Requirement: Postmark's failures answer as the operator can act on them
Postmark unavailable SHALL answer 503 with error code `CSW-EXC-0035` and leave the order with no outcome. A refusal of our configuration SHALL answer 500. Neither SHALL name the address.

#### Scenario: Postmark unavailable
- **WHEN** Postmark answers 503
- **THEN** the answer is 503 `CSW-EXC-0035`, the order has no outcome and its token stays on file

### Requirement: A reissue is sent once per key
The same `Idempotency-Key`, address and reason for the same Exchange SHALL, once an outcome is recorded, answer that outcome and send nothing. With no outcome recorded, it SHALL make a new token and send again, recording no second action. The same key with another address or reason SHALL be refused with 422 `CSW-EXC-0018`.

#### Scenario: Sent again after it was sent
- **WHEN** a reissue answered `SENT` is posted again with the same key, address and reason
- **THEN** the answer is 200 `SENT`, one email went out and one action is recorded

#### Scenario: Sent again after Postmark was unavailable
- **WHEN** a reissue answered 503 is posted again with the same key once Postmark answers
- **THEN** the answer is 200 `SENT`, two tokens are on file and one action is recorded

#### Scenario: Key reused
- **WHEN** a key is posted again with another address or reason
- **THEN** the answer is 422 `CSW-EXC-0018` and nothing is sent

### Requirement: Business tests play a reissued link end to end
A business test SHALL drive an Exchange with no email to Refund Pending with no Refund Address, reissue its link through the Ops Console, read the token from the email the Postmark stub received, and give a Refund Address with it.

#### Scenario: Refund from a reissued link
- **WHEN** the business test gives a Refund Address with the reissued token
- **THEN** the refund transfer is requested to that address

### Requirement: The request is checked before anything is written
The `email` SHALL be one plain address by the rule creation uses, at most 254 characters. The `reason` SHALL be 1 to 255 characters, not blank and well-formed Unicode. The `Idempotency-Key` SHALL be the operator's (3 to 36 visible ASCII characters). Anything else SHALL be refused with 400 `CSW-EXC-0001` (the invalid-request code) before any read, writing nothing and sending nothing; a request without an operator's key SHALL be refused with 401.

#### Scenario: Invalid request
- **WHEN** an operator reissues a link with no `Idempotency-Key`, a key of 2 or 37 characters, a path ID that is not a UUID, an email that is missing or not one plain address (such as `guest@gmail`), or a reason that is missing, blank, longer than 255 characters or not well-formed Unicode
- **THEN** the answer is 400, no token is made, no email is sent and no action is recorded
