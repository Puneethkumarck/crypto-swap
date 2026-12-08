## Why

#151 asks for the business rules whose comments #149 deleted to read from names, one pull request per service. exchange-service (#157), venue-service (#158) and custody-service (#159, #162) are done. This change does ledger-service, the last one.

## What Changes

- In ledger-service's `Account`, the rule the deleted comments stated, and that the names do not already say, reads from names: an account's normal side is the side on which its balance is positive, and it follows from what the account counts. What we hold and what we pay is debit-normal; what we earn and what we owe is credit-normal.
- No behaviour change, no public method change, no comment and no test change.

## Capabilities

### New Capabilities
<!-- none -->

### Modified Capabilities
- `build-harness`: "A business rule reads from names" gains ledger-service's `Account`.

## Impact

- ledger-service main sources: `Account`. No contracts, migrations or configuration.
