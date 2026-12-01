# transfer-webhook-registration Specification

## Purpose

custody-service makes sure the custody vendor holds one transfer webhook per confirmation threshold on each wallet, pointing at our webhook route, so every deposit is reported when first seen and again when it reaches its Asset's required confirmations.

## Requirements

### Requirement: Each wallet has a transfer webhook per confirmation threshold
After start-up custody-service SHALL ensure that each custody vendor wallet it is configured with has a transfer webhook calling `POST /webhooks/bitgo/transfers` at our configured public base URL for each threshold the wallet needs: 0 and the required confirmation count of every Asset the wallet holds, each threshold once.

#### Scenario: No webhooks registered yet
- **WHEN** the vendor lists no webhooks on the Bitcoin wallet, Bitcoin requires 2 confirmations, and the service starts
- **THEN** one transfer webhook with 0 confirmations and one with 2 confirmations are added to the Bitcoin wallet, both calling our transfer webhook route

#### Scenario: Assets sharing a wallet share its webhooks
- **WHEN** ETH, USDT and USDC share one Ethereum wallet, each requires 12 confirmations, and the wallet has no webhooks
- **THEN** exactly two webhooks are added to that wallet, at 0 and 12 confirmations

#### Scenario: Assets sharing a wallet with different counts
- **WHEN** ETH requires 12 confirmations and USDT, on the same wallet, requires 20
- **THEN** the wallet needs webhooks at 0, 12 and 20 confirmations

#### Scenario: Token transfers are covered
- **WHEN** a webhook is added to a wallet that holds an ERC-20 token Asset
- **THEN** it is added so that it also fires for the wallet's token transfers

#### Scenario: Default required confirmations
- **WHEN** the environment sets no required confirmation count
- **THEN** Bitcoin requires 2 confirmations, and ETH, USDT (ERC-20) and USDC (ERC-20) require 12 each

#### Scenario: A required count is overridden
- **WHEN** the environment sets `DEPOSIT_CONFIRMATIONS_BTC` to 3
- **THEN** Bitcoin requires 3 confirmations, and the other Assets keep their defaults

#### Scenario: An invalid required count
- **WHEN** an Asset's required confirmation count is configured empty, or negative
- **THEN** the service refuses to start

### Requirement: Reconciliation is idempotent
custody-service SHALL leave alone an existing active transfer webhook that calls our route with a needed threshold (and covers tokens where the wallet holds one), and SHALL add nothing when every needed webhook already exists.

#### Scenario: Matching webhooks exist
- **WHEN** the wallet already lists active transfer webhooks calling our route at every needed threshold
- **THEN** no webhook is added

#### Scenario: Running twice
- **WHEN** the reconciliation runs once against a wallet with no webhooks, and then again after the vendor lists the webhooks it added
- **THEN** the second run adds nothing

#### Scenario: Webhooks that are not ours
- **WHEN** the wallet lists a transfer webhook calling another URL, or a webhook of another type calling our route, at a needed threshold
- **THEN** it does not count as ours: the threshold's webhook is still added, and the other webhook is neither reported nor removed

### Requirement: Drift is reported, not removed
custody-service SHALL report at WARN, with the wallet and threshold, a transfer webhook calling our route whose threshold is no longer needed, or one at a needed threshold that cannot deliver (suspended by the vendor, or not covering a token wallet's tokens), and SHALL never remove a webhook. A needed threshold with no usable webhook SHALL get a new one.

#### Scenario: Threshold no longer configured
- **WHEN** the wallet lists a transfer webhook calling our route at 6 confirmations and the wallet's thresholds are 0 and 2
- **THEN** it is logged at WARN, it is not removed, and only the missing thresholds are added

#### Scenario: Suspended webhook
- **WHEN** the wallet's only webhook at a needed threshold calling our route is suspended
- **THEN** it is logged at WARN and a new webhook at that threshold is added

### Requirement: Start-up does not wait for the vendor
custody-service SHALL start and serve requests whatever the vendor answers, run the reconciliation off the start-up path, and retry it with backoff up to a configured number of attempts, each attempt listing again before adding anything.

#### Scenario: Vendor unavailable at start-up
- **WHEN** the vendor answers 503 to the first webhook listing after start-up and later recovers
- **THEN** the service has started, and a later attempt adds the missing webhooks

#### Scenario: A failed add is not repeated blindly
- **WHEN** an attempt fails while adding a webhook
- **THEN** the next attempt lists the wallet's webhooks again and adds only those still missing

### Requirement: A failed reconciliation raises an alert
custody-service SHALL log each failed attempt at ERROR, and when every attempt has failed SHALL log that at ERROR and report it through the `transfer.webhooks.reconciliation.failed` gauge, which reads 1 from then until the service restarts and 0 otherwise.

#### Scenario: Every attempt fails
- **WHEN** the vendor is unavailable for every attempt
- **THEN** the attempts stop at the configured maximum, the failure is logged at ERROR and the gauge reads 1

#### Scenario: Reconciliation succeeds
- **WHEN** an attempt reconciles every wallet
- **THEN** no further attempt is made and the gauge reads 0
