## ADDED Requirements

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
