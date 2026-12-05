## MODIFIED Requirements

### Requirement: A recipient the vendor will not deliver to is recorded, not retried
When the vendor refuses a send because of its recipient (an inactive or suppressed address), exchange-service SHALL record the notice as undeliverable, log it at WARN with the Exchange ID and notice kind only, and not retry or dead-letter it. A refusal that does not name the recipient as the fault, such as Postmark's code 300, SHALL be a refusal of ours, dead-lettered rather than recorded.

#### Scenario: Inactive recipient
- **WHEN** the vendor answers 422 with its inactive-recipient error code
- **THEN** the notice is recorded as undeliverable, the record is not retried, and a redelivery sends nothing

#### Scenario: A refusal that does not name the recipient
- **WHEN** the vendor answers 422 with `ErrorCode` 300
- **THEN** the send fails as a refusal of our configuration, logged at ERROR, and no notice is recorded
