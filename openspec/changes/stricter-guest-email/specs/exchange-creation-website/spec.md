## MODIFIED Requirements

### Requirement: Review needs an Estimate and well-formed entries
The Review button SHALL lead to the review screen only when an Estimate is shown for the entered amount and the entries pass the checks below. Otherwise it SHALL stay on the form and say what is missing inline, beside the field concerned, keeping every entry. Checks: a Recipient Address is given, each address has at most 128 characters, and an email, if given, passes the same check as exchange-service's (exchange-creation).

#### Scenario: No Recipient Address
- **WHEN** the Guest presses Review with an Estimate shown and the Recipient Address empty
- **THEN** the form says beside the Recipient Address field that the address to receive the coins is needed, and no review screen is shown

#### Scenario: No Estimate yet
- **WHEN** the Guest presses Review with no amount entered, or with an amount the form refuses
- **THEN** the form says beside the button that an amount with an Estimate is needed first, and no review screen is shown

#### Scenario: Address too long
- **WHEN** the Guest presses Review with a Refund Address of 129 characters
- **THEN** the form says beside the Refund Address field that an address has at most 128 characters, and keeps what was typed

#### Scenario: Email not an email address
- **WHEN** the Guest presses Review with the email `guest.example.com` or `guest@gmail`
- **THEN** the form says beside the email field that it is not an email address, and keeps what was typed
