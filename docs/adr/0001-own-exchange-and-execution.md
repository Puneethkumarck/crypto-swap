# We run our own exchange and execution

crypto-swap is the operator of record: we hold Guest deposits, execute trades on Venues and pay out, so custody, AML screening, KYC and refunds are our obligations. We chose this over reselling an existing swap service's partner API (which would leave all of that with that service) and over executing through a third-party trade-execution platform; we build execution from scratch and borrow only common patterns (a Venue interface, an outbox, idempotent references).

## Considered Options

- **Partner front end for an existing swap service**: least to build, but no control over liquidity, rates or the Exchange lifecycle.
- **Execute through a third-party trade-execution platform**: reuses routing and Venue connections, but couples us to someone else's infrastructure and to a model that starts from a balance already on the Venue.
