## Why

#151 asks for the business rules whose comments #149 deleted to read from names, one pull request per service. exchange-service is done (#157). This change does venue-service.

## What Changes

- In venue-service's `VenueOrder`, `Withdrawal`, `WithdrawalService` and `WithdrawalCommandHandler`, each rule a deleted comment stated, and that the names do not already say, reads from a private method, a named local, a constant or a renamed private member.
- No behaviour change, no public method change, no comment and no test change.

## Capabilities

### New Capabilities
<!-- none -->

### Modified Capabilities
- `build-harness`: "A business rule reads from names" gains venue-service's classes.

## Impact

- venue-service main sources: the four classes above. No contracts, migrations or configuration.
