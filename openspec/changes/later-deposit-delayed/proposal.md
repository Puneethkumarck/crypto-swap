## Why

A later deposit (a cooldown deposit) whose refund is stopped for an operator reads "refunding" on the status page with no hint that anything is wrong (#208). The Exchange's own stopped refund already reads Refund Pending with `delayed` true, so the Guest is told it is taking longer than usual. A later deposit has no such flag.

## What Changes

- The guest read's `LaterDepositResponse` gains `delayed`. It is true while the deposit's refund state is `REFUNDING` and its refund is stopped for an operator: Refund Address screening held or refused the address (`REFUND_SCREENING_FAILED`), that screening timed out (a delayed `REFUND_SCREENING_TRIGGERED`), or no usable fee estimate came back: none, or one not below the deposit (`REFUND_UNAVAILABLE`). It is false while screening is merely awaited.
- The committed OpenAPI document and the website's generated client are regenerated.
- The status page says a delayed later deposit's refund is taking longer than usual and our team has been told, never why.

## Capabilities

### New Capabilities

### Modified Capabilities

- `exchange-status-page`: the guest read's later deposits carry `delayed`, and the page shows it.

## Impact

- exchange-service: `ExtraDeposit`, `GuestMapper`, `LaterDepositResponse` (exchange-service-api), `openapi/guest-api.json`.
- website: `src/api/generated/`, `src/api/guest-api.ts`, `src/exchange-status/ExchangeStatus.tsx`.
- An added field on a guest response; no Kafka contract, Posting or funds movement changes.
