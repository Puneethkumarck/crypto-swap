# exchange-creation-website Specification

## Purpose

The Guest's path on the website from the exchange form to a created Exchange: the addresses and email they give, the review, creation with a browser-made action secret and idempotency key, the private link to save, and the deposit instructions.

## Requirements

### Requirement: The form takes the Guest's addresses and email
Below the amounts, the exchange form SHALL have a Recipient Address field, an optional Refund Address field and an optional email field, and a Review button. The email field SHALL say that the email is used only for notices about this Exchange. Spaces and line breaks around a pasted address SHALL be removed.

#### Scenario: Fields shown
- **WHEN** the exchange form has loaded
- **THEN** it shows a Recipient Address field, a Refund Address field marked optional, an email field marked optional with the text that the email is used only for notices about this Exchange, and a Review button

#### Scenario: Address pasted with spaces around it
- **WHEN** the Guest pastes ` bc1qrecipient ` followed by a line break into the Recipient Address field
- **THEN** the field holds `bc1qrecipient`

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

### Requirement: The Recipient Address can be scanned from a QR code
The Recipient Address field SHALL offer a scan button that reads a QR code with the device's camera and puts the address it holds into the field. From a payment URI it SHALL take the recipient's address: the part between the scheme and any `?` or `@` (`bitcoin:<address>?amount=…`, `ethereum:<address>@1`). For an ERC-20 transfer URI (`ethereum:<token contract>/transfer?address=<address>`) it SHALL take the `address` parameter, never the token contract.

#### Scenario: Plain address
- **WHEN** the Guest scans a QR code holding `bc1qrecipient`
- **THEN** the Recipient Address field holds `bc1qrecipient` and the camera stops

#### Scenario: Payment URI
- **WHEN** the Guest scans `bitcoin:bc1qrecipient?amount=0.5`, `BITCOIN:bc1qrecipient` or `ethereum:0xRecipient@1?value=1e18`
- **THEN** the Recipient Address field holds the address alone: `bc1qrecipient` or `0xRecipient`

#### Scenario: ERC-20 transfer URI
- **WHEN** the Guest scans `ethereum:0xTokenContract@1/transfer?address=0xRecipient&uint256=1000000`
- **THEN** the Recipient Address field holds `0xRecipient`, not the token contract

#### Scenario: Code holds no address
- **WHEN** the Recipient Address field holds `bc1qtyped` and the Guest scans `ethereum:0xTokenContract/transfer?uint256=1000000` or `bitcoin:?amount=0.5`
- **THEN** the field still holds `bc1qtyped`, the camera stops, and the form says beside the field that the QR code holds no address and to paste the address instead

#### Scenario: Camera not available
- **WHEN** the browser has no camera or the Guest refuses access to it
- **THEN** the form says beside the Recipient Address field that the camera cannot be used and to paste the address instead, and the field can still be typed in

### Requirement: The review screen shows the Exchange before it is created
The review screen SHALL show the pair with each Asset's network, the amount to send, the Estimate with the notice that it is not a guarantee, the Recipient Address, the Refund Address (or that none was given), and the email (or that none was given). It SHALL link to the Terms of Service, Privacy Policy and AML/KYC policy. It SHALL show no Deposit Address, and SHALL create the Exchange only when the Guest confirms. Going back SHALL return to the form with every entry kept.

#### Scenario: Review shown
- **WHEN** the Guest has entered 0.5 BTC to send for ETH with an Estimate of 9.93905 ETH, the Recipient Address `0xRecipient` and no Refund Address or email, and presses Review
- **THEN** the review screen shows "BTC on Bitcoin", "ETH on Ethereum", 0.5 BTC to send, about 9.93905 ETH to receive with the not-a-guarantee notice, `0xRecipient`, that no Refund Address and no email were given, and links to `/terms`, `/privacy` and `/aml-kyc`. No Deposit Address is shown, and exchange-service has not been asked to create an Exchange

#### Scenario: Back to the form
- **WHEN** the Guest goes back from the review screen
- **THEN** the form shows the pair, the amount, the addresses and the email as they were

### Requirement: The browser makes the action secret and the idempotency key
When the Guest confirms, the browser SHALL make an action secret of 32 random bytes in base64url (43 characters) and a random version 4 UUID as the `Idempotency-Key`, and send both with the creation. The secret SHALL be made only in the browser, in response to the Guest's action, and sent only in the creation request to exchange-service.

#### Scenario: Creation request
- **WHEN** the Guest confirms on the review screen
- **THEN** exchange-service receives one `POST /v1/guest/exchanges` with an `Idempotency-Key` that is a version 4 UUID, and a body holding the pair, the side, the amount as typed, the Recipient Address, the Refund Address and email only if given, and an action secret of 43 base64url characters

#### Scenario: Secret never rendered by the server
- **WHEN** the home page is rendered on the server
- **THEN** its markup holds no action secret, and no secret is made until the Guest confirms

### Requirement: A retried creation makes one Exchange
While a creation is on its way, confirming again SHALL send nothing. When a creation gets no answer, or exchange-service answers that it is unavailable (503) or fails (500), the review screen SHALL say the Exchange may not have been created and offer to try again. Retrying SHALL send the same `Idempotency-Key` and action secret. Changing any entry SHALL make a new key and secret for the next creation.

#### Scenario: Double submit
- **WHEN** the Guest presses Create twice before the answer arrives
- **THEN** exchange-service receives one creation request

#### Scenario: Dropped connection, then retry
- **WHEN** the first creation gets no answer and the Guest presses Try again
- **THEN** the second request carries the same `Idempotency-Key` and action secret as the first, and the Guest sees the Exchange exchange-service answers

#### Scenario: Unavailable, then retry
- **WHEN** exchange-service answers 503 `CSW-EXC-0020` and the Guest tries again
- **THEN** the review screen first says the Exchange could not be created right now, and the retry carries the same key and secret

#### Scenario: Replay answer
- **WHEN** exchange-service answers a retry with 200 and the Exchange
- **THEN** the Guest sees that Exchange as after a 201

#### Scenario: Entries changed after a failed attempt
- **WHEN** a creation got no answer, and the Guest goes back, changes the Recipient Address and confirms again
- **THEN** the new request carries a different `Idempotency-Key` and action secret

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

### Requirement: The Guest is given the Exchange ID and a private link to save
After creation the website SHALL show the Exchange ID and a private link of the form `<origin>/exchanges/<Exchange ID>#secret=<action secret>`, with a copy button. The secret SHALL be carried only in the link's fragment, which browsers do not send to the server. The website SHALL prompt the Guest to save the link. It SHALL say that the link is what lets them approve a new Estimate or claim a refund, and that the Exchange ID alone only shows the status.

#### Scenario: Link shown
- **WHEN** exchange-service creates the Exchange `7c9e6679-7425-40de-944b-e07fc1f90ae7` for the Guest's secret
- **THEN** the website shows that Exchange ID and the link `<page origin>/exchanges/7c9e6679-7425-40de-944b-e07fc1f90ae7#secret=<the secret sent>`. It asks the Guest to save the link, and says the link lets them approve a new Estimate or claim a refund and should not be shared

### Requirement: The deposit screen says what to send and where
After creation the website SHALL show, from exchange-service's answer, the amount to send, the coin, the network and the Deposit Address. The amount and the address SHALL each have a copy button, and the Deposit Address SHALL be shown as a QR code. The screen SHALL also show the Estimate and the time left until the deposit deadline, and say that the address is for this Exchange only. It SHALL remind the Guest to check that they are on the official crypto-swap site before sending.

#### Scenario: Deposit instructions
- **WHEN** exchange-service answers an Exchange to send 0.5 BTC to the Deposit Address `bc1qdeposit`
- **THEN** the deposit screen shows 0.5 BTC on the Bitcoin network, `bc1qdeposit` with a copy button, a copy button for the amount, and a QR code holding `bc1qdeposit`. It says the address is for this Exchange only and not to send to it again for another, and reminds the Guest to check they are on the official site

#### Scenario: Amount from the answer
- **WHEN** the Guest reviewed an amount to send of 0.50306588 BTC from an Estimate, and exchange-service's answer gives 0.50306599 BTC
- **THEN** the deposit screen shows 0.50306599 BTC

#### Scenario: Copy
- **WHEN** the Guest presses the copy button beside the Deposit Address
- **THEN** the Deposit Address is written to the clipboard and the button says it was copied

#### Scenario: Time left
- **WHEN** the deposit deadline is 2 hours, 5 minutes and 9 seconds away
- **THEN** the deposit screen shows 2:05:09 left to send, counting down each second

#### Scenario: Deadline passed
- **WHEN** the deposit deadline has passed
- **THEN** the deposit screen says the time to send has passed and not to send coins to this address

### Requirement: The Exchange and its action secret stay in the browser
After creation the website SHALL keep the Exchange's answer and its action secret in the browser's local storage, keyed by Exchange ID, alongside any Exchanges kept before. It SHALL NOT send them to the website's own server. When storage cannot be written, the Exchange SHALL still be shown, with the prompt to save the link.

#### Scenario: Kept after creation
- **WHEN** an Exchange is created
- **THEN** the browser's local storage holds that Exchange's answer and the action secret under its Exchange ID, and any Exchange stored before is still there

#### Scenario: Only exchange-service receives the secret
- **WHEN** an Exchange is created
- **THEN** the only request carrying the action secret is the creation request to exchange-service's `/v1/guest/exchanges`

#### Scenario: Storage unavailable
- **WHEN** the browser refuses to write to local storage
- **THEN** the Exchange ID, the private link and the deposit instructions are still shown

### Requirement: A Refund Address refused by screening is shown beside its field
When exchange-service answers a creation with 400 `CSW-EXC-0048`, the website SHALL return to the form with every entry kept, and show beside the Refund Address field that the address cannot be used, asking for another address or to contact support, as it does for a Recipient Address refused by screening.

#### Scenario: Refund Address refused at creation
- **WHEN** exchange-service answers 400 `CSW-EXC-0048`
- **THEN** the form shows the screening refusal beside the Refund Address field, with every entry kept
