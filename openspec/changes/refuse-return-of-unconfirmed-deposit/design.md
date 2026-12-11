## Context

`TransferService.refusalOfReturn` checks a return against the recorded `Deposit`: unknown, another Asset, another Exchange, more than the deposit. Then `holdDeposit` claims it (a unique index) and `returnedAlready` looks for another return. `Deposit` carries `confirmations` and a status history (`SEEN`, `DROPPED`). `ConfirmationThresholds` (the `application.deposit-confirmations` property, also read by exchange-service) already gives each Asset's required count, used for webhooks.

## Goals / Non-Goals

**Goals:** refuse a return of a dropped or unconfirmed deposit, before it is held or sent.

**Non-Goals:**
- A deposit dropped after its return was sent: #39 decision E leaves that to an ERROR for an operator and a later Ledger decision.
- Checks on other purposes, which name no deposit.

## Decisions

1. **Same refusal path as the other mismatches.** Two new reasons in `refusalOfReturn`, after the Exchange check and before the amount check:
   - `"The deposit was dropped from the chain"`;
   - `"The deposit has %d of the %d confirmations %s requires"`.

   The transfer fails with that reason and a failed result is published, as for every other refusal. An attempt made earlier is still left in flight (`NOT_SENT_AGAIN`), as today.
2. **The threshold is the one in force when custody-service first saw the deposit.** `Deposit.requiredConfirmations` is written at creation from `ConfirmationThresholds`, which reads the same `DEPOSIT_CONFIRMATIONS_*` variables as exchange-service.
   - exchange-service also fixes the count at first sight (`UnassignedDeposit.requiredConfirmations`, the Exchange's deposit), so raising a variable later cannot make custody-service refuse a return that exchange-service rightly asks for.
   - A deposit recorded before this change has no count (V7 adds a nullable column) and is judged by the count configured now.
   - Asking exchange-service would add a call for a value custody-service already holds.
3. **Dropped is checked before confirmations.** A dropped deposit keeps the confirmations it had, so the drop must win.

## Risks / Trade-offs

- **A drop between the check and the send** cannot be excluded: a reorganisation can happen at any time. The check narrows the window to the send itself. A later drop is #39 decision E's operator alert.
- **A send waiting for approval at BitGo** passed the check before it waited. A redelivery stops at the approval and does not check again (`TransferService` returns before `refusalOf`). If the chain drops the deposit while the approval is pending, the approver at BitGo is the last check. The approval is already a person's decision, and #39's operator alert covers a drop seen after the send.
- **Existing tests built returns on deposits below their Asset's count** (ETH with 1 or 3 confirmations). They now use the required count.

## Migration Plan

V7 adds `deposit.required_confirmations INT NULL`. Existing rows stay NULL and are judged by the configured count. No backfill: the count in force when an old deposit was seen is not known.

No in-flight request changes outcome: exchange-service never asked for the return of an unconfirmed deposit.
