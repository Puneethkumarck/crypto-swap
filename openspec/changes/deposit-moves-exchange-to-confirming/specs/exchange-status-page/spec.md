# Spec Delta

## ADDED Requirements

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
