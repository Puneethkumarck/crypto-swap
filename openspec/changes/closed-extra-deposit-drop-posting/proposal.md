# Proposal

## Why

An operator can close a posted extra deposit (`CLOSED`). The close posts nothing, and it ends the record's Workflow. If custody-service later reports the transfer dropped, exchange-service records the drop and logs at ERROR, but requests no reversing Posting. `OWED_TO_GUESTS` and `CUSTODY` then keep a balance for coins that are gone (#181).

## What Changes

Decided on #181, 2026-12-11: a fact custody reports always reaches the Ledger, even after an operator close. The ERROR line stays for review, and the work runs from an event handler because the Workflow has ended.

- **A drop of a closed record requests the reversal.** The drop handler moves a `CLOSED` record to `DROP_POSTING_TRIGGERED` and requests the same drop Posting a posted record gets (`OWED_TO_GUESTS` debit, `CUSTODY` credit, `…:DROPPED:1`). A repeated drop changes nothing, so it posts once. The ERROR line stays, reworded to say the deposit Posting is being reversed.
- **Its result is applied without a Workflow.** A Posting result for a record that was closed is applied by the Posting-result handler in one transaction (recorded: `DROP_POSTING_COMPLETED`; refused: `DROP_POSTING_FAILED`, logged at ERROR). It is no longer logged and dropped.
- **A refused or unanswered reversal is retried by an operator.** `POST /ops/v1/exchanges/{exchangeId}/extra-deposits/{depositId}/retry` is offered from `DROP_POSTING_FAILED` as for any record, and, with no Workflow timer, also while the reversal awaits its result (the same reference is requested again). For a closed record it is carried out in the same transaction as its `RETRY_EXTRA_DEPOSIT_STEP` action, under the next numbered reference (`…:DROPPED:2`).
- **Nothing changes for the Exchange or the Guest.** A record that was closed stays settled for the Exchange: it counts as open for no Verifying overlay, keeps no Deposit Address, holds no review, and does not restart the cooldown again.
- **The Ops Console shows it.** The extra deposit in the Ops view gives the drop's status and `droppedAt`, offers the retry when the reversal is refused, and says the record was closed by an operator (`closed`).

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `extra-deposits`: a drop after an operator close requests the reversing Posting, applied and retried without the record's Workflow.

## Impact

- exchange-service domain: `ExtraDeposit` (a transition from `CLOSED`, the drop and settled rules for a closed record), `Exchange`, `ExchangeCommandHandler`, `ExchangeOperatorCommandHandler`, `ExtraDepositResults`.
- exchange-service-api: `OpsExtraDepositResponse` gains `closed`.
- No Workflow, Activity or migration changes: the record's columns already hold its status history and `droppedAt`.
