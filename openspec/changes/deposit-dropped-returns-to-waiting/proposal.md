# Proposal

## Why

A deposit custody-service has notified can still vanish before it has its confirmations: a re-org removes its transaction, the transaction fails, or the Guest replaces it with a higher-fee one. BitGo then reports the transfer as `removed`, `failed` or `replaced`, but custody-service only logs it, so exchange-service never hears of it and the Exchange sits in Confirming for good (#76, parent #3). No funds move before the required confirmations, so the Exchange can safely go back to Waiting.

## What Changes

- custody-service publishes a deposit-dropped notification through its outbox when BitGo reports a transfer it has notified as `removed`, `failed` or `replaced`, keyed by the Exchange ID the deposit was first seen with, or by the Deposit Address when none (ADR-0014). The contract, `DepositDroppedNotification`, and its topic, `custody.deposit-dropped-notifications.v1`, are new in `custody-service-api`.
- A replayed or concurrent webhook for a dropped transfer publishes once. A dropped deposit stays dropped: a later report of it as live publishes nothing and is logged at ERROR for an operator.
- custody-service's deposit record becomes a standard aggregate (public ID, status history, state machine `SEEN` → `DROPPED`), since its change now publishes an event (ADR-0020's "Nowhere else").
- exchange-service consumes the new topic with bounded retries and a dead-letter topic that raises the alert (ADR-0014), and signals the Exchange's Workflow.
- An Exchange in Stage `DEPOSIT_CONFIRMING` whose deposit is dropped returns to `AWAITING_DEPOSIT` (Status Waiting), keeps its Deposit Address, forgets the dropped deposit, publishes the Status change, and its expiry applies again from its original deadline (so an Exchange past its deadline expires again at once, with its late-deposit window still measured from that deadline).
- A dropped notification for an Exchange whose deposit already has its confirmations (any Stage from `DEPOSIT_CONFIRMED` on) changes no state and is logged at ERROR for an operator: the deposit may already be in the Ledger and screened.
- The Workflow remembers dropped transfers, so a deposit notification that arrives after its drop (the topics are not ordered with each other) is not applied, and a deposit of another transfer (a replacement) seen while the Exchange was Confirming is applied once the drop returns it to Waiting.

## Capabilities

### New Capabilities

- `deposit-drop`: custody-service's deposit-dropped notification: when it is published, its contract and key, publishing once, and a dropped deposit staying dropped.

### Modified Capabilities

- `exchange-deposit`: exchange-service consumes deposit-dropped notifications, returns a Confirming Exchange to Waiting, and alerts for one past its confirmations.
- `exchange-workflow`: the Stage table allows `DEPOSIT_CONFIRMING` to `AWAITING_DEPOSIT`, and the Workflow's deadlines apply again after a drop.

## Impact

- `custody-service-api`: new `DepositDroppedNotification` and `CustodyTopics.DEPOSIT_DROPPED_NOTIFICATIONS` (additive; japicmp-compatible). The full `make check` runs.
- custody-service: `Deposit` aggregate, Flyway migration (public ID, status, status history), BitGo adapter tells dropped receives apart, outbox routing for the new contract, business tests playing BitGo webhooks.
- exchange-service: new consumer binding and dead-letter topic, `Exchange` Stage change and drop steps, a Workflow signal and Activity, business tests playing dropped notifications.
- The pull request touches custody-service, so it stays open for a human (issue-to-pr step 8).
