## Why

#149 (PR #150) deleted every explanatory comment from the Java sources and enforced their absence in Checkstyle. In the domain classes, the command handler and the Workflow, many of those comments stated business rules: why a Stage is excluded, when a refund may be requested, what an Activity decides from the record. Those rules now live only in git history. #151 asks for the code to state them with names, one pull request per service, exchange-service first.

## What Changes

- In exchange-service's `Exchange`, `ExchangeCommandHandler`, `ExchangeWorkflowImpl`, `ExchangeWorkflowSignals` and `UnassignedDeposit`, each business rule that a comment deleted by #149 stated, and that the names do not already say, is extracted into a named private method, variable or constant, or a name is changed so the rule reads from it.
- No behaviour changes. No public method is added, removed or renamed, and no comment is added. The Checkstyle rule stays as it is.
- custody-service, venue-service and ledger-service follow in their own pull requests under #151.

## Capabilities

### New Capabilities
<!-- none -->

### Modified Capabilities
- `build-harness`: the requirement that Java sources carry no explanatory comments now also says where an explanation goes instead: into names.

## Impact

- exchange-service main sources: the five classes listed above. No test changes, contracts, migrations or configuration.
