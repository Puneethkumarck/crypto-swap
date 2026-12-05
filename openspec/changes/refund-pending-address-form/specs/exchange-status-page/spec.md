# Spec Delta

## ADDED Requirements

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
- **WHEN** exchange-service answers 403 with `CSW-EXC-0027`
- **THEN** the page says this link cannot act on the Exchange and that the saved private link or the link in our email is needed

#### Scenario: No address wanted any more
- **WHEN** exchange-service answers 409 with `CSW-EXC-0028` or `CSW-EXC-0022`, as when another tab gave an address first
- **THEN** the page reads the Exchange again and shows what it answers

#### Scenario: Unavailable
- **WHEN** exchange-service answers 503, or no answer arrives
- **THEN** the page says the Refund Address could not be sent and to try again, and keeps the address typed

#### Scenario: Empty field
- **WHEN** the Guest submits the form with an empty or blank field
- **THEN** no request is sent and the page asks for a Refund Address

## MODIFIED Requirements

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
