## ADDED Requirements

### Requirement: Failed shows the reason and what happens next
When exchange-service answers Failed, the page SHALL say why the Exchange cannot complete, from the `failedReason` it answers, and what happens next, from the refund's state:
- `REFUNDING`: the deposit is being returned to the Refund Address, with the amount sent when it is known.
- `NOTHING_TO_REFUND`: the deposit is smaller than the network fee for returning it, so nothing can be refunded.
- `NO_REFUND_ADDRESS`: no Refund Address is on file, with how to contact support quoting the Exchange ID.

While a refund is due and not yet confirmed, the page SHALL note that network fees are deducted from a refund and that no Margin is taken. A reason or state it does not know SHALL be described in general terms rather than breaking the page. The page SHALL state no fee or limit figure of its own. Outside Failed it SHALL show none of this but the Refunded section below.

#### Scenario: Amount outside the limits, refund in flight
- **WHEN** exchange-service answers Failed with `failedReason` `AMOUNT_OUTSIDE_LIMITS` and a refund `REFUNDING` of 0.4999 BTC
- **THEN** the page shows the Status Failed, says the amount received was outside the pair's minimum and maximum, says 0.4999 BTC is being returned to the Refund Address, and notes that network fees are deducted and no Margin is taken

#### Scenario: Nothing to refund
- **WHEN** exchange-service answers Failed with a refund `NOTHING_TO_REFUND`
- **THEN** the page says the deposit is smaller than the network fee for returning it, so nothing can be refunded, and shows no refund amount

#### Scenario: No Refund Address
- **WHEN** exchange-service answers Failed with a refund `NO_REFUND_ADDRESS`
- **THEN** the page says no Refund Address is on file and links an email to support whose subject carries the Exchange ID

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
