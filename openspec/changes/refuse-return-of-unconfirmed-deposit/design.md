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
2. **The threshold is custody-service's own `ConfirmationThresholds`.** It is configured from the same `DEPOSIT_CONFIRMATIONS_*` variables exchange-service uses, so the two services agree. Asking exchange-service would add a call for a value custody-service already holds.
3. **Dropped is checked before confirmations.** A dropped deposit keeps the confirmations it had, so the drop must win.

## Risks / Trade-offs

- **A drop between the check and the send** cannot be excluded: a reorganisation can happen at any time. The check narrows the window to the send itself. A later drop is #39 decision E's operator alert.
- **Existing tests built returns on deposits below their Asset's count** (ETH with 1 or 3 confirmations). They now use the required count.

## Migration Plan

None. A return of an unconfirmed deposit was never asked for by exchange-service, so no in-flight request changes outcome.
