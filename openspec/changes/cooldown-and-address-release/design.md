# Design

## Context

See proposal.md for why. The Exchange Workflow (`ExchangeWorkflowImpl`) returns at three points that #33 turns into the start of the cooldown: after `postPayout`, at the end of `refund` once the refund Posting's result is applied, and at the `TODO(#33)` where an Expired Exchange's late-deposit window ends. Every other `return` is a stop for an operator or a wait (#38, #40, #31) and stays as it is.

custody-service already consumes `ReleaseDepositAddressCommand(exchangeId)` on `custody.deposit-address-releases.v1` (#22): the Exchange ID is its idempotent reference, a second release changes nothing, an address assigned to another Exchange since is never freed, and no result is published. exchange-service already depends on `custody-service-api` for the sweep and refund transfer requests.

After the deposit is confirmed, `applyDropsOnceConfirmed` runs beside the rest of the Workflow and takes every report off the queue, discarding deposit reports. Before the cooldown can see a later transfer, that has to change.

The decisions the user made on #33 (issue comment of 2026-12-06) bind this design: the release asks for no result, under a new ADR (decision 1). Decisions 2 to 4 govern #140, which refunds the deposits this change only holds the address for.

## Goals / Non-Goals

**Goals:**

- A cooldown recorded on the Exchange, timed by the Workflow, and the release published once through the outbox.
- No address released while a transfer the Exchange has not settled sits on it.
- Workflows already running at deploy replay their recorded history unchanged.

**Non-Goals:**

- Refunding a deposit made during the cooldown, restarting the cooldown, and showing cooldown deposits on the status page or Ops Console: #140.
- Releasing the address of an Exchange that stopped for an operator, holds a deposit, waits for a Refund Address, or ended with nothing to refund: none of those is finished with its address under the issue's first criterion. #34 releases after the move to the holding wallet, and #38 and #40 decide where their Exchanges go next.
- Showing the cooldown in the Ops Console: the Exchange record holds it for #140's view.

## Decisions

### The release asks for no result (ADR-0029)

ADR-0024 makes every request a wait for a result with a timeout, and the Architecture standard makes every asynchronous step a triplet. Both exist so that the Workflow can act on the outcome and so that a request lost on the way leaves no Exchange hanging unseen. Neither applies here. Nothing follows the release in the Workflow, and the Exchange's Status is already final. The outbox commits the request with the Exchange's change. custody-service's consumer is idempotent, retries a bounded number of times and dead-letters for an operator. A release that never takes effect holds one pool slot, which the low-pool alert (#46) shows, and moves no funds.

The new ADR records the exemption for this request only and names the conditions: no next step, a final Status, no funds moved, and an idempotent consumer with a dead-letter alert. ADR-0024 gets a note under Consequences pointing to it, and the learnings entry that says every request is a triplet is sharpened to name the exception.

*Alternative*: custody-service publishes a release result and the Workflow waits for it with a timeout. This was rejected by the user's decision. It changes custody-service's contract, makes the pool slot a full aggregate (ADR-0020), and adds an operator path for a state with no next step.

### The cooldown is a value on the Exchange, not a Stage

Every Stage maps to exactly one Status (ADR-0011). A cooldown runs while the Exchange reads Finished, Refunded or Expired, so no single Stage can hold it, and the Status must not change. The Exchange therefore gains a nullable `DepositAddressCooldown` value: `endsAt`, and once settled either `releasedAt` or the `heldBy` transfer ID with `heldAt`. It is stored as one JSON column `deposit_address_cooldown` on the `exchange` row, with times as ISO-8601 strings (the learnings on JSON columns: a nested value object is a JSON column, and an `Instant` inside one loses its microseconds as a number). The row's version settles a race between the release and the hold.

The Exchange gains three named methods, each returning an `ExchangeChangeResult`:
- **`startCooldown(AddressCooldown, LateDepositWindow, Clock)`** records `endsAt = now + cooldown`, with no event. It refuses an Exchange outside `PAYOUT_POSTING_COMPLETED`, `PAYOUT_POSTING_FAILED`, `REFUND_POSTING_COMPLETED` and `REFUND_POSTING_FAILED`, and an `EXPIRED` one whose late-deposit deadline is still ahead.
- **`releaseAddress(Clock)`** records `releasedAt` and returns a `DepositAddressReleaseRequested` event. It refuses an Exchange with no cooldown, one whose cooldown has not ended, or one whose cooldown is held.
- **`holdAddress(String transferId, Clock)`** records `heldBy` and `heldAt`, with no event. It refuses an Exchange with no cooldown or one already released.

A refusal throws `ExchangeStateMachineException`, which Temporal retries; that only happens when the Workflow asks in the wrong order, so it shows up as a stuck Activity rather than a silent change. A release that is already recorded, or a hold of the same transfer that is already recorded, is a no-op in the handler, which checks it before calling the method, as `requestPosting` checks `hasBeen`. A hold of a second transfer after the first keeps the first.

*Alternative*: two `TIMESTAMP(6)` columns. That would be simpler SQL, but the value has its own invariants (released or held, never both) and the repo stores nested values as JSON (`ApprovalJson`, `RefundJson`).

### Handler, Activities and the Workflow

`ExchangeCommandHandler` gains `startCooldown`, `releaseAddress` and `holdAddress`, each `@Transactional`. Each reads the Exchange, does nothing when the change is already recorded, saves it otherwise, and publishes the event through `OutboxEventPublisher`.
- `startCooldown` answers the recorded `endsAt`, also on a re-run.
- `holdAddress` logs at ERROR with the Exchange ID and the transfer ID, never an address.

A new `CooldownActivities` interface, with `CooldownActivitiesImpl` on the worker, delegates to them, as `DepositActivitiesImpl` does.

In the Workflow, a `coolDown(exchangeId)` step replaces the three returns:
1. `endsAt = cooldown.startCooldown(exchangeId)`.
2. `Workflow.await(until endsAt, () -> !laterTransfers.isEmpty())`.
3. If a later transfer is known, `cooldown.holdAddress(exchangeId, first)`; otherwise `cooldown.releaseAddress(exchangeId)`.
4. The Workflow completes.

The await returns at once when a transfer is already known, so a second deposit seen during the payout holds the address as soon as the cooldown starts.

`laterTransfers` is a `LinkedHashSet` of transfer IDs in the order first seen. Once the deposit wait has ended, whether the deposit was confirmed or the late window ended with none, one procedure runs beside the rest of the Workflow and takes reports off the queue:
- **A drop of a recorded transfer** goes to the drop Activity as today.
- **A deposit report** of a transfer that is not the applied deposit's and is not dropped is added to `laterTransfers`.
- **A drop of a transfer in `laterTransfers`** removes it, and the transfer joins `droppedTransfers` so a later report of it is never counted.

On the Expired path the procedure starts when the window ends. That path has no applied deposit, and every transfer it ever recorded was dropped, so every new report counts.

*Alternative*: a hold that waits for the later deposit's confirmations, so an unconfirmed report that is later dropped would not keep the address. This was rejected because it is #140's machinery. Until #140 lands, holding at once and alerting is the safe default: an operator checks one transfer, against a slot freed under a deposit nobody recorded.

### Configuration

`ExchangeProperties` gains `depositAddressCooldown` (`application.exchange.deposit-address-cooldown`, `${EXCHANGE_DEPOSIT_ADDRESS_COOLDOWN:P7D}`), and a value object `AddressCooldown(Duration)` refuses a value that is not positive, as `LateDepositWindow` does, so the service does not start. Seven days matches the other windows (ADR-0004, ADR-0005). The spec sets no figure, and operators tune it (#3, story 77).

### The release request on the outbox

`OutboxEventPublisher` maps `DepositAddressReleaseRequested` through `ExchangeEventMapper.toReleaseCommand` to custody-service's `ReleaseDepositAddressCommand`, keyed by the Exchange ID. `application.yml` routes `ReleaseDepositAddressCommand` to `custody.deposit-address-releases.v1`. Tests compare against a new `CustodyApiFixtures.releaseDepositAddressCommand(UUID)` in custody-service-api's `testFixtures` (the Testing standard: another service's contract objects come from its `-api` fixtures).

### Deploy safety

Temporal replays a running Workflow's history against the new code. The change adds commands only after the points where the old code returned, so no running Workflow has history past them: one waiting on a payout Posting result, for example, picks up the cooldown when the result arrives. The new procedure that follows reports makes no Temporal commands of its own apart from the drop Activity, which the old procedure already issued at the same point. Workflows that already completed are never replayed, so Exchanges finished before the deploy keep their addresses. Releasing those is a one-off operator task, listed under Migration.

## Risks / Trade-offs

- [An unconfirmed report that custody-service later drops still holds the address after the hold] → The ERROR line names the transfer and the operator checks it. #140 replaces the hold with the refund path, which waits for confirmations.
- [A report of another transfer that arrives after the cooldown ended, while the release Activity runs or is retried, does not stop the release] → The cooldown is over, so the address is released as the requirement says; custody-service sees the transfer on an address it freed. A report already queued when the timer fires is taken first, and transfers seen before the deposit wait ended keep the address too.
- [A release that custody-service dead-letters leaves the Exchange recorded as released while the slot stays assigned] → custody-service's dead-letter alert (#22) brings in an operator. The ADR records that exchange-service's `releasedAt` means requested, not done.
- [A Workflow that never receives its payout or refund Posting result never starts the cooldown] → That Exchange already waits for an operator past the Posting timeout (ADR-0024), and the address stays held, which is the safe side.
- [Exchanges finished before the deploy never release their addresses] → Migration below.

## Migration Plan

- Flyway adds the nullable `deposit_address_cooldown` column. Existing rows read as no cooldown.
- Deploy exchange-service. Workflows still running pick up the cooldown at their next completion point.
- Addresses of Exchanges finished, refunded or past their late-deposit window before the deploy stay assigned. An operator can publish `ReleaseDepositAddressCommand` for them from custody-service's topic tooling. The command is idempotent and never frees an address assigned since, so the order and repeats do not matter. This is noted in the pull request, not automated, because the number is small before launch.
- Rollback: the old code ignores the column. A Workflow that started a cooldown and is then replayed by old code fails on the unknown Activity, so roll back only before any cooldown has started, or let those Workflows finish first.
