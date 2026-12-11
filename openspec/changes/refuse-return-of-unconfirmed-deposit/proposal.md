## Why

custody-service sends a deposit's return (`RETURN_DEPOSIT`) after checking the deposit's Asset, its Exchange, the amount and whether another return holds it, but not the deposit's state. A deposit that the chain dropped (a reorganisation) or that has not reached its Asset's confirmations would still be returned, and paid from the pooled deposits wallet. exchange-service returns only confirmed deposits today (#44, and #39 next), but a funds-out path must not rely on its caller alone. #39's decision E (2026-12-11) asks for this second line of defence.

## What Changes

- A return naming a deposit in status `DROPPED` is refused with a failed result, and the vendor is not asked to send.
- A return naming a deposit below the confirmations its Asset required when custody-service first saw it is refused the same way. Each deposit now keeps that count (V7, nullable for older rows, which use the count configured now), as exchange-service already does.
- The refusals come before the amount and earlier-return checks, so a refused deposit is never held.
- Nothing changes for other purposes: sweeps, refunds and holding moves name no deposit.

## Capabilities

### New Capabilities

### Modified Capabilities
- `custody-transfers`: a deposit is returned only when it is live and confirmed.

## Impact

- custody-service `TransferService` (refusal of a return) now reads `ConfirmationThresholds`.
- Tests: `TransferServiceTest`, and the `TransferBusinessTest` returns, whose deposits now carry their Asset's confirmations.
- Migration V7 adds `deposit.required_confirmations`. No API or configuration change. The pull request touches custody-service, so it waits for a human merge.
