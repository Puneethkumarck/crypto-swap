## Why

A Guest's claim on a deposit moved to the holding wallet (#34) never expires, and neither does the action secret in the Guest's saved private link (ADR-0004, ADR-0009). By the time of a late claim, that link may be in someone else's hands, so today a late Refund Address can redirect the refund. Decision (a) on #135 (triage, 2026-12-10): the Guest still gives the address, and an operator releases or refuses it after checking that the Guest owns the deposit.

## What Changes

- **Holding a late address.** A Refund Address a Guest gives (action secret or emailed token) once the Exchange has started the move to the holding wallet is held:
  - It applies in `HOLDING_MOVE_TRIGGERED`, `HOLDING_MOVE_COMPLETED` and the three `HOLDING_POSTING_*` Stages.
  - The address is validated and recorded, but no refund is requested.
  - The guest read answers refund state `ADDRESS_HELD`, which the status page already shows as "being checked".
  - While an address is held, no other is wanted from the Guest.
- **A new Ops Console route:** `POST /ops/v1/exchanges/{exchangeId}/held-refund-address`.
  - It takes an operator's `Idempotency-Key` and a body with `outcome` (`RELEASE` or `REFUSE`), the `refundAddress` decided and a `reason`.
    - `RELEASE` makes the held address the Exchange's Refund Address and tells the Workflow, which refunds from the holding wallet as #34 does.
    - `REFUSE` drops the held address, and the Exchange waits for a Refund Address again.
  - It answers 409 `CSW-EXC-0039` when no address is held in a holding Stage, or when the held address is not the one named.
  - Each decision is kept with its key, so a retry is answered as it was. A reused key with another body answers 422 `CSW-EXC-0018`.
  - Each decision is recorded in the operator audit trail in the transaction of its change (ADR-0026), as `RELEASE_HELD_REFUND_ADDRESS` or `REFUSE_HELD_REFUND_ADDRESS`.
- **Not held:**
  - an address given before the move (refunded as today, #31);
  - an address an operator sets (#42), which also replaces a held address and tells the Workflow.
- **Ops Console view:** `GET /ops/v1/exchanges/{exchangeId}` shows the held Refund Address.
- **ADR-0009:** its action-token paragraph says the check of a late Refund Address is built.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `unclaimed-funds`: a Guest's Refund Address after the move is held for an operator, who releases or refuses it. The business test of a later claim goes through a release.
- `ops-console-exchanges`: the Exchange view shows a held Refund Address.
- `operator-audit-trail`: decisions on a held Refund Address are read under their Exchange.
- `exchange-refund`: the Guest's Refund Address route holds an address given after the move instead of saving it.

## Impact

- **exchange-service:**
  - the `Exchange` aggregate;
  - the operator command handler;
  - a new Ops Console controller route, request and mapper;
  - a new error code, `CSW-EXC-0039`;
  - two operator action types;
  - Flyway `V22`, a JSON column on `exchange` for the decisions;
  - the Ops Exchange response;
  - business tests.
- **Workflow:** no change. A release publishes the same Refund Address signal a Guest's address does today.
- **Not touched:** ledger-service and custody-service.
- **Merge:** a release leads to a refund, so the pull request waits for a human (step 8.3).
- **Docs:** `docs/adr/0009-*.md` and `docs/agents/harness.md`.
