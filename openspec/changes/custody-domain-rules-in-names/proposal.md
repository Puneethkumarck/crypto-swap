## Why

#151 asks for the business rules whose comments #149 deleted to read from names, one pull request per service. exchange-service (#157) and venue-service (#158) are done. This change does custody-service.

## What Changes

- In custody-service's `Transfer`, `TransferCommandHandler`, `TransferService`, `Wallet` and `Deposit`, each rule a deleted comment stated, and that the names do not already say, reads from a private method, a named local, a constant or a renamed private member.
- No behaviour change, no public method change, no comment and no test change. Because the change is under `custody-service/`, its pull request waits for a human merge.

## Capabilities

### New Capabilities
<!-- none -->

### Modified Capabilities
- `build-harness`: "A business rule reads from names" gains custody-service's classes.

## Impact

- custody-service main sources: the five classes above. No contracts, migrations or configuration.
