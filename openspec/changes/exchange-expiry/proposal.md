# Proposal

## Why

An Exchange that never receives a deposit waits for ever: the Exchange Workflow's expiry timer fires at the deposit deadline but does nothing (#29 was left as a to-do), so the Guest never sees Expired, and a deposit that arrives after the deadline is dropped. This is the first lifecycle timer of ADR-0024; the 7-day late-deposit window (#3, stories 48 and 49) keeps a slow transfer from being lost.

## What Changes

- New Stage `EXPIRED`, mapped to Status Expired. The Exchange record allows `AWAITING_DEPOSIT` to `EXPIRED` and `EXPIRED` to `DEPOSIT_CONFIRMING`; both publish the Status change.
- When the expiry timer fires with no deposit recorded, the Workflow runs an Activity that moves the Exchange to Expired in one transaction with its Status event, and answers when the late-deposit window ends. Running it again, or on an Exchange that already took a deposit, changes nothing.
- The Workflow then waits for a deposit until the late-deposit window ends, on a second durable timer. A deposit in the window is recorded as any first deposit is and returns the Exchange to Confirming; the Workflow then waits for its confirmations as before. When the window ends with no deposit, the Workflow completes and the Exchange stays Expired (the cooldown that starts then is #33).
- The late-deposit window is configuration, `EXCHANGE_LATE_DEPOSIT_WINDOW`, 7 days by default, beside the existing `EXCHANGE_DEPOSIT_WINDOW` (24 hours).
- A deposit signal that races the expiry timer is applied once, in order, and the Exchange ends in one Stage.
- The status page shows Expired with a short explanation and a link that starts a new Exchange on the same pair.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `exchange-workflow`: the Stage `EXPIRED` and its Status; the two new Stage changes; what the Workflow does when the expiry timer fires; the late-deposit window timer; the race between a deposit and the timer.
- `exchange-deposit`: a deposit after the deadline, within the late-deposit window, is recorded and returns the Exchange to Confirming, replacing the scenario that left it Waiting.
- `exchange-status-page`: Expired is shown with a way to start a new Exchange; the read-only requirement allows that link.

## Impact

- exchange-service: `Exchange` aggregate and its state machine table, `ExchangeCommandHandler`, the Workflow and its Activities, `ExchangeProperties` and `application.yml`, the Stage-to-Status and transition tests, Workflow tests on the time-skipping environment, a business test on the Temporal dev server. No migration: the Stage columns are `VARCHAR(32)`. No API contract change: `EXPIRED` is already a Status of `exchange-service-api`.
- website: the status page component and its tests.
- `docs/agents/harness.md`: the exchange-service and website rows.
