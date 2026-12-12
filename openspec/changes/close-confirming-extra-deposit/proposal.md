# Proposal

## Why

An extra deposit that never confirms and is never reported dropped stays in `CONFIRMING` for good (#179). It keeps the Exchange reading Verifying, and at the cooldown's end it holds the Deposit Address forever. An operator has no action for it: retry needs a refusal or a timeout, and close needs a posted record. The owner decided on 2026-12-11 and 2026-12-12 (option 3): close from `CONFIRMING` once the cooldown has ended, and handle a late confirmation or drop on the closed record without its Workflow. How a reopened record is then returned or closed is #194.

## What Changes

- The close route accepts a record in `CONFIRMING` once the Exchange's Deposit Address cooldown has ended (released or not). Before that, including on an Exchange whose cooldown has not started, it answers 409 `CSW-EXC-0040`. The close is recorded as `CLOSE_EXTRA_DEPOSIT` in the operator audit trail and carried out by the record's running Workflow, as other orders are.
- Once closed, the record no longer counts as open or keeps the Deposit Address: a held address is released, a Status change is published when it was the last open record, and the record does not restart the cooldown.
- A later report that the transfer reached its confirmations reopens the record: it requests the deposit Posting under `…:DEPOSIT:1` once, logs at ERROR, and signals no Workflow. The Posting result is applied by the Posting-result handler (`DEPOSIT_POSTING_COMPLETED`, or `DEPOSIT_POSTING_FAILED` with a retry carried out in the operator's request under `…:DEPOSIT:2`).
- A reopened record answers 409 `CSW-EXC-0040` to a return or a close (#194 decides those), does not hold the Deposit Address again, does not change the Exchange's Status and is not shown to the Guest.
- A drop of a record closed while confirming moves it to `DROPPED` with no Posting. A drop of a reopened record is recorded and logged at ERROR for hand reconciliation; a reopened record whose deposit Posting was refused moves to `DROPPED`.
- The drop handler's log no longer says the deposit Posting is reversed for every closed record.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `extra-deposits`: close from `CONFIRMING` after the cooldown, the late confirmation and drop of a record closed while confirming, and the Posting results and orders of a reopened record.

## Impact

- exchange-service only: `ExtraDeposit` (state machine: `CONFIRMING → CLOSED`, `CLOSED → DEPOSIT_POSTING_TRIGGERED`, `CLOSED → DROPPED`), `Exchange` (close admission against the cooldown, the late confirmation, no signal for a closed record), `ExchangeCommandHandler` (ERROR logs for the reopen and the drops), tests and business tests.
- No change to the HTTP contract, Kafka contracts, the database schema or another service; no path under `ledger-service/` or `custody-service/`, and nothing sends funds out, so the pull request can merge after the gate.
- `docs/agents/harness.md`'s exchange-service row gains the close from `CONFIRMING` and the reopen.
