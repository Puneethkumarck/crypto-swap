## 1. Domain

- [ ] 1.1 `HeldRefundAddressOutcome` (`RELEASE`, `REFUSE`) and `HeldRefundAddressOrder(idempotencyKey, outcome, refundAddress, reason)` with null guards, each with a unit test of its guards; `HeldRefundAddressNotOpenException.of(exchangeId)`, `IdempotencyException.heldRefundAddressKeyReused(key)`
- [ ] 1.2 `Exchange`: `heldRefundAddressOrders` component (copied, `List.of()` at creation); a Guest's address in the holding Stages is held with no event; `awaitsRefundAddress()` false while one is held there; `setRefundAddress` tells the Workflow when it replaces a held address in a holding Stage. Verify: `ExchangeTest` per holding Stage (held, no event; second address refused; replay; operator set over held emits `RefundAddressGiven`; `REFUND_ADDRESS_MISSING` unchanged), and existing #34 tests rewritten to the hold
- [ ] 1.3 `Exchange.heldRefundAddressDecidedWith(order)` (replay / 422) and `decideHeldRefundAddress(order)` (`RELEASE` → Refund Address, `RefundAddressGiven`; `REFUSE` → held and key cleared, no event; 409 when nothing held in a holding Stage or another address held). Verify: `ExchangeTest` nested group, with every non-holding Stage refused (parameterized)
- [ ] 1.4 `ExchangeOperatorCommandHandler.decideHeldRefundAddress`: replay, change, save, publish, `OperatorAction.keyed` with `RELEASE_HELD_REFUND_ADDRESS` / `REFUSE_HELD_REFUND_ADDRESS` (both `OperatorActionType` enums), log without the address. Verify: `ExchangeOperatorCommandHandlerTest` nested group (write, answer, replay writes nothing, 422, 409, not found); `ExchangeCommandHandlerTest` hold logs the ERROR line

## 2. Persistence

- [ ] 2.1 Flyway `V22__135_add_exchange_held_refund_address_orders.sql` and the entity/mapper JSON column. Verify: `ExchangeRepositoryAdapterIntegrationTest` reads back a held address and both decisions in order

## 3. Ops Console route

- [ ] 3.1 `OpsRoutes.EXCHANGE_HELD_REFUND_ADDRESS`, `HeldRefundAddressDecisionRequest` (+ `-api` `HeldRefundAddressOutcome`), `-client` method, `ErrorCodes.HELD_REFUND_ADDRESS_NOT_OPEN` (0039) in `GlobalExceptionHandler`, mapper, controller; `OpsExchangeResponse.heldRefundAddress`. Verify: request validation test with an invalid-request provider in test fixtures; mapper test; `RouteAdmissionIntegrationTest` pins the route
- [ ] 3.2 `OpsExchangeControllerIntegrationTest` nested group: release (outbox signal), refuse (guest read `NO_REFUND_ADDRESS`), re-give after refuse held again, replay (one action), 422, 409 another address, 409 per non-holding Stage, 400s, 401, 404, audit write fails rolls back, read-back through operator-actions, view shows `heldRefundAddress`; guest route integration test answers `ADDRESS_HELD` after the move

## 4. Business tests and docs

- [ ] 4.1 `HoldingWalletBusinessTest`: the later claim is held, then released through the client and refunded; a late address refused waits again with no `REFUND_FROM_HOLDING`; a release of an address no longer held answers 409 `CSW-EXC-0039`. Verify: the class passes alone
- [ ] 4.2 ADR-0009 paragraph says the late-address check is built (#135); `docs/agents/harness.md` exchange-service row names the route. Verify: read the diff
- [ ] 4.3 `make fast` exits 0
