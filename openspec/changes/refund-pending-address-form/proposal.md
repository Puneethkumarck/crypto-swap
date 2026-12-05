# Proposal

## Why

Under #30, an Exchange that must be refunded but has no Refund Address on file stops in `REFUND_ADDRESS_MISSING`. It reads as Failed with `delayed` true, an ERROR is logged and its Workflow completes, so only an operator could move it. The parent spec (#3, stories 53, 55, 56, 58 and 92) and ADR-0004, ADR-0007 and ADR-0009 say instead that such an Exchange waits in Refund Pending. The status page asks for a Refund Address there, and the Guest gives it through their action secret. Once given, the refund is sent. This change makes that happen (#31).

## What Changes

- `REFUND_ADDRESS_MISSING` reads as **Refund Pending**, not Failed. Entering it publishes the Status change to Refund Pending. `delayed` is false, because the Exchange waits for the Guest and not for an operator. The ERROR log becomes an INFO line.
- The guest read keeps answering `refund.state` `NO_REFUND_ADDRESS` while a Refund Address is wanted. Once one is given and the refund is not yet requested, it answers `REFUNDING` with no amount.
- A new public route, `POST /v1/guest/exchanges/{exchangeId}/refund-address`, takes `{ refundAddress, actionSecret }` and answers the Exchange. Its checks run in this order: the action secret, compared by hash in constant time (a wrong one answers 403, a missing one 400); whether a Refund Address is wanted (otherwise 409); then custody-service's check of the address for the Asset sent, as at creation. Any refusal changes nothing.
- The Refund Address is written in the same transaction as an outbox entry. The outbox relay hands that entry to the Exchange Workflow as a signal, as the Workflow start is relayed under ADR-0024.
- The Exchange Workflow no longer completes in Refund Pending. It waits for the signal with no timeout, since ADR-0004 says the Guest's claim does not expire. It then requests the refund again: the fee estimate is read and the refund is sent, or the Exchange stops in `REFUND_UNAVAILABLE` or `REFUND_FAILED` as under #30. A confirmed refund ends in Refunded, with its Posting.
- New Stage changes: `REFUND_ADDRESS_MISSING` to `REFUND_TRIGGERED`, to `REFUND_UNAVAILABLE` and to `REFUND_FAILED`, each publishing its Status change.
- The Guest therefore sees the Statuses Refund Pending, then Failed while the refund is in flight, then Refunded. Each Stage has one Status, and #3's "Status while a refund is due" says Failed while a refund for an amount outside the limits is in flight. **A human should confirm this sequence at the merge.**
- On the status page, Refund Pending gets its own section. It says why the Exchange cannot complete and that network fees are deducted and no Margin is taken. Opened with the action secret, the section shows a form for the Refund Address. Without the secret, it says the saved private link or the link in our email is needed to give one. After the address is given, it says the refund is being sent.
- The website's generated client and `guest-api.ts` gain the new route. The committed OpenAPI document gains it too.
- The exchange-service row of `docs/agents/harness.md`'s Layout table and the website row are updated.

## Capabilities

### New Capabilities

None. The route and the wait for the Refund Address belong to `exchange-refund`, and the form belongs to `exchange-status-page`.

### Modified Capabilities

- `exchange-refund`: an Exchange with no Refund Address waits in Refund Pending for the Guest instead of stopping for an operator. Three requirements are added: the Guest's Refund Address route; its relay to the Workflow; and the Workflow's wait and second refund request. The fee-read requirement and the business-test requirement are updated.
- `exchange-workflow`: `REFUND_ADDRESS_MISSING` maps to `REFUND_PENDING`, and the three new Stage changes join the table.
- `exchange-creation`: the guest read answers Refund Pending, `delayed` false, and `REFUNDING` once an address is given.
- `exchange-status-page`: a new Refund Pending requirement covers the form, and `NO_REFUND_ADDRESS` leaves the Failed section.

## Impact

- **exchange-service**: the `Exchange` aggregate (Status map, transition table, `isDelayed`, a new `giveRefundAddress`), `RefundRequester`, `ExchangeCommandHandler`, a new `RefundAddressService`, the `ExchangeWorkflowSignals` port and its Temporal adapter, `ExchangeOutboxHandler`, `OutboxEventPublisher`, `ExchangeWorkflow` and its implementation, `RefundActivities`, `GuestExchangeController`, `GuestMapper`, `GlobalExceptionHandler` and `ErrorCodes`. There are two new error codes: `CSW-EXC-0027` for a wrong action secret and `CSW-EXC-0028` when no Refund Address is wanted.
- **exchange-service-api**: `RefundAddressRequest` and `GuestRoutes.REFUND_ADDRESS`. These are additions, so japicmp passes. Because an `-api` module changes, `make check-changed` runs the full check.
- **OpenAPI**: `exchange-service/openapi/guest-api.json`, the website's generated client, and `RouteAdmissionIntegrationTest`'s pinned list of routes.
- **website**: `ExchangeStatus.tsx` and `guest-api.ts`.
- **No Flyway migration**: the `refund_address` column already exists (V1). No path under `ledger-service/` or `custody-service/` changes.
- **The pull request waits for a human at step 8.3.** Once the Guest gives an address, a refund is sent, so this change sends funds out.
- **Non-Goals**, each its own issue:
  - #34: the 7-day move to the holding wallet.
  - #41: the email notice that a Refund Address is needed, and action tokens in place of the secret.
  - #42: an operator setting the Refund Address.
  - #40: an operator's retry of a refund that failed.
  - A Refund Address given to an Exchange whose Workflow had already completed under #30's code. It is saved, and the dropped signal is logged at ERROR for an operator. No refund is sent automatically (design.md, D5).
