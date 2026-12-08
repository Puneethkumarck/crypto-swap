# Proposal

## Why

Once an Exchange's deposit is swept, an operator looking at it in the Ops Console (#36) sees only its Stage, Stage history and deposit, so it cannot tell where its coins are: on the Venue, in a Venue Order, paid out, refunded or in the holding wallet. A Guest who quotes a payout or refund hash cannot be found either, since the search matches only the deposit's hash. exchange-service already keeps its own copy of every Venue Order and transfer it requested (#24, #26, #28, #30, #34); this change shows them.

## What Changes

- `GET /ops/v1/exchanges/{exchangeId}` also answers the Exchange's Venue Orders, in the order requested, from the Exchange's own copies: number, reference, amount sent to the order, Asset to receive, state, and once settled the Venue's order reference, the amounts sold, left unfilled and still tradable, the proceeds and the Venue fee, or the reason it failed.
- It also answers the Exchange's transfers in the order they were requested (sweep, payout, move to the holding wallet, refund or refund from the holding wallet), each with its kind, reference, amount, the amount withheld for the network fee where one was, its destination where it has one, its state, and once reported its transaction hash and network fee; a payout also has the Venue's withdrawal reference, the amount the Guest received and the reason it failed.
- `GET /ops/v1/exchanges?transactionHash=` matches the hash of any of the Exchange's transfers as well as its deposit's, whole and ignoring letter case, read from the search view as before.
- `OpsExchangeResponse` in `exchange-service-api` gains two lists. Nothing has been published from the module, so japicmp has no baseline to compare against.

No other service changes, and nothing sends funds. The pull request can merge after `make check` (it touches neither `ledger-service/` nor `custody-service/`).

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `ops-console-exchanges`: the view of one Exchange adds its Venue Orders and transfers, and the search by transaction hash matches every transfer's hash.

## Impact

- `exchange-service-api`: `OpsExchangeResponse` gains `venueOrders` and `transfers`; new records `OpsVenueOrderResponse` and `OpsTransferResponse` and enums `OpsTransferKind` and `OpsTransferState` are added.
- exchange-service: the domain lists an Exchange's transfers; the Ops mapper maps both lists; a Flyway migration (`V19__45_...`) adds stored generated columns for the sweep's, payout's, refund's and holding move's hashes with indexes, and replaces `exchange_search_view` to select them; the search specification matches any of them.
- Tests: domain, mapper, repository and controller integration tests, and a business test that finds a swept Exchange by its sweep's hash and views its transfer.
- `docs/agents/harness.md`: the exchange-service row of the Layout table describes the view and search.
