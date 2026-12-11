# Spec Delta

## REMOVED Requirements

### Requirement: Deposits that do not fit the Exchange change nothing yet
**Reason**: #39 gives such deposits a record of their own instead of a log line.
**Migration**: A deposit in another Asset, or a same-Asset transfer once the Exchange's deposit is confirmed, is an extra deposit (`extra-deposits`). A second transfer seen while the deposit confirms stays a candidate, applied when a drop returns the Exchange to Waiting, and becomes an extra deposit when the deposit is confirmed.
