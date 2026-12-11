# Proposal

## Why

Several steps before the sweep end the Exchange Workflow, or leave it waiting for good, with no operator action. These are marked `TODO(#167)` in `ExchangeWorkflowImpl`. The coins are still at the Deposit Address, so the Exchange is stuck in Confirming, Exchanging, Failed or Refund Pending with nothing anyone can do. #135 adds one more stop: a late Refund Address held in `HOLDING_MOVE_FAILED` can be neither released, refused nor replaced, so the Guest reads `ADDRESS_HELD` forever. #40 gave the stops after the sweep an operator's retry and return. This change gives the same to the stops before it, as decided on #167 on 2026-12-10 and 2026-12-11.

## What Changes

- An operator's `RETRY` through `POST /ops/v1/exchanges/{exchangeId}/recovery` is offered in these Stages:
  - `DEPOSIT_POSTING_FAILED`
  - `DEPOSIT_SCREENING_FAILED`
  - `SWEEP_FAILED`
  - `HOLDING_MOVE_FAILED`
  - `REFUND_FAILED`
  - `REFUND_POSTING_FAILED`

  The Workflow waits there for the late result or the order. It no longer ends.
- The reference rule of #40 and #121 applies to these retries:
  - A step that timed out is requested again under the same reference.
  - A step that was refused or failed is requested under the next numbered reference (`…:2`, `…:3`).
  - A step that was never requested (a fee read or a limits read failed for good) is requested again from its start.
- A new action, `REFUND`, sends the deposit back from custody to the Refund Address, as #30's refund does. It is offered in `SWEEP_FAILED` once the sweep has failed or was never requested. With no Refund Address on file, the Exchange waits in `REFUND_ADDRESS_MISSING` and then goes on to the holding wallet, as any refund does. #183 (screening of the Refund Address) has not landed, so no screening applies.
- In `HOLDING_MOVE_FAILED`, an operator can release or refuse a held Refund Address, or set one:
  - A released or set address is refunded straight from the Deposit Address once the move has failed or was never requested. While the move still has no result, the refund waits for that result.
  - A refused address leaves the Exchange waiting for the retry of the move.
- A refused or timed-out refund Posting starts the Deposit Address cooldown, as before. The Workflow then stays open for the late result or the operator's retry of the Posting.
- Each order is recorded in the operator audit trail. A retry is recorded as `RETRY_STEP`, and the new refund as `REFUND_FROM_CUSTODY`.
- The recorded Workflow histories are recorded again, and a scenario that reaches a stop before the sweep is added (ADR-0030).

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `exchange-operator-recovery`:
  - the stops before the sweep now wait for an operator;
  - which orders are offered there, and the `REFUND` action;
  - the references a retry uses at each stop;
  - business tests.
- `exchange-deposit`: a refused deposit Posting waits for an operator's retry.
- `exchange-sweep`: a sweep that could not be requested waits for an operator instead of ending the Workflow.
- `exchange-refund`: a limits read, a fee read or a refund that failed for good waits for an operator instead of ending the Workflow; a refused refund Posting is retried by the operator.
- `unclaimed-funds`:
  - a move that could not be requested or failed waits for an operator;
  - in `HOLDING_MOVE_FAILED`, a held address can be released or refused, and an operator's address can be set.

## Impact

- Code is in exchange-service only:
  - `Exchange` (transitions, attempt numbers, offers, refund from the Deposit Address after a failed move);
  - `ExchangeCommandHandler.carryOutRecovery`;
  - `ExchangeOperatorCommandHandler`;
  - `ExchangeWorkflowImpl` and `RecoveryActivities`;
  - the transfer JSON mapping (a Flyway migration is needed only if a column is added);
  - `exchange-service-api` (`RecoveryAction.REFUND`, `OperatorActionType.REFUND_FROM_CUSTODY`).
- Nothing under `ledger-service/` or `custody-service/` changes. The change sends funds out (refunds), so the pull request waits for a human (`/issue-to-pr` step 8.3).
- The Workflow histories under `src/test/resources/workflow-histories/` are recorded again, and the pull request says so.
