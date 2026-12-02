# exchange-status-page Specification

## Purpose

The Guest's status page for one Exchange, reached by its Exchange ID: it shows the Exchange's Status and what the Guest should do next, keeps itself current, and tells the Guest when the Exchange cannot be shown.

## Requirements

### Requirement: The status page is reached by Exchange ID
The website SHALL serve an Exchange's status page at `/exchanges/{exchangeId}`. The page SHALL read the Exchange from exchange-service's public route `GET /v1/guest/exchanges/{exchangeId}` only through the generated client, and only from the browser: rendering the page on the server SHALL call no service.

#### Scenario: Page asks for the Exchange in its URL
- **WHEN** a Guest opens `/exchanges/0b8f6c1e-2d4a-4f3b-9c7e-5a1d2e3f4a5b`
- **THEN** the page asks exchange-service for the Exchange `0b8f6c1e-2d4a-4f3b-9c7e-5a1d2e3f4a5b` and shows that Exchange ID with its Status

#### Scenario: Server render calls nothing
- **WHEN** the status page is rendered on the server
- **THEN** no call is made to exchange-service and the page says it is loading the Exchange

### Requirement: The Status is shown by its name
The page SHALL show the Exchange's Status by its Guest-facing name: Waiting, Confirming, Exchanging, Sending, Finished, Awaiting Approval, Verifying, Failed, Refund Pending, Refunded or Expired. A Status the page does not know SHALL be shown as exchange-service names it rather than breaking the page. The page SHALL also show the amount to send and the Estimate of the amount to get, each with its Asset, and say the Estimate is not a guarantee.

#### Scenario: Status names
- **WHEN** exchange-service answers the Status `AWAITING_APPROVAL`
- **THEN** the page shows the Status "Awaiting Approval"

#### Scenario: Unknown Status
- **WHEN** exchange-service answers a Status the page does not list, such as `ON_HOLD`
- **THEN** the page shows the Status "ON_HOLD" and the rest of the Exchange

#### Scenario: Amounts
- **WHEN** the Exchange sends 0.5 BTC with an Estimate of 9.93905 ETH
- **THEN** the page shows 0.5 BTC to send and 9.93905 ETH to get, with the notice that the Estimate is not a guarantee

### Requirement: The page polls while the Exchange can still change
The page SHALL ask exchange-service for the Exchange again at a fixed interval after each answer and show the new Status without a reload. It SHALL stop asking once the Status is Finished or Refunded, or once the Exchange is not found. A failed or unavailable answer after a shown Exchange SHALL keep the last Exchange on the page, say it could not be refreshed, and keep asking.

#### Scenario: Status changes while open
- **WHEN** the page shows Waiting and exchange-service then answers Confirming
- **THEN** the page shows Confirming without a reload

#### Scenario: Final Status
- **WHEN** exchange-service answers Finished
- **THEN** the page asks no more

#### Scenario: Refresh fails
- **WHEN** the page shows Waiting and the next answer is a 503
- **THEN** the page still shows Waiting, says the Status could not be refreshed, and asks again

#### Scenario: Refresh recovers
- **WHEN** a refresh failed and the next answer is the Exchange
- **THEN** the page shows that answer and no longer says it could not be refreshed

#### Scenario: First answer fails
- **WHEN** exchange-service cannot answer the first read
- **THEN** the page says the Exchange cannot be shown right now and that it tries again, and asks again

#### Scenario: Leaving the page
- **WHEN** the Guest leaves the page while a read is on its way or waiting
- **THEN** no further read is made

### Requirement: Waiting shows the deposit instructions
In Waiting the page SHALL show the amount and coin to send, the network to send it on (labelled as the exchange form labels Assets), the Deposit Address, and the deadline for the deposit as exchange-service answers it, in UTC. It SHALL say that detection can take a few minutes after sending, so the Status may not change at once. It SHALL NOT show deposit instructions in any other Status.

#### Scenario: Deposit instructions
- **WHEN** the Exchange is Waiting, sends 0.5 BTC, has the Deposit Address `bc1q-deposit` and the deadline `2026-12-03T14:05:00Z`, and exchange-service lists BTC on Bitcoin
- **THEN** the page tells the Guest to send 0.5 BTC on Bitcoin to `bc1q-deposit` by 3 December 2026, 14:05 UTC, and that detection can take a few minutes after sending

#### Scenario: Token network
- **WHEN** the Exchange is Waiting and sends USDT, which exchange-service lists on Ethereum
- **THEN** the page names the network "USDT on ERC-20"

#### Scenario: Not Waiting
- **WHEN** the Exchange is Confirming
- **THEN** the page shows no Deposit Address and no deposit deadline

### Requirement: Deposit instructions are never shown without the network
The page SHALL NOT show a Deposit Address without the network to send on. Until exchange-service has answered the Assets, the page SHALL say the deposit instructions cannot be shown right now and ask for the Assets again with the next read of the Exchange.

#### Scenario: Assets not known
- **WHEN** the Exchange is Waiting and exchange-service cannot answer the Assets
- **THEN** the page shows the Status, no Deposit Address, and says the deposit instructions cannot be shown right now; once a later read of the Assets succeeds it shows them

#### Scenario: Assets do not list the coin
- **WHEN** the Exchange is Waiting and sends BTC, and exchange-service lists the Assets without BTC
- **THEN** the page shows no Deposit Address and says the deposit instructions cannot be shown right now

### Requirement: Opened with the Exchange ID alone, the page is read-only
Opened with only the Exchange ID, the page SHALL offer no action and SHALL say that acting on the Exchange needs the private link saved when it was created or the link in our email (ADR-0009). The page SHALL NOT read, store or send an action secret.

#### Scenario: Read-only notice
- **WHEN** a Guest opens `/exchanges/{exchangeId}` for an Exchange that exists
- **THEN** the page shows the Status, no button or form, and says the saved private link or the link in our email is needed to act on the Exchange

### Requirement: An unknown Exchange shows a not-found message
When exchange-service answers that no Exchange has the Exchange ID, or the URL's Exchange ID is not a UUID, the page SHALL say that no Exchange was found for that Exchange ID and to check it against the saved link or our email. It SHALL ask exchange-service nothing for an Exchange ID that is not a UUID.

#### Scenario: Unknown Exchange ID
- **WHEN** exchange-service answers 404 with `CSW-EXC-0019` for the Exchange ID
- **THEN** the page says no Exchange was found for that Exchange ID, shows no Status and asks no more

#### Scenario: A 404 that is not exchange-service's
- **WHEN** the read is answered 404 without exchange-service's error body, as a proxy in between might answer
- **THEN** the page does not say the Exchange was not found; it says the Exchange cannot be shown right now and asks again

#### Scenario: Not an Exchange ID
- **WHEN** a Guest opens `/exchanges/abc`
- **THEN** the page says no Exchange was found and exchange-service is not asked

### Requirement: The page fits a phone screen
The status page SHALL wrap the Exchange ID and the Deposit Address rather than widen the page, so it shows without horizontal scrolling from a 360-pixel-wide screen.

#### Scenario: Long values wrap
- **WHEN** the page shows a 42-character Deposit Address on a 360-pixel-wide screen
- **THEN** the address and the Exchange ID break across lines and the page is no wider than the window

### Requirement: Confirming shows the confirmations reached and needed
In Confirming, the page SHALL show the confirmations the deposit has reached and the confirmations it needs, both as exchange-service answers them, and SHALL say the Exchange moves on once they are reached. It SHALL NOT state a count of its own. Outside Confirming it SHALL NOT show the confirmations.

#### Scenario: Confirmations shown
- **WHEN** the Exchange is Confirming and its deposit has 3 of 12 confirmations
- **THEN** the page shows 3 of 12 confirmations

#### Scenario: Confirmations reached, not yet screened
- **WHEN** the Exchange is Confirming and its deposit has 12 of 12 confirmations
- **THEN** the page shows 12 of 12 confirmations and the Status Confirming

#### Scenario: Confirming before the deposit is answered
- **WHEN** exchange-service answers Confirming with no deposit
- **THEN** the page shows the Status Confirming and no confirmations, rather than breaking

### Requirement: The deposit's transaction hash links to a block explorer
Whenever exchange-service answers a deposit, the page SHALL show its transaction hash and the amount received. The hash SHALL link to the transaction on a block explorer for the network of the deposit's Asset: `https://mempool.space/tx/{hash}` for Bitcoin and `https://etherscan.io/tx/{hash}` for Ethereum, the hash encoded as a URL path segment, opening in a new tab without giving it the page. Until the network is known from the Assets, the hash SHALL be shown without a link.

#### Scenario: Bitcoin deposit
- **WHEN** the Exchange is Confirming with a BTC deposit whose transaction hash is `9f2c`, and exchange-service lists BTC on Bitcoin
- **THEN** the page shows `9f2c` linked to `https://mempool.space/tx/9f2c`, and the amount received

#### Scenario: Token deposit
- **WHEN** the deposit is in USDT, which exchange-service lists on Ethereum
- **THEN** the hash links to `https://etherscan.io/tx/{hash}`

#### Scenario: Network not known
- **WHEN** the Assets have not been answered
- **THEN** the page shows the hash without a link

#### Scenario: Hash with characters a path does not allow
- **WHEN** the transaction hash contains `/` or `?`
- **THEN** the link carries them encoded, so it stays on the explorer's transaction page

### Requirement: Verifying shows its reason and how to contact support
In Verifying the page SHALL say why the Exchange is held, from the reason exchange-service answers, and SHALL say how to contact support: by email to the support address, quoting the Exchange ID, with a link that opens a message to support carrying the Exchange ID. It SHALL name no screening vendor, result or figure. Outside Verifying it SHALL show none of this.

#### Scenario: Deposit held by screening
- **WHEN** exchange-service answers Verifying with the reason `DEPOSIT_SCREENING`
- **THEN** the page shows the Status Verifying, says the deposit is held for a compliance review before anything moves, and links an email to support whose subject carries the Exchange ID

#### Scenario: Unknown reason
- **WHEN** exchange-service answers Verifying with a reason the page does not know, or with none
- **THEN** the page says the Exchange is held for a review and shows how to contact support, rather than breaking

#### Scenario: Not Verifying
- **WHEN** the Exchange is Confirming
- **THEN** the page shows no review notice and no support link for it

### Requirement: A delayed Exchange says it is taking longer than usual
When exchange-service answers `delayed` true, the page SHALL say that the Exchange is taking longer than usual and that our team has been told, beside the Status it shows. When `delayed` is false or absent it SHALL NOT.

#### Scenario: Delayed
- **WHEN** exchange-service answers Confirming with `delayed` true
- **THEN** the page shows Confirming and says the Exchange is taking longer than usual and our team has been told

#### Scenario: Not delayed
- **WHEN** exchange-service answers Confirming with `delayed` false
- **THEN** the page shows no taking-longer notice
