## Context

A Guest's Refund Address is taken by `RefundAddressService` and `ExchangeCommandHandler.giveRefundAddress`. In Stage `REFUND_ADDRESS_MISSING` with no address on file, `Exchange.giveRefundAddress` records it and emits `RefundAddressGiven`. The outbox turns that into a signal, and the Workflow requests the refund (#31). A refund is recorded from whatever `refundAddress` is on file when `recordRefund` runs.

The only operator action that changes state today is the return of an unassigned deposit (#44). It is built in layers:
- `UnassignedDepositReturnService` validates with custody-service outside any transaction.
- `UnassignedDepositCommandHandler` locks, changes state and records the `OperatorAction` in one transaction (ADR-0026).
- A list of `ReturnOrder`s keeps every Idempotency-Key.

## Goals / Non-Goals

**Goals:**
- An operator can put a Refund Address on file for an Exchange until its refund is requested.
- An Exchange waiting for an address is then refunded.

**Non-Goals:**
- How the operator checks the Guest owns the deposit (#3, out of scope).
- Revoking credentials (ADR-0009).
- Retrying a refund that failed (#40).

## Decisions

**When the operator may set it.** The address is allowed while it can still be the one a refund goes to: no refund transfer is recorded (`refund == null`), and the Exchange is not in one of these Stages:
- `REFUND_ADDRESS_MISSING` with an address already on file: that refund is being requested now, and replacing the address would race the Workflow;
- `PAYOUT_POSTING_COMPLETED` (Finished) or `EXPIRED`: nothing is ever refunded;
- `REFUND_UNAVAILABLE`: the deposit is no larger than the fee.

This reads the issue's "not allowed once a refund has been sent" as "once a refund is requested". A transfer cannot be recalled once custody-service has it, so that is the last point where a new address takes effect.
- *Alternative*: only in `REFUND_ADDRESS_MISSING`. Rejected: #43's comment relies on the operator putting an address on file earlier, so a leaked link cannot redirect a later refund.

**What it does to the Exchange.** `Exchange.setRefundAddress(order)` sets `refundAddress` and appends the order to `refundAddressOrders`.
- In `REFUND_ADDRESS_MISSING` with no address on file, it emits `RefundAddressGiven`, so the existing outbox signal and Workflow path refund it, unchanged.
- In any other allowed Stage there is no Stage change and no event. The refund steps already read the address on file.
- The Guest's `refundAddressKey` is cleared with the Guest's address it named. A Guest's retry after the operator's change is then a new request, refused with 409 as too late, rather than a mismatched replay answered 422.
- The refund Activity reads the Exchange outside a transaction, so an operator's address can arrive between its read (none on file) and its move to `REFUND_ADDRESS_MISSING`, where no signal would ever come. `stopWithoutRefundAddress` re-checks the address in its transaction and throws `ConcurrentChangeException`, which is retried, so the Activity reads again and requests the refund to it.

**Layers, after #44.** `OperatorRefundAddressService` does the following before any transaction:
1. reads the Exchange (404);
2. answers a replay as it is;
3. refuses a Stage that takes no address (409);
4. validates the address for `pair().send()` with `AddressValidator` (400 or 503).

`ExchangeOperatorCommandHandler.setRefundAddress` (apart from `ExchangeCommandHandler`, whose constructor many tests call) then does the rest in one `@Transactional`:
- re-reads the Exchange;
- checks the replay and the Stage again;
- saves it (its version settles a race with the Workflow or a Guest);
- publishes the event, if any;
- saves `OperatorAction.record(operator, SET_REFUND_ADDRESS, EXCHANGE/{exchangeId}, reason, clock)`.

A version conflict answers 409 `CSW-EXC-0022`, as other concurrent changes do.

**Idempotency.** A `RefundAddressOrder(idempotencyKey, refundAddress, reason)` list is kept in JSON column `refund_address_orders`, every attempt's key included, as `ReturnOrder` is.
- The same key with the same address and reason is a replay. The same key with another address or reason gets `IdempotencyException` (422 `CSW-EXC-0018`).
- The operator's name is not stored in the order. The audit trail holds it, and an operator identity is personal data that is not logged.
- *Alternative*: look up the operator action. Rejected: it has no key.

**Route and errors.** The route is `POST /ops/v1/exchanges/{exchangeId}/refund-address`.
- The body is `SetRefundAddressRequest(refundAddress, reason)`. Its bounds are those of the return: 1 to 128 and 1 to 255 characters, not blank, well-formed Unicode, and no whitespace in the address.
- The `Idempotency-Key` comes from `@OperatorIdempotencyKeyHeader`.
- The answer is `OpsExchangeResponse`, through the existing ops mapper.
- New `RefundAddressNotSettableException` maps to 409 `CSW-EXC-0033`, "Exchange {id} takes no Refund Address now".
- An invalid address reuses `InvalidAddressException` with role `REFUND` (400 `CSW-EXC-0016`).
- The route is listed in the route-pinning test.

## Risks / Trade-offs

- [The refund this triggers sends funds] → It is the same path as #31's Guest form. The action needs an operator key and a reason, and it is audited.
- [An operator replaces a valid Guest address by mistake] → The audit trail records who, why and when. A second set is allowed until the refund is requested.
- [A race with the Workflow entering a refund Stage] → The handler re-checks the Stage under the row's version. A refund recorded first makes the set fail with 409.

## Migration Plan

`V14__42_add_exchange_refund_address_orders.sql` adds a nullable JSON column, which reads as an empty list. Rolling back means dropping the column.
