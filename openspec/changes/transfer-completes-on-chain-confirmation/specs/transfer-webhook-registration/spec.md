## MODIFIED Requirements

### Requirement: Each wallet has a transfer webhook per confirmation threshold
Soon after start-up, and periodically after that, custody-service SHALL ensure that each custody vendor wallet it is configured with has a transfer webhook calling `POST /webhooks/bitgo/transfers` at our configured public base URL for each threshold the wallet needs: for a wallet that holds Deposit Addresses, 0 and the required confirmation count of every Asset the wallet holds, each threshold once; for a holding wallet, 0.

#### Scenario: No webhooks registered yet
- **WHEN** the vendor lists no webhooks on the Bitcoin wallet, Bitcoin requires 2 confirmations, and the service starts
- **THEN** one transfer webhook with 0 confirmations and one with 2 confirmations are added to the Bitcoin wallet, both calling our transfer webhook route

#### Scenario: Holding wallet
- **WHEN** the vendor lists no webhooks on the Bitcoin holding wallet, and the service starts
- **THEN** exactly one transfer webhook, with 0 confirmations, is added to the Bitcoin holding wallet

#### Scenario: Assets sharing a holding wallet
- **WHEN** ETH, USDT and USDC share one Ethereum holding wallet with no webhooks
- **THEN** exactly one webhook is added to that holding wallet, at 0 confirmations, and it also fires for the wallet's token transfers

#### Scenario: Assets sharing a wallet share its webhooks
- **WHEN** ETH, USDT and USDC share one Ethereum wallet, each requires 12 confirmations, and the wallet has no webhooks
- **THEN** exactly two webhooks are added to that wallet, at 0 and 12 confirmations

#### Scenario: Assets sharing a wallet with different counts
- **WHEN** ETH requires 12 confirmations and USDT, on the same wallet, requires 20
- **THEN** the wallet needs webhooks at 0, 12 and 20 confirmations

#### Scenario: Token transfers are covered
- **WHEN** a webhook is added to a wallet that holds an ERC-20 token Asset
- **THEN** it is added so that it also fires for the wallet's token transfers

#### Scenario: Failed transfers are reported
- **WHEN** a webhook is added to any wallet
- **THEN** it is added so that it also fires for transfers that fail on chain (`listenToFailureStates`)

#### Scenario: Default required confirmations
- **WHEN** the environment sets no required confirmation count
- **THEN** Bitcoin requires 2 confirmations, and ETH, USDT (ERC-20) and USDC (ERC-20) require 12 each

#### Scenario: A required count is overridden
- **WHEN** the environment sets `DEPOSIT_CONFIRMATIONS_BTC` to 3
- **THEN** Bitcoin requires 3 confirmations, and the other Assets keep their defaults

#### Scenario: An invalid required count
- **WHEN** an Asset's required confirmation count is configured empty, or negative
- **THEN** the service refuses to start

#### Scenario: An Asset without a wallet
- **WHEN** no custody vendor wallet is configured for one of the Assets
- **THEN** the service refuses to start
