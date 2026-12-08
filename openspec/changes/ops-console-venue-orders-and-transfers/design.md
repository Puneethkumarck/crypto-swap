# Design

## Context

The Exchange aggregate already holds its own copy of each request it made after the deposit: `sweep` (`SweepTransfer`), `venueOrders` (`List<VenueOrder>`), `payout` (`PayoutTransfer`), `refund` (`RefundTransfer`, which is also the refund from the holding wallet once `holdingMove` is set) and `holdingMove` (`HoldingMove`). Each is stored in its own JSON column on `exchange`. The Ops view (`OpsExchangeController` → `OpsExchangeMapper.toResponse(Exchange)`) loads the whole Exchange, so it can map these copies without another read. The search reads `exchange_search_view`, and the deposit's hash comes from a stored generated column, `deposit_transaction_hash` (V4).

## Goals / Non-Goals

**Goals:**
- The view lists Venue Orders and transfers as the specs say, from the aggregate the route already loads.
- The search matches every transfer's hash through indexed columns of the view, as it matches the deposit's.

**Non-Goals:**
- Reading venue-service's or custody-service's own records: the issue asks for exchange-service's copies.
- Showing the hash of a later transfer, or of a cooldown deposit (#140), in the search entry: the entry keeps the deposit's hash as the spec says. Only the filter widens.
- A website Ops Console: the routes answer JSON only, as for #36.

## Decisions

1. **The domain lists the transfers.** `Exchange.transfers()` returns `List<ExchangeTransfer>`. `ExchangeTransfer` is a new value record in `domain.exchange.model.core`, with its kind (`TransferKind` enum: `SWEEP`, `PAYOUT`, `HOLDING_MOVE`, `REFUND`, `REFUND_FROM_HOLDING`), reference, amount, nullable withheld, nullable destination, `TransferState`, nullable hash, nullable network fee, nullable Venue withdrawal reference, nullable amount received and nullable failure reason. Each existing transfer record gets a `toTransfer()` (or the Exchange builds the list) in the fixed order sweep, payout, move, refund. A refund is `REFUND_FROM_HOLDING` when `holdingMove` is set, which is the rule `Exchange` already uses for the refund Stage (`HOLDING_REFUND_TRIGGERED`).
   - *Why not in the mapper:* which refund is which is a domain rule, and PIT covers the domain.
   - *Alternative:* four lists in the response, one per kind. Rejected, because the issue asks for "transfers" as one list, and an operator reads one timeline.
2. **API records.** `OpsExchangeResponse` gains `List<OpsVenueOrderResponse> venueOrders` and `List<OpsTransferResponse> transfers` after `deposit`. The new records use `CryptoAmountResponse` for every amount and the API `Asset` for the Asset to receive. Their states use new API enums `OpsTransferKind` and `OpsTransferState` (with `REQUESTED`, `COMPLETED`, `FAILED`), which `OpsVenueOrderResponse` also uses, since the domain's `VenueOrderState` has the same three values. MapStruct maps by name. `exchangeServiceApiBaselineVersion` is empty, so japicmp has no baseline to compare the changed record against.
3. **Search columns.** Migration `V19__45_search_transfer_hashes.sql` adds four stored generated columns (`sweep_transaction_hash`, `payout_transaction_hash`, `refund_transaction_hash`, `holding_move_transaction_hash`), each indexed, with the collation of `deposit_transaction_hash`. Each is defined as `CASE WHEN JSON_TYPE(col -> '$.transactionHash') = 'STRING' THEN LEFT(col ->> '$.transactionHash', 128) END`. The guard matters: Jackson writes a missing hash as JSON `null`, and `->>` reads that as the text `null`, which a search for `null` would then match. The migration then runs `CREATE OR REPLACE VIEW exchange_search_view` with the four columns added. `ExchangeSearchViewEntity` maps them, and `ExchangeSearchSpecifications` ORs the five hash columns.
   - *Alternative:* a `JSON_SEARCH` or `LIKE` over the JSON. Rejected: it cannot use an index, and #36 chose indexed columns.
   - *Alternative:* a child table of hashes. Rejected as more than needed: each Exchange has at most one transfer of each kind, and Venue Orders have no on-chain hash.
4. **Tests follow the Testing standard:** a domain test of `transfers()` for each lifecycle fixture (sweeping, paid out, payout refused, refunded, holding move with a refund from holding, waiting), `OpsExchangeMapperTest` for both lists, `ExchangeRepositoryAdapterIntegrationTest` (or the search's repository test) for each hash column and the `null` text, `OpsExchangeControllerIntegrationTest` `ViewTests` and `SearchTests` for the scenarios, and `OpsExchangeBusinessTest` for a swept Exchange found by its sweep's hash and viewed with its sweep. Expected responses are built in `OpsExchangeFixtures.exchangeResponseOf` from the Exchange, extended for both lists.

## Risks / Trade-offs

- [The generated columns rewrite `exchange` once (STORED)] → acceptable before launch, as V4 judged for the deposit hash.
- [`CREATE OR REPLACE VIEW` must keep every column #36's view had, or the entity fails] → the migration lists the whole select. The search and view integration tests run against the migrated schema.
- [A JSON `null` hash read as the text `null`] → guarded by `JSON_TYPE`, and tested with a requested sweep and a search for `null`.
