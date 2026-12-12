## Context

`ExtraDeposit.laterDepositState` names a later deposit's refund state for the guest read. A refund stopped for an operator already maps to `REFUNDING`. `ExtraDeposit.refundScreeningStopped()` tells when the Refund Address screening failed or timed out; `REFUND_UNAVAILABLE` is the stop for a missing fee estimate. The Exchange's own `delayed` is shown on the website as "taking longer than usual".

## Goals / Non-Goals

**Goals:** flag a stopped later-deposit refund to the Guest, the way the Exchange's own stopped refund is flagged.

**Non-Goals:** changing the Exchange-level `delayed`; flagging other later-deposit states (a failed holding move, a refused Posting), which the issue does not ask for; telling the Guest why.

## Decisions

1. **`ExtraDeposit.refundStopped()`** is true for a cooldown deposit when `refundScreeningStopped()` or its status is `REFUND_UNAVAILABLE`. The domain owns the rule; the mapper only asks it. Alternative: compute it in `GuestMapper` from statuses, rejected because the mapper would then know the state machine.
2. **`delayed` only with `REFUNDING`.** `GuestMapper.toLaterDeposit` sets `delayed = state == REFUNDING && deposit.refundStopped()`. A stopped deposit under an operator's review reads `CHECKING`, and the Guest is not told more there. `REFUND_UNAVAILABLE` (no fee estimate, or one not below the deposit) is always reached with an address on file, so it always reads `REFUNDING` and is flagged: either way it waits for an operator. The Exchange's own refund reads a fee at or above the deposit as `NOTHING_TO_REFUND`; a later deposit's does not, and changing that is outside #208.
3. **A plain `boolean`, always present** in `LaterDepositResponse`, as the Exchange's `delayed` is. The website reads a missing value as false, so an older body still renders.
4. **Website copy**: after the state line, "The refund is taking longer than usual. Our team has been told and is looking into it." It mirrors the Exchange's notice and names no cause.

## Risks / Trade-offs

- [The OpenAPI document and generated client must be regenerated together] → `OpenApiDriftIntegrationTest` and `generated-client-drift.test.ts` fail until both match.
