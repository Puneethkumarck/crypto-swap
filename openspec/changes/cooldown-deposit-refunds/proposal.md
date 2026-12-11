## Why

A deposit sent to a Deposit Address after its Exchange is Finished, Refunded or Expired still belongs to that Guest. Today it only keeps the address and logs an ERROR: there is no record, no Ledger entry, and nothing in the Ops Console can return it. #33's decisions (points 2 to 4) and #140's split say it is confirmed, recorded in the Ledger, screened and refunded to the Refund Address on file, with the Status unchanged (#168, 140a).

## What Changes

- A same-Asset transfer to an Exchange whose own Status is Finished or Refunded, or Expired after its late-deposit window, opens a **cooldown deposit**: #39's extra deposit record with the kind `COOLDOWN`, fixed at first sight. A wrong-Asset deposit stays an irregular deposit (#39) at any time, and a record #39 already holds keeps its kind.
- A cooldown deposit is confirmed and posted as a refund due (`CUSTODY` → `OWED_TO_GUESTS`), screened by compliance-service under its own reference, and refunded to the Exchange's Refund Address on file, less custody-service's fee estimate for BTC and ETH. A refused screening also refunds; a held one stops.
- A cooldown deposit keeps the Deposit Address but opens no Verifying overlay: the Status stays Finished, Refunded or Expired.
- Stops until #169 and #170 land, each logged at ERROR and keeping the address: a screening that holds the deposit, an Exchange with no Refund Address, and a fee estimate that is at least the amount or cannot be read.
- Each settled cooldown deposit restarts the cooldown. The deposit's Workflow owns the restarted timer and releases the address at its end once no record keeps it; the Exchange Workflow's release at the old end writes nothing.
- The Ops Console's extra-deposit list shows each record's kind and the new statuses.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `extra-deposits`: the cooldown kind, its screening and automatic refund, the split between keeping the address and opening the overlay, and the restarted cooldown.
- `deposit-address-cooldown`: a same-Asset transfer in or after the cooldown is recorded instead of only keeping the address, and the release after a restart.
- `ops-console-exchanges`: the record's kind.

## Impact

- exchange-service: `Exchange.fitOf`, `ExtraDeposit` (kind, screening, refund), `ExtraDepositWorkflowImpl` (screening signal, release after a restart), `ExtraDepositActivities`, the screening result consumer, `ExchangeCommandHandler.releaseAddress`, a migration adding `kind` to `exchange_extra_deposit` (the screening decision is the status history's reason), the ops mapper and `-api` (`OpsExtraDepositResponse.kind`, `ExtraDepositKind`, new `ExtraDepositStatus` values), and `ExtraDepositStepper`, which reads the fee outside the transaction.
- No change to compliance-service, custody-service, ledger-service or the website. compliance-service already keys a deposit screening by its reference, and custody-service's `RETURN_DEPOSIT` already refuses an unconfirmed or dropped deposit (#176).
- Docs: ADR-0011 (a record that keeps the address without the overlay), ADR-0024 (the cooldown refund's fee read), ADR-0029 (the release after a restart), CONTEXT.md (**Cooldown deposit**).
- The refund sends funds out, so the pull request waits for a human merge.
