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
Opened with only the Exchange ID, in a browser that holds no action secret for that Exchange, the page SHALL offer no action and SHALL say that acting on the Exchange needs the private link saved when it was created or the link in our email (ADR-0009). A link that leaves the page to start a new Exchange is not an action on this one. The page SHALL NOT send an action secret, and SHALL NOT store one that it did not find in this browser's storage.

#### Scenario: Read-only notice
- **WHEN** a Guest opens `/exchanges/{exchangeId}` for an Exchange that exists, with no `#secret=` fragment, in a browser that did not create it
- **THEN** the page shows the Status, no button or form, and says the saved private link or the link in our email is needed to act on the Exchange

#### Scenario: A malformed secret in the link
- **WHEN** a Guest opens `/exchanges/{exchangeId}#secret=abc`, or with an empty `#secret=`, in a browser that did not create the Exchange
- **THEN** the page is read-only, as if opened with the Exchange ID alone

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
In Verifying the page SHALL say why the Exchange is held, from the reason exchange-service answers, and SHALL say how to contact support: by email to the support address, quoting the Exchange ID, with a link that opens a message to support carrying the Exchange ID. It SHALL name no screening vendor, result or figure. For a later deposit under review (`DEPOSIT_REVIEW`) it SHALL say only that the deposit is under review: not why, not that compliance or screening is involved, and not what will happen to it. Outside Verifying it SHALL show none of this.

#### Scenario: Deposit held by screening
- **WHEN** exchange-service answers Verifying with the reason `DEPOSIT_SCREENING`
- **THEN** the page shows the Status Verifying, says the deposit is held for a compliance review before anything moves, and links an email to support whose subject carries the Exchange ID

#### Scenario: Later deposit under review
- **WHEN** exchange-service answers Verifying with the reason `DEPOSIT_REVIEW` and `ownStatus` Finished
- **THEN** the page says a later deposit to this address is under review, names no compliance review, screening, refund or return, and links an email to support whose subject carries the Exchange ID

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

### Requirement: Opened with the private link, the page holds the action secret
The page SHALL hold an action secret when its URL carries one in a `#secret=` fragment (43 base64url characters), and otherwise when this browser kept one for that Exchange ID at creation, reading both only in the browser. Holding a secret, it SHALL NOT show the read-only notice; it SHALL say the Guest can act on the Exchange here when it asks for their answer, and not to share the link.

#### Scenario: Private link on another device
- **WHEN** a Guest opens `/exchanges/{exchangeId}#secret=AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8` in a browser that did not create the Exchange
- **THEN** the page shows the Status, does not say it is read-only, and says the Guest can act on the Exchange here

#### Scenario: The private link is not kept by another browser
- **WHEN** a Guest opens the private link in a browser that did not create the Exchange
- **THEN** that browser's local storage gains no Exchange and no action secret

#### Scenario: Exchange created in this browser
- **WHEN** a Guest opens `/exchanges/{exchangeId}` without a fragment in the browser that created the Exchange and kept its action secret
- **THEN** the page holds the kept secret and says the Guest can act on the Exchange here

#### Scenario: Exchange ID in capitals in the creating browser
- **WHEN** a Guest opens `/exchanges/{exchangeId}` with the Exchange ID in capitals, in the browser that created the Exchange
- **THEN** the page holds the kept secret, as the Exchange ID names the same Exchange in either letter case

#### Scenario: The link's secret comes first
- **WHEN** the URL carries a well-formed `#secret=` and this browser kept a different secret for the Exchange
- **THEN** the page holds the secret from the URL

#### Scenario: Server render holds no secret
- **WHEN** the status page is rendered on the server
- **THEN** the rendered page carries no action secret and says it is loading the Exchange

#### Scenario: Secret never sent
- **WHEN** the page holding an action secret reads the Exchange
- **THEN** no request carries the secret; only the request that gives a Refund Address carries it (Refund Pending, below)

### Requirement: Expired shows a way to start a new Exchange
In Expired, the page SHALL say that no deposit arrived before the deadline, so the Exchange has expired, and SHALL link to the exchange form with the Exchange's pair already chosen, so the Guest can start a new Exchange. It SHALL show no deposit instructions and SHALL keep reading the Exchange, which a late deposit can still move. Outside Expired it SHALL show neither the notice nor the link.

#### Scenario: Expired
- **WHEN** exchange-service answers Expired for an Exchange that sends BTC for ETH
- **THEN** the page shows the Status "Expired", says no deposit arrived before the deadline, links "Start a new Exchange" to `/?send=btc&receive=eth`, and shows no Deposit Address

#### Scenario: Not Expired
- **WHEN** exchange-service answers Waiting
- **THEN** the page shows no link to start a new Exchange

#### Scenario: Late deposit after Expired
- **WHEN** the page shows Expired and exchange-service then answers Confirming
- **THEN** the page shows Confirming without a reload and no longer shows the link to start a new Exchange

### Requirement: Finished shows the payout's hash and the final amount
Whenever exchange-service answers a payout, the page SHALL show its transaction hash and the amount paid out, with its Asset, beside the Estimate. The hash SHALL link to the transaction on the block explorer for the network of the payout's Asset, as the deposit's hash does, opening in a new tab without giving it the page; until the network is known from the Assets, it SHALL be shown without a link.

#### Scenario: Finished with a token payout
- **WHEN** the Exchange is Finished with a payout of 1490.256125 USDT whose hash is `0xabc`, and exchange-service lists USDT on Ethereum
- **THEN** the page shows Finished, the Estimate, 1490.256125 USDT as the amount received, and `0xabc` linked to `https://etherscan.io/tx/0xabc`

#### Scenario: Bitcoin payout
- **WHEN** the payout is in BTC, which exchange-service lists on Bitcoin
- **THEN** the hash links to `https://mempool.space/tx/{hash}`

#### Scenario: Network not known
- **WHEN** the Assets have not been answered
- **THEN** the page shows the payout's hash without a link

#### Scenario: Sending
- **WHEN** the Exchange is Sending and exchange-service answers no payout
- **THEN** the page shows Sending and no payout section

#### Scenario: Exchanging
- **WHEN** the Exchange is Exchanging
- **THEN** the page shows Exchanging and no payout section

### Requirement: Failed shows the reason and what happens next
When exchange-service answers Failed, the page SHALL say why the Exchange cannot complete, from the `failedReason` it answers, and what happens next, from the refund's state:
- `REFUNDING`: the deposit is being returned to the Refund Address, with the amount sent when it is known.
- `NOTHING_TO_REFUND`: the deposit is smaller than the network fee for returning it, so nothing can be refunded.

An Exchange with no Refund Address on file is in Refund Pending, not Failed (see below).

While a refund is due and not yet confirmed, the page SHALL note that network fees are deducted from a refund and that no Margin is taken. A reason or state it does not know SHALL be described in general terms rather than breaking the page. The page SHALL state no fee or limit figure of its own. Outside Failed it SHALL show none of this but the Refund Pending and Refunded sections below.

#### Scenario: Amount outside the limits, refund in flight
- **WHEN** exchange-service answers Failed with `failedReason` `AMOUNT_OUTSIDE_LIMITS` and a refund `REFUNDING` of 0.4999 BTC
- **THEN** the page shows the Status Failed, says the amount received was outside the pair's minimum and maximum, says 0.4999 BTC is being returned to the Refund Address, and notes that network fees are deducted and no Margin is taken

#### Scenario: Nothing to refund
- **WHEN** exchange-service answers Failed with a refund `NOTHING_TO_REFUND`
- **THEN** the page says the deposit is smaller than the network fee for returning it, so nothing can be refunded, and shows no refund amount

#### Scenario: No Refund Address
- **WHEN** exchange-service answers Refund Pending with a refund `NO_REFUND_ADDRESS`
- **THEN** the page shows the Refund Pending section and not the Failed section

#### Scenario: Unknown reason
- **WHEN** exchange-service answers Failed with a `failedReason` or refund state the page does not know, or with none
- **THEN** the page says the Exchange cannot complete, rather than breaking

#### Scenario: Not Failed
- **WHEN** the Exchange is Exchanging
- **THEN** the page shows no failure reason and no refund note

### Requirement: Refunded shows the refund's hash and amount
When exchange-service answers a confirmed refund, the page SHALL show the amount refunded, with its Asset, and the refund's transaction hash, linked to the transaction on the block explorer for the network of the refund's Asset (the Asset sent), as the deposit's hash is, opening in a new tab without giving it the page. Until the network is known from the Assets, the hash SHALL be shown without a link. The page SHALL say that network fees were deducted and no Margin was taken.

#### Scenario: Refunded in BTC
- **WHEN** exchange-service answers Refunded with a refund of 0.4999 BTC whose hash is `abc`, and lists BTC on Bitcoin
- **THEN** the page shows the Status Refunded, 0.4999 BTC refunded, and `abc` linked to `https://mempool.space/tx/abc`

#### Scenario: Refunded in a token
- **WHEN** the refund is of USDT, which exchange-service lists on Ethereum, with hash `0xdef`
- **THEN** the hash links to `https://etherscan.io/tx/0xdef`

#### Scenario: Network not known
- **WHEN** the Assets have not been answered
- **THEN** the page shows the refund's hash without a link

### Requirement: Refund Pending says why and how the refund is claimed
When exchange-service answers Refund Pending, the page SHALL show a Refund Pending section: why the Exchange cannot complete, from `failedReason` as Failed does, and that network fees are deducted from a refund and no Margin is taken, before any address is given. While the refund state is `NO_REFUND_ADDRESS` it SHALL ask for a Refund Address; once it is `REFUNDING` it SHALL say the address was received and the refund is being sent.

#### Scenario: Refund Pending with the action secret
- **WHEN** a Guest opens the private link of an Exchange that exchange-service answers Refund Pending with `failedReason` `AMOUNT_OUTSIDE_LIMITS` and a refund `NO_REFUND_ADDRESS`
- **THEN** the page shows the Status Refund Pending, says the amount received was outside the pair's minimum and maximum, notes that network fees are deducted and no Margin is taken, and shows a form with a Refund Address field for the Asset sent, named with its network, and a button to give it

#### Scenario: Refund Pending with the Exchange ID alone
- **WHEN** a Guest opens `/exchanges/{exchangeId}` for that Exchange in a browser that holds no action secret for it
- **THEN** the page shows Refund Pending and the reason, shows no form or button, and says the saved private link or the link in our email is needed to give a Refund Address

#### Scenario: Address received
- **WHEN** exchange-service answers Refund Pending with a refund `REFUNDING`
- **THEN** the page says the Refund Address was received and the refund is being sent, and shows no form

### Requirement: The Refund Address form sends the address with the action secret
Submitting the form SHALL send the Refund Address the Guest typed, trimmed, with the action secret the page holds and an `Idempotency-Key` the browser makes for that address and sends again unchanged on every retry of it, straight to exchange-service's guest route, and SHALL show the Exchange it answers. A read of the Exchange sent before the address SHALL NOT replace that answer when it arrives after it. While the request is in flight the button SHALL be disabled. An empty field SHALL send nothing, and the field SHALL take no more than 128 characters. Every refusal SHALL keep what the Guest typed and say what to do; the field SHALL carry no `name`, so nothing is submitted natively.

#### Scenario: Address given
- **WHEN** the Guest types a Refund Address and submits, and exchange-service answers 200 with Refund Pending and a refund `REFUNDING`
- **THEN** the request carries the address, the action secret and a random `Idempotency-Key`, and the page says the address was received and the refund is being sent

#### Scenario: Retry of the same address
- **WHEN** the Guest sends the same address again after an answer that asked to try again
- **THEN** the request carries the same `Idempotency-Key` as before; another address carries a new one

#### Scenario: Older read answers late
- **WHEN** a read of the Exchange sent before the address answers Refund Pending with `NO_REFUND_ADDRESS` after exchange-service answered the address with `REFUNDING`
- **THEN** the page keeps saying the address was received and shows no form

#### Scenario: Request refused
- **WHEN** exchange-service answers 400 or 422 with any other code, such as `CSW-EXC-0001`
- **THEN** the page asks the Guest to check the Refund Address and send it again, and keeps the address typed

#### Scenario: Address not valid
- **WHEN** exchange-service answers 400 with `CSW-EXC-0016`
- **THEN** the page shows exchange-service's message beside the field, keeps the address typed, and the form can be sent again

#### Scenario: Wrong secret
- **WHEN** exchange-service answers 403 with `CSW-EXC-0030`
- **THEN** the page says this link cannot act on the Exchange and that the saved private link or the link in our email is needed

#### Scenario: No address wanted any more
- **WHEN** exchange-service answers 409 with `CSW-EXC-0031` or `CSW-EXC-0022`, as when another tab gave an address first
- **THEN** the page reads the Exchange again and shows what it answers

#### Scenario: Unavailable
- **WHEN** exchange-service answers 503, or no answer arrives
- **THEN** the page says the Refund Address could not be sent and to try again, and keeps the address typed

#### Scenario: Empty field
- **WHEN** the Guest submits the form with an empty or blank field
- **THEN** no request is sent and the page asks for a Refund Address

### Requirement: Awaiting Approval shows the original and the new Estimate side by side
When exchange-service answers Awaiting Approval, the page SHALL show the original Estimate (the amount to send and the Estimate) beside the new one (the amount received and the new receive amount), each with its Asset, say the rate moved against the Guest since they saw it, and show the deadline for the answer, and that no answer by then refunds the deposit. The copy SHALL state no threshold or timeout figure.

#### Scenario: Both Estimates shown
- **WHEN** exchange-service answers Awaiting Approval for an Exchange of 1 BTC with an Estimate of 60000 USDT and `approval` with 1 BTC received and a new receive amount of 58700 USDT
- **THEN** the page shows the Status Awaiting Approval, the original 1 BTC for 60000 USDT beside the new 1 BTC for 58700 USDT, and the deadline for the answer

#### Scenario: No figure of configuration
- **WHEN** the Awaiting Approval section is rendered
- **THEN** its text holds no percentage and no number of hours

#### Scenario: Not Awaiting Approval
- **WHEN** the Exchange is Exchanging
- **THEN** the page shows no Estimates side by side and no approve or decline button

### Requirement: Approve and decline need the action secret
With the action secret, the page SHALL show an approve and a decline button while no answer is given. Opened with the Exchange ID alone, it SHALL show no button and say the saved private link or the link in our email is needed to answer. Once exchange-service answers an `approval` answer, the page SHALL say which was given and show no button.

#### Scenario: Buttons with the action secret
- **WHEN** a Guest opens the private link of an Exchange in Awaiting Approval with no answer
- **THEN** the page shows an approve and a decline button

#### Scenario: Exchange ID alone
- **WHEN** a Guest opens `/exchanges/{exchangeId}` for that Exchange in a browser that holds no action secret for it
- **THEN** the page shows both Estimates, no button, and says the saved private link or the link in our email is needed to answer

#### Scenario: Answer given
- **WHEN** exchange-service answers Awaiting Approval with `approval` answer `APPROVED`
- **THEN** the page says the new Estimate was approved and the Exchange continues, and shows no button

### Requirement: The answer is sent with the action secret
Pressing approve or decline SHALL send that answer with the action secret and an `Idempotency-Key` the browser makes for that answer and sends again unchanged on every retry of it, straight to exchange-service's guest route, and SHALL show the Exchange it answers. A read sent before the answer SHALL NOT replace that answer when it arrives after it. While the request is in flight both buttons SHALL be disabled.

#### Scenario: Approved
- **WHEN** the Guest presses approve and exchange-service answers 200 with `approval` answer `APPROVED`
- **THEN** the request carries `APPROVE`, the action secret and a random `Idempotency-Key`, and the page says the new Estimate was approved

#### Scenario: Retry of the same answer
- **WHEN** the Guest presses the same button again after an answer that asked to try again
- **THEN** the request carries the same `Idempotency-Key` as before; the other answer carries a new one

#### Scenario: Older read answers late
- **WHEN** a read sent before the answer answers Awaiting Approval with no answer after exchange-service answered the approval
- **THEN** the page keeps saying the new Estimate was approved and shows no button

#### Scenario: Wrong secret
- **WHEN** exchange-service answers 403 with `CSW-EXC-0030`
- **THEN** the page says this link cannot act on the Exchange and that the saved private link or the link in our email is needed

#### Scenario: No answer wanted any more
- **WHEN** exchange-service answers 409 with `CSW-EXC-0032`, as when the deadline passed or another tab answered first
- **THEN** the page reads the Exchange again and shows what it answers

#### Scenario: Unavailable or refused
- **WHEN** exchange-service answers 503, any other refusal, or no answer arrives
- **THEN** the page says the answer could not be sent and to try again, and the buttons can be pressed again

### Requirement: A refund after Awaiting Approval says why
Wherever the page shows why an Exchange cannot complete (Failed and Refund Pending), `failedReason` `ESTIMATE_DECLINED` SHALL read that the Guest declined the new Estimate, and `APPROVAL_TIMED_OUT` that no answer to the new Estimate came in time, with the refund's state shown as for any refund.

#### Scenario: Declined, refund in flight
- **WHEN** exchange-service answers Refund Pending with `failedReason` `ESTIMATE_DECLINED` and a refund `REFUNDING` of 0.4999 BTC
- **THEN** the page says the Guest declined the new Estimate and that the refund is being sent, and shows no form

#### Scenario: No answer in time, no Refund Address
- **WHEN** exchange-service answers Refund Pending with `failedReason` `APPROVAL_TIMED_OUT` and a refund `NO_REFUND_ADDRESS`, opened with the private link
- **THEN** the page says no answer to the new Estimate came in time and shows the Refund Address form

#### Scenario: Declined, refund failed
- **WHEN** exchange-service answers Failed with `failedReason` `ESTIMATE_DECLINED`
- **THEN** the page says the Guest declined the new Estimate

### Requirement: A refund after a review says why
Wherever the page shows why an Exchange cannot complete (Failed and Refund Pending), `failedReason` `REVIEW_REFUSED` SHALL read that after a review the deposit cannot be exchanged and is returned. The refund's state SHALL be shown as for any refund. The page SHALL name no screening vendor, result or figure.

#### Scenario: Refund after a review, in flight
- **WHEN** exchange-service answers Failed with `failedReason` `REVIEW_REFUSED` and a refund `REFUNDING` of 0.4999 BTC
- **THEN** the page says that after a review the deposit cannot be exchanged and is being returned, with the amount sent

#### Scenario: Refund after a review, no Refund Address
- **WHEN** exchange-service answers Refund Pending with `failedReason` `REVIEW_REFUSED` and a refund `NO_REFUND_ADDRESS`, opened with the private link
- **THEN** the page gives the review as the reason and shows the Refund Address form

#### Scenario: Verifying still tells the Guest how to send documents
- **WHEN** exchange-service answers Verifying with the reason `DEPOSIT_SCREENING`
- **THEN** the page says how to send documents to support by email and links an email whose subject carries the Exchange ID

### Requirement: A delayed Exchanging or Sending Exchange says the funds are safe
When exchange-service answers Exchanging or Sending with `delayed` true, the taking-longer notice SHALL also say that the Guest's funds are safe. In any other Status the notice SHALL be as before.

#### Scenario: Delayed payout
- **WHEN** exchange-service answers Sending with `delayed` true
- **THEN** the page shows Sending and says the Exchange is taking longer than usual, that our team has been told, and that the funds are safe

#### Scenario: Delayed while confirming
- **WHEN** exchange-service answers Confirming with `delayed` true
- **THEN** the notice does not mention the funds

### Requirement: A return from the Venue says why
Wherever the page shows why an Exchange cannot complete (Failed and Refund Pending), `failedReason` `EXCHANGE_FAILED` SHALL read that the exchange could not be completed and the deposit is returned. The refund's state SHALL be shown as for any refund.

#### Scenario: Return in flight
- **WHEN** exchange-service answers Failed with `failedReason` `EXCHANGE_FAILED` and a refund `REFUNDING` of 0.5 BTC
- **THEN** the page says the exchange could not be completed and 0.5 BTC is being returned to the Refund Address

### Requirement: A held Refund Address says it is being checked
When exchange-service answers Refund Pending with refund state `ADDRESS_HELD`, the page SHALL say that the Refund Address was received and is being checked before the refund is sent. It SHALL show no Refund Address form.

#### Scenario: Address held
- **WHEN** a Guest opens the private link of an Exchange that exchange-service answers Refund Pending with a refund `ADDRESS_HELD`
- **THEN** the page says the Refund Address was received and is being checked, and shows no form

### Requirement: An irregular deposit keeps the Guest's own page usable
When the Exchange reads Verifying with `verifyingReason` `IRREGULAR_DEPOSIT`, the status page SHALL say that a deposit that does not belong to this Exchange is being handled by our team and how to contact support, naming no figure. It SHALL show the panels of the Exchange's `ownStatus` as it would without the overlay: the deposit instructions, the approval, the Refund Address form, the payout, the refund.

#### Scenario: Irregular deposit while Awaiting Approval
- **WHEN** the page shows an Exchange reading Verifying with reason `IRREGULAR_DEPOSIT`, `ownStatus` Awaiting Approval and an `approval`, holding the action secret
- **THEN** it shows the irregular-deposit notice and the Approve and Decline buttons

#### Scenario: Irregular deposit while Waiting
- **WHEN** the page shows an Exchange reading Verifying with reason `IRREGULAR_DEPOSIT` and `ownStatus` Waiting
- **THEN** it shows the irregular-deposit notice and the deposit instructions with the network

### Requirement: The guest read lists the later deposits
The guest read SHALL carry `laterDeposits`: each cooldown deposit of the Exchange whose Posting was requested and that is not below the minimum, oldest first, with its amount and Asset, when it was received, and its refund state: `CHECKING` while it is screened or under review (never why), `NO_REFUND_ADDRESS` while it waits for a Refund Address with none on file and none held, `ADDRESS_HELD` while the Exchange holds one for an operator, `REFUNDING` from the moment an address serves it until its refund is posted or while a move or an operator stop is under way, `REFUNDED` once its refund is posted, with the amount sent and the transaction hash, and `NOTHING_TO_REFUND` when it settled with nothing to refund. A closed or dropped deposit SHALL be left out. Each later deposit SHALL carry `delayed`, true while its refund is stopped for an operator and its refund state is `REFUNDING`: when the Refund Address screening held or refused the address, when that screening timed out, or when no network fee estimate came back or the estimate is not below the deposit (`REFUND_UNAVAILABLE`), each of which waits for an operator. It SHALL be false while the screening is merely awaited, and in every other state. It SHALL never say why the refund is stopped. The list SHALL be empty, and left out of the body, when there is none.

#### Scenario: A refunded later deposit
- **WHEN** a Finished Exchange's 0.01 BTC cooldown deposit was refunded as 0.0099 BTC with hash `0xrefund`
- **THEN** the guest read answers Finished with one later deposit of 0.01 BTC, refund state `REFUNDED`, amount 0.0099 BTC and hash `0xrefund`

#### Scenario: Under review
- **WHEN** a cooldown deposit is held by screening
- **THEN** its refund state is `CHECKING` and the body names no screening, review or report

#### Scenario: Refund Address screening stopped
- **WHEN** a cooldown deposit's Refund Address screening held or refused the address, or timed out
- **THEN** its refund state is `REFUNDING` with `delayed` true, and the body names no screening, hold or refusal

#### Scenario: No usable fee estimate
- **WHEN** no network fee estimate came back for a cooldown deposit's refund, or the estimate is not below the deposit
- **THEN** its refund state is `REFUNDING` with `delayed` true

#### Scenario: Screening awaited
- **WHEN** a cooldown deposit's Refund Address screening was requested and has not timed out
- **THEN** its refund state is `REFUNDING` with `delayed` false

### Requirement: The status page lists the later deposits and asks for a Refund Address under the overlay
The status page SHALL list `laterDeposits` under the Exchange, each with its amount, when it was received and one line for its refund state: being checked; waiting for a Refund Address; your Refund Address is being checked (for `ADDRESS_HELD`); being returned to your Refund Address; returned, with the amount and the transaction hash and that network fees were deducted; or too small to return after network fees. A later deposit with `delayed` true SHALL also say that its refund is taking longer than usual and that our team has been told, and nothing of why. While the Exchange reads Refund Pending and a later deposit is `NO_REFUND_ADDRESS`, the page SHALL show the Refund Address form, whatever `ownStatus` is, above the Exchange's own details for that `ownStatus` (a Finished Exchange still shows its payout).

#### Scenario: Form under a Finished Exchange
- **WHEN** the guest read answers Refund Pending with `ownStatus` Finished and one later deposit `NO_REFUND_ADDRESS`
- **THEN** the page shows the Refund Address form, the later deposit waiting for a Refund Address, and the Exchange's payout

#### Scenario: Returned deposit listed
- **WHEN** the guest read answers Finished with a later deposit `REFUNDED`
- **THEN** the page lists it as returned with its amount and transaction hash, and shows no form

#### Scenario: Delayed refund
- **WHEN** the guest read answers a later deposit `REFUNDING` with `delayed` true
- **THEN** the page lists it as being refunded and says its refund is taking longer than usual and our team has been told

### Requirement: A Refund Address refused by screening is shown beside the field
When exchange-service answers a Refund Address given on the status page with 400 `CSW-EXC-0048`, the page SHALL keep the address in the field and show exchange-service's message beside it, as it does for `CSW-EXC-0016`.

#### Scenario: Refund Address refused on the status page
- **WHEN** a Guest gives a Refund Address and exchange-service answers 400 `CSW-EXC-0048`
- **THEN** the page shows the answer's message beside the Refund Address field, and the address stays in the field
