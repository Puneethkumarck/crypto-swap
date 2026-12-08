## MODIFIED Requirements

### Requirement: A business rule reads from names
Where a comment would have explained a business rule, the code SHALL say it with the name of a method, variable or constant, as `Exchange.refundAddressSettable()` does, because Java sources carry no explanatory comments. Such a refactor SHALL change no behaviour and no public method.

#### Scenario: Rules of exchange-service's core classes
- **WHEN** exchange-service's `Exchange`, `ExchangeCommandHandler`, `ExchangeWorkflowImpl`, `ExchangeWorkflowSignals` and `UnassignedDeposit` are read beside the comments #149 deleted from them
- **THEN** every business rule one of those comments stated reads from a method, variable or constant name

#### Scenario: Rules of venue-service's core classes
- **WHEN** venue-service's `VenueOrder`, `Withdrawal`, `WithdrawalService` and `WithdrawalCommandHandler` are read beside the comments #149 deleted from them
- **THEN** every business rule one of those comments stated reads from a method, variable or constant name

#### Scenario: Rules of custody-service's core classes
- **WHEN** custody-service's `Transfer`, `TransferCommandHandler`, `TransferService`, `Wallet` and `Deposit` are read beside the comments #149 deleted from them
- **THEN** every business rule one of those comments stated reads from a method, variable or constant name

#### Scenario: Rules of ledger-service's core classes
- **WHEN** ledger-service's `Account` is read beside the comments #149 deleted from it
- **THEN** every business rule one of those comments stated reads from a method, variable or constant name

#### Scenario: Behaviour unchanged
- **WHEN** those classes are refactored for their names
- **THEN** the unit, integration, Workflow and business tests pass with no change to any test source, and no public method is added, removed or renamed
