# Tasks

## 1. Domain: an Exchange lists its transfers

- [x] 1.1 Add `TransferKind` and `ExchangeTransfer` to `domain.exchange.model.core`, with a test class `ExchangeTransferTest` for its guards (positive amount, withheld in the amount's Asset). Verify the test passes
- [x] 1.2 Add `Exchange.transfers()` (sweep, payout, holding move, then refund or refund from holding) test-first in `ExchangeTest` as a `@Nested` group. Cover: waiting (empty), sweeping (sweep `REQUESTED`, no hash), paid out (sweep then payout `COMPLETED` with withdrawal reference, fee and amount received), payout refused (`FAILED` with reason), refunded (`REFUND` with withheld and hash), and holding moved with a refund requested (`HOLDING_MOVE` then `REFUND_FROM_HOLDING`). Verify the tests pass

## 2. API and view mapping

- [x] 2.1 Add `OpsVenueOrderResponse`, `OpsTransferResponse`, `OpsTransferKind` and `OpsTransferState` to `exchange-service-api`, and add `venueOrders` and `transfers` to `OpsExchangeResponse`. Verify `exchange-service-api` compiles
- [x] 2.2 Map both lists in `OpsExchangeMapper` test-first in `OpsExchangeMapperTest`: a two-order converted, paid-out Exchange (every order and transfer field), a failed order (reason), and a waiting Exchange (empty lists). Extend `OpsExchangeFixtures.exchangeResponseOf` to build both lists. Verify the tests pass
- [x] 2.3 In `OpsExchangeControllerIntegrationTest.ViewTests`, add a test for each view scenario of the spec: orders of a converted Exchange, an order in flight, a failed order, a swept and paid-out Exchange, a sweep in flight, a failed payout, a refund, a holding move with a refund from holding, and a waiting Exchange's empty lists. Verify with `integrationTest --tests` on the class

## 3. Search by any transfer's hash

- [x] 3.1 Add `V19__45_search_transfer_hashes.sql`: four `JSON_TYPE`-guarded stored generated columns with indexes, and `CREATE OR REPLACE VIEW exchange_search_view` selecting them. Map them in `ExchangeSearchViewEntity`, OR the five hash columns in `ExchangeSearchSpecifications`, and extend `OpsExchangeFixtures.searchViewRowOf`. Verify `compileJava` passes
- [x] 3.2 In `OpsExchangeControllerIntegrationTest.SearchTests`, add the transfer-hash search (sweep, payout, holding move and refund hashes, as recorded and in upper case, each listing its own Exchange with the deposit's hash) and the requested sweep not found by `transactionHash=null`. Verify with `integrationTest --tests` on the class

## 4. Business test and docs

- [x] 4.1 In `OpsExchangeBusinessTest`, drive an Exchange to a completed sweep through `ExchangeBusinessTestHelper`, find it by the sweep's hash, and view it with its sweep `COMPLETED`, through `exchange-service-client`. Verify with `businessTest --tests OpsExchangeBusinessTest`
- [x] 4.2 Update the exchange-service row of `docs/agents/harness.md`'s Layout table (#36's clause) to say the view shows Venue Orders and transfers and that the hash search matches any transfer's hash. Verify by `grep -n "transaction hash" docs/agents/harness.md`
- [x] 4.3 Run `make fast` and verify it exits 0

## Workflow follow-up

- Review, learnings and archive follow `/issue-to-pr` steps 4 to 6; `make check` is the gate of step 7.
