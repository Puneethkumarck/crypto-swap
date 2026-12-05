## 1. Domain

- [x] 1.1 `RefundAddressOrder` value object and `Exchange.refundAddressOrders`; `Exchange.refundAddressSettable()`, `refundAddressSetWith(order)` (replay / 422) and `setRefundAddress(order)` (event only when waiting); tests in `ExchangeRefundTest` or the Exchange's refund test class, each refused Stage named in the spec
- [x] 1.2 `RefundAddressNotSettableException` (409 `CSW-EXC-0033`), `OperatorActionType.SET_REFUND_ADDRESS`
- [x] 1.3 `ExchangeOperatorCommandHandler.setRefundAddress` (one transaction with the `OperatorAction`, replay, Stage re-check) and `OperatorRefundAddressService` (read, replay, Stage, validation before any transaction); unit tests

## 2. Persistence

- [x] 2.1 `V14__42_add_exchange_refund_address_orders.sql`, entity JSON column and mapper; repository adapter integration test round-trips the orders

## 3. Route

- [x] 3.1 `OpsRoutes.EXCHANGE_REFUND_ADDRESS`, `SetRefundAddressRequest` with its bounds, controller method, error mapping, route-pinning test
- [x] 3.2 Controller integration tests: set before a refund, waiting Exchange refunded (signal scheduled), each refused Stage, invalid address, custody-service unavailable, unknown Exchange, invalid requests (provider), no key, replay, key reused, action write fails (rollback), Guest's form after the operator, audit trail read back

## 4. Business test and docs

- [x] 4.1 Business test: Refund Pending, operator sets the address, refund transfer request to it
- [x] 4.2 `harness.md` exchange-service row, ADR-0009's note on #42 if its wording changes
