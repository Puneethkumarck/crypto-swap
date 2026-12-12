## Why

custody-service can report a drop for a deposit whose return was already sent: we paid out coins we never received. Today exchange-service only logs an ERROR (#39, decision E), so `CUSTODY` keeps a balance custody does not hold. ADR-0031 and #186 added `LOSSES` with write-offs an operator approves; #188 is their first caller.

## What Changes

- A drop of an extra deposit whose return went out (custody-service reported it completed) records a pending write-off for the deposit amount in its Asset: `LOSSES` debit, `CUSTODY` credit, for the Exchange, origin `{exchangeId}:X{hash}:DROPPED`. The drop stays logged at ERROR.
- The same holds when the drop comes first, while the return is in flight, and the return then completes: the write-off is recorded when the completion is applied.
- An unassigned deposit whose return went out is handled the same way, for its Deposit Address, origin `{key}:DROPPED`.
- Nothing is posted until an operator approves the write-off through #186's routes. A repeated drop or result records one write-off (the origin is unique).
- A drop after a return that was only requested is unchanged: custody-service refuses that return (#176), and the record's normal drop Posting applies.
- A business test plays a returned extra deposit that is then dropped, its write-off approved through the Ops Console and its `LOSSES` Posting recorded: also the end-to-end test of #186's approval.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `extra-deposits`: a drop after a return went out records a pending write-off instead of only logging.
- `unassigned-deposits`: the same for a deposit no Exchange holds.
- `write-offs`: the first callers that record a write-off, and the business test of an approval.

## Impact

- exchange-service only: `ExtraDeposit`, `UnassignedDeposit`, `ExchangeCommandHandler.dropExtraDeposit` and `applyExtraDepositTransfer`, `UnassignedDepositDroppedHandler`, `UnassignedDepositReturnSettledHandler`, which publish a `WriteOffDue` event; the outbox (`OutboxEventPublisher`, `ExchangeOutboxHandler`) records the write-off through `WriteOffCommandHandler.record` in its own transaction.
- No new route, topic, table, contract or Workflow change: the drop and the result are applied by handlers, and no Workflow history changes.
- No path under `ledger-service/` or `custody-service/` changes. The change records a loss and sends no funds, so it can merge after its gate.
