# Proposal

## Why

Once a deposit has been swept to the Venue, a failed or timed-out step stops the Exchange, but the Workflow then either ends at a `TODO(#40)` or waits only for a late result. No operator action exists to move the Exchange on or to give the deposit back (#40, parent #3). The decisions on #40 (2026-12-10) settle how it is to be done.

## What Changes

- **The Workflow waits for an operator at every stop after the sweep.** The stops are:
  - the Venue credit (`VENUE_CREDIT_FAILED`);
  - the sweep Posting (`SWEEP_POSTING_FAILED`);
  - a Venue Order, including the order cap (`VENUE_ORDER_FAILED`);
  - a Venue Order's Posting (`VENUE_ORDER_POSTING_FAILED`);
  - the payout (`PAYOUT_FAILED`).

  A stop comes from a refused or failed result, or from a timeout. After a timeout, the late result is still applied if it comes first (ADR-0024). The Guest keeps seeing Exchanging or Sending, now with a notice that the Exchange is taking longer than usual and their funds are safe.
- **An Ops Console route takes an operator's recovery order for an Exchange**, with a reason and an `Idempotency-Key`. The order is either retry or return. It is saved with its operator action (ADR-0026), and an outbox entry signals the Workflow.
- **Retry** sends the stopped step again:
  - after a timeout, under the same reference, because the request may have landed;
  - after a refusal or failure, under a new numbered reference (`…:SWEEP_POSTING_TRIGGERED:2`, `…:PAYOUT_TRIGGERED:2`).

  A Venue Order's retry after its failure, or at the cap, is the next order number. A late refusal or failure that arrives after a timeout counts as the cause, so the retry still gets a new reference.
- **Return** withdraws the deposit from the Venue to the Refund Address in the send Asset, with no Margin taken (`venue-withdraw-commands`, `…:VENUE_RETURN_TRIGGERED`). It is offered only when three things hold:
  - the sweep's Posting is recorded;
  - every Venue Order has a result;
  - no order sold anything.

  Status Failed is reached only then, and Refunded once the withdrawal completes. The withdrawal and its Posting are steps with timeouts. The Posting copies the payout's three legs. A failed or timed-out return withdrawal stops for an operator's retry.
- **A return with no Refund Address waits in Refund Pending**, with the coins left on the Venue and no move to the holding wallet:
  - an address an operator sets (#42) requests the return at once;
  - a Guest's address is kept apart and waits for the operator's release (a return order). Meanwhile the guest read's refund state says it is being checked.
- **ADR-0024's retry sentence** is amended with the timeout/refusal rule shared with #121.
- **The pre-sweep `TODO(#40)` stops are repointed to #167.**

## Capabilities

### New Capabilities

- `exchange-operator-recovery`: how an Exchange stopped after the sweep waits for an operator, and how the operator's retry and return orders move it on. It covers the references a retry uses, the return from the Venue with its Posting, and a return that waits for a Refund Address.

### Modified Capabilities

- `operator-audit-trail`: two new operator actions recorded against the Exchange.
- `ops-console-exchanges`: the Exchange view and the hash search cover the return from the Venue.
- `exchange-status-page`: a delayed Exchanging or Sending Exchange says its funds are safe. A returned deposit gives its reason, and a held Refund Address says it is being checked.

## Impact

- **exchange-service, domain:**
  - New Stages for the return: `VENUE_RETURN_ADDRESS_MISSING`, `VENUE_RETURN_TRIGGERED`, `VENUE_RETURN_COMPLETED`, `VENUE_RETURN_FAILED` and `VENUE_RETURN_POSTING_*`, with transitions, and retry transitions from each stop back to its request.
  - Recovery orders, the return transfer, the refused Posting references and the held Guest address, all on the Exchange.
  - A new refund reason, `EXCHANGE_FAILED`.
- **exchange-service, Workflow:**
  - Every in-scope stop waits for a late result or an operator's order.
  - A new signal and the return path.
  - Recorded histories re-recorded, and new ones reaching a retry and a return (ADR-0030).
- **exchange-service, persistence:** one migration for the new JSON columns, and the hash search over the return.
- **exchange-service, API:**
  - the ops route `POST /ops/v1/exchanges/{exchangeId}/recovery`;
  - new values in `ExchangeStage`, `OperatorActionType`, `OpsTransferKind`, `FailedReason` and `RefundState`;
  - error code `CSW-EXC-0037`.

  The committed OpenAPI document and the website's generated client change.
- **website:** the delayed notice, the `EXCHANGE_FAILED` reason and the held-address notice.
- **Docs:**
  - ADR-0024;
  - `harness.md`'s exchange-service row;
  - the `TODO(#40)` comments that move to #167.
- **venue-service, ledger-service, custody-service:** no change.
- **Funds:** the return sends a deposit out, so the pull request waits for a human merge (`/issue-to-pr` step 8.3).
