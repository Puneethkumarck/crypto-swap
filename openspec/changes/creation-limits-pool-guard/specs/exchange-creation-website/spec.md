## MODIFIED Requirements

### Requirement: Refusals are shown inline with the entries kept
When exchange-service refuses the creation, the website SHALL return to the form with every entry kept, and show the refusal inline beside the field it concerns. An invalid Recipient Address (`CSW-EXC-0015`) or Refund Address (`CSW-EXC-0016`) SHALL show exchange-service's message beside that field, with the common causes explained. Refusals not tied to one field SHALL be shown beside the Review button. A creation refused because the pair is paused (`CSW-EXC-0021`), for too many recent attempts from the Guest's connection (`CSW-EXC-0027`), for too many of its Exchanges waiting for a deposit (`CSW-EXC-0028`), or because no Deposit Address is free (`CSW-EXC-0029`) SHALL each show its own message there, saying why and what the Guest can do, and stating no figure that is configuration.

#### Scenario: Invalid Recipient Address
- **WHEN** exchange-service answers 400 `CSW-EXC-0015` with the message "The Recipient Address is not a valid ETH address: it does not have the format of an address on the Ethereum network"
- **THEN** the form shows that message beside the Recipient Address field. It explains the common causes: an address for another coin or network, a character missing, changed or added when copying, and an address cut short. The field still holds what the Guest gave

#### Scenario: Invalid Refund Address
- **WHEN** exchange-service answers 400 `CSW-EXC-0016`
- **THEN** the form shows exchange-service's message and the common causes beside the Refund Address field

#### Scenario: Recipient Address refused by screening
- **WHEN** exchange-service answers 400 `CSW-EXC-0017`
- **THEN** the form says beside the Recipient Address field that this address cannot receive an Exchange and to use another one or contact support

#### Scenario: Amount refused at creation
- **WHEN** exchange-service answers `CSW-EXC-0010` or `CSW-EXC-0011` because the amount fell outside the limits since the Estimate
- **THEN** the form shows exchange-service's message beside the amount and keeps every entry

#### Scenario: Field refused as malformed
- **WHEN** exchange-service answers 400 `CSW-EXC-0001` with an error for `email`
- **THEN** the form says beside the email field that it is not accepted, and keeps it

#### Scenario: Creation paused
- **WHEN** exchange-service answers 409 `CSW-EXC-0021`
- **THEN** the form says beside the Review button that new Exchanges of this pair are paused for now and to try again later, and keeps every entry

#### Scenario: Too many recent attempts
- **WHEN** exchange-service answers 409 `CSW-EXC-0027`
- **THEN** the form says beside the Review button that too many Exchanges were started from this connection recently and to try again later, and keeps every entry

#### Scenario: Too many Exchanges waiting for a deposit
- **WHEN** exchange-service answers 409 `CSW-EXC-0028`
- **THEN** the form says beside the Review button that too many Exchanges started from this connection are waiting for a deposit, and to send the deposit for one of them or wait for them to expire before starting another, and keeps every entry

#### Scenario: No Deposit Address free
- **WHEN** exchange-service answers 409 `CSW-EXC-0029`
- **THEN** the form says beside the Review button that new Exchanges sending this coin cannot be taken right now and to try again later, and keeps every entry

#### Scenario: Other refusal
- **WHEN** exchange-service refuses the creation with any other 4xx answer
- **THEN** the form says beside the Review button that the Exchange could not be created and keeps every entry
