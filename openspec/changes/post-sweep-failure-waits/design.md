# Design

## Context

What the code does today, for the five steps after the sweep:

- `ExchangeWorkflowImpl` runs the steps, each a request Activity, a wait (`await`) and an apply Activity.
- When a wait times out, an Activity moves the Exchange to the step's `_FAILED` Stage. The Workflow then waits for the late result alone, with no timeout.
- A refused Posting, a failed Venue Order, the order cap, a failed or not-positive payout each end the Workflow at a `TODO(#40)` `return`.
- `Exchange` builds every reference from `referenceOf(stage)`. A posting step has a single reference, and a refusal that arrives in `*_POSTING_FAILED` changes nothing.

Operator actions on an Exchange follow #38's pattern:

- `ExchangeOperatorCommandHandler` saves the Exchange and an `OperatorAction` in one transaction (ADR-0026).
- A domain event is published, which `OutboxEventPublisher` turns into a signal entry, and the relay signals the Workflow (`ReviewSignalEntry`).
- The Workflow then calls Activities that read the record.

Withdrawal results reach the Workflow by reference through `PayoutSettledHandler` (`payoutSettled`), and Posting results through `depositPosted`. Both take any reference.

See proposal.md for why; the specs say what.

## Goals / Non-Goals

**Goals:**
- One mechanism, an operator's recovery order carried out by the Workflow, serves every stop after the sweep.
- Each retry gets an answer. The reference rule (timeout keeps it, refusal or failure numbers it) follows the decision on #40 and #121.
- The return is a full step: request, result, Posting, timeouts and its own retry.

**Non-Goals:**
- The stops before the sweep (#167). Their `TODO(#40)` comments are repointed.
- A return after any conversion (#166).
- Refusing a held Guest address. The operator either releases it or sets another address through #42's route.
- The payout's own Posting (`PAYOUT_POSTING_FAILED`). It stays as today: Finished, logged for an operator.
- Keeping each failed payout or return attempt on the record. A retry replaces the transfer copy; the failure is in the ERROR log, the Stage history and the operator trail.

## Decisions

### D1. A recovery order is a record on the Exchange, carried out by the Workflow

`RecoveryOrder` is a value with these fields: `idempotencyKey`, `action` (`RETRY`, `RETURN`), `reason`, `orderedAt`, the `stage` it answers, and `carriedOutAt`. The Exchange keeps every order in a JSON column, `recovery_orders`. That lets a late replay of any earlier key be matched, as `refund_address_orders` and #44's learning do.

- **Placing an order.** `Exchange.orderRecovery(order, clock)` checks that the order is offered (D6). It then appends the order, changes no Stage, and returns a `RecoveryOrdered` event. `ExchangeOperatorCommandHandler.orderRecovery` saves the Exchange, publishes the event and records `RETRY_STEP` or `RETURN_FROM_VENUE` with the key, all in one transaction. `OutboxEventPublisher` maps the event to a `RecoverySignalEntry`, and the relay calls the new signal `recoveryOrdered()`.
- **The open order.** An order is open when it is the last one, has not been carried out, and its `stage` is the current Stage. A late result that moves the Exchange on lapses the order without any write, which is the spec's "lapse".
- **Why the Workflow carries it out, not the route.** ADR-0024 says an Activity publishes a step's request. Carrying the order out in the route would put a second writer of each step's request beside the Activity. That would reopen the check-then-act problem in #42's learning.
- **Alternatives considered.**
  - The route changes the Stage and publishes the request, as `decideReview` changes the Stage. That gives two publishers per step, and the Workflow would still need to learn the new reference.
  - One route per action (`/retry`, `/return`). It gives the same validation twice, and an order needs its stop either way.

### D2. The stop's cause: refused Posting references on the Exchange, and transfer state for the rest

- **Postings.** The Exchange keeps a list of refused Posting references in a JSON column, `refused_postings`.
  - A step's attempt number is 1 plus the number of its refused references.
  - Its current reference is the first reference when the attempt is 1, and that reference followed by `:{attempt}` otherwise.
  - A `REFUSED` result for the current reference adds it to the list, in `*_POSTING_TRIGGERED` (with the move to `_FAILED`) or in `*_POSTING_FAILED` (no Stage change). This is how a late refusal flips the cause.
  - A retry after a refusal therefore uses the next number with no counter to keep. A retry after a timeout finds the reference not refused, and keeps it.
- **Venue Orders and the withdrawals (payout and return).** These already keep a copy whose state says the cause: `REQUESTED` means the result never came (a timeout), and `FAILED` means a failure. The existing `settle*` methods already record a late failure in `_FAILED`. The payout and the return keep an `attempt` in their copy, which numbers the next reference.
- **The Venue credit.** It has no failure result, so its cause is always a timeout.
- **Alternatives considered.**
  - The cause as the Stage history entry's `reason`. A late refusal would then need a second `_FAILED` entry, a self-transition the state machine does not list.
  - One `stop` column holding cause and attempt. It duplicates what the transfer copies already say, and needs every apply path to keep it in step.

### D3. The Workflow waits for the late result or the operator, step by step

Every in-scope step becomes a loop:

1. **Request.** The step's request Activity runs.
2. **Wait.** `awaitOrStop(wait, results, answers, onTimeout)` waits up to the timeout. After the timeout, the timeout Activity runs and the Workflow waits for either a result or a new operator signal. It returns the result, or nothing when only a signal came.
3. **Apply.** A result is applied. On success the loop ends.
4. **Carry out.** On a stop, or on nothing, the Workflow waits for an operator signal it has not yet handled (a counter against a handled count), then calls `RecoveryActivities.carryOut(exchangeId)`, which answers one of:
   - `RETRIED`, with the new `ResultWait` and, for a Venue Order, its number. The loop goes on with that wait.
   - `RETURN`. The Workflow leaves the step for the return path (D5).
   - `NONE`. No open order, so it waits for the next signal.

`carryOut` runs `ExchangeCommandHandler.carryOutRecovery`. In one transaction it moves the Exchange from `_FAILED` back to `_TRIGGERED`, records or reuses the step's reference (D2, D4), publishes the request and marks the order carried out. Run again, it finds no open order and answers the wait it published.

The Venue Order loop keeps its number from `RETRIED`. A retry at the cap is allowed one order past `VenueOrderCap`: `requestVenueOrder` takes a flag the retry sets.

The existing `await` helper stays for the steps out of scope (deposit, screening, sweep, refund, holding, payout Posting).

**Alternative considered: a per-step Activity method for retry.** It gives five request paths to keep in step with the guards. One handler method that switches on the order's Stage keeps the guard in one place, `Exchange.retrySteps()`.

### D4. Retry transitions and references

The state machine gains these transitions:

| From | To | Event |
| --- | --- | --- |
| `VENUE_CREDIT_FAILED` | `VENUE_CREDIT_TRIGGERED` | the same watch request |
| `SWEEP_POSTING_FAILED` | `SWEEP_POSTING_TRIGGERED` | the Posting under the current reference |
| `VENUE_ORDER_FAILED` | `VENUE_ORDER_TRIGGERED` | the order requested again, or the next order |
| `VENUE_ORDER_POSTING_FAILED` | `VENUE_ORDER_POSTING_TRIGGERED` | under `…:VENUE_ORDER_POSTING_TRIGGERED:{n}` or `…:{n}:{attempt}` |
| `PAYOUT_FAILED` | `PAYOUT_TRIGGERED` | `PayoutRequested` for the payout as it now is |
| `VENUE_RETURN_FAILED` | `VENUE_RETURN_TRIGGERED` | the return's withdrawal |

None of these changes the Status: `_FAILED` and `_TRIGGERED` map to the same Status in each pair. The event builders that today call `referenceOf(stage)` for the sweep Posting and the Venue Order Posting read the current reference instead.

- **Payout after a failure.** The retry replaces the copy with `PayoutTransfer.requested(base + ":" + attempt, amount, …)`, where the amount is `payoutAmount(margin)` worked out again.
- **Payout after a timeout.** The retry keeps the copy and publishes its request again.
- **Nothing paid out.** With no copy, the retry runs the payout request as the first time does.

### D5. The return from the Venue

New Stages and their Statuses:

| Stage | Status |
| --- | --- |
| `VENUE_RETURN_ADDRESS_MISSING` | Refund Pending |
| `VENUE_RETURN_TRIGGERED` | Failed |
| `VENUE_RETURN_FAILED` | Failed (delayed) |
| `VENUE_RETURN_COMPLETED` | Refunded |
| `VENUE_RETURN_POSTING_TRIGGERED` | Refunded |
| `VENUE_RETURN_POSTING_COMPLETED` | Refunded |
| `VENUE_RETURN_POSTING_FAILED` | Refunded |

- **Transitions:**
  - `VENUE_ORDER_FAILED` → `VENUE_RETURN_TRIGGERED` or `VENUE_RETURN_ADDRESS_MISSING`;
  - `VENUE_RETURN_ADDRESS_MISSING` → `VENUE_RETURN_TRIGGERED`;
  - the request and Posting triplets.
- **The transfer copy.** `VenueReturnTransfer` is a sibling of `PayoutTransfer`: reference, attempt, amount, Refund Address, state, the Venue's withdrawal reference, hash, network fee, amount received and failure reason. It is kept in a JSON column, `venue_return`.
- **The reason.** The new `RefundReason.EXCHANGE_FAILED` maps to the guest API's `FailedReason.EXCHANGE_FAILED`. Its `refundStage()` is `VENUE_RETURN_TRIGGERED`, but the custody refund paths never use it.
- **The amount.** It is the completed sweep's amount, rounded down to `min(asset decimals, 8)` as the payout is. The rounding remainder is not posted: it stays owed to the Guest on `OWED_TO_GUESTS` against `VENUE`, which is true, rather than booked as Margin, which the decision rules out.
- **The Posting.** `VenueReturnPostingRequested` is mapped by `ExchangeEventMapper` to the payout's first three legs in the send Asset, plus `OWED_TO_GUESTS` to `MARGIN` for what rounding down left at the Venue (found in review).
- **The waits.** The withdrawal waits up to `EXCHANGE_PAYOUT_TIMEOUT`, and the Posting up to `EXCHANGE_POSTING_TIMEOUT`.
- **The Workflow's return path:**
  1. `ReturnActivities.requestReturn` either moves the Exchange to `VENUE_RETURN_TRIGGERED` with the request, or moves it to `VENUE_RETURN_ADDRESS_MISSING`. Either way it marks the RETURN order carried out.
  2. With no address, the Workflow waits for `refundAddressGiven` (an operator's address) or a RETURN order (the release) and requests again.
  3. It waits for the result, with the step loop of D3 for a retry.
  4. It posts the return, then `coolDown`. `isFinishedWithAddress` gains `VENUE_RETURN_POSTING_COMPLETED` and `VENUE_RETURN_POSTING_FAILED`.
- **Waits past which the Workflow goes on.** A refused or timed-out return Posting is like the payout Posting: logged at ERROR, Refunded stays, the cooldown starts, and a late result is applied in an `Async.procedure`, as `applyHoldingPostingWhenItArrives` does.

### D6. When each action is offered

- **`Exchange.retryOffered()`:** the Stage is one of the six `_FAILED` Stages in scope, and no order is open.
- **`Exchange.returnOffered()`:** no order is open, and either
  - the Stage is `VENUE_ORDER_FAILED`, `hasBeen(SWEEP_POSTING_COMPLETED)` holds, and the Venue Orders are not empty and all `FAILED`; or
  - the Stage is `VENUE_RETURN_ADDRESS_MISSING` and a Guest address is held.
- **Otherwise.** `RecoveryNotOfferedException` answers 409 `CSW-EXC-0037`. A replayed key is checked first, by `recoveryOrderedWith(order)`, as `reviewDecidedWith` is.

### D7. A held Guest address

The Exchange gains a nullable `heldRefundAddress` column, `held_refund_address`.

- **The Guest's route.** `awaitsRefundAddress()` gains `VENUE_RETURN_ADDRESS_MISSING` while nothing is held. `giveRefundAddress` stores the address there into `heldRefundAddress`, with the Guest's key in `refundAddressKey`, and returns no `RefundAddressGiven` event, so the Workflow is not signalled. `refundAddressGivenWith` compares the held address when one is held.
- **The operator's route.** `refundAddressSettable()` is true in `VENUE_RETURN_ADDRESS_MISSING`. `setRefundAddress` there clears `heldRefundAddress` and emits `RefundAddressGiven`.
- **The release.** `requestReturn` moves a held address into `refundAddress` when it carries out a RETURN order.
- **The guest read.** `RefundState.ADDRESS_HELD` while an address is held.
- **Why the address is kept apart.** With it in `refundAddress`, `refundAddressSettable()` would refuse the operator, and a hostile held address would lock the operator out (decision 3 on #40).

### D8. The Guest and the Ops Console

- **The guest read.** `GuestMapper.toRefundResponse` reads the return's copy when there is one: `REFUNDING` with the amount sent, then `REFUNDED` with the amount received and hash. `isDelayed()` gains `VENUE_RETURN_FAILED`.
- **The website.** It adds "your funds are safe" to the delayed notice in Exchanging and Sending, the `EXCHANGE_FAILED` text, and the `ADDRESS_HELD` text, with the regenerated client.
- **The Ops Console.** `Exchange.transfers()` adds the return as `OpsTransferKind.VENUE_RETURN`. Migration `V20__40_…` adds the JSON columns and a generated hash column for the return, and widens `exchange_search_view` and the hash search, guarded with `JSON_TYPE … = 'STRING'` (#45's learning).

### D9. ADR-0024 and ADR-0030

- **ADR-0024.** Its retry sentence becomes: "After a timeout, the operator's retry publishes the same request with the same reference, because it may have landed, so the acting service does not act twice. After a refusal or a failed result, the retry publishes the request under a new numbered reference (`…:TRIGGERED:2`), built again from the Exchange as it is." #121 will apply the same rule to unassigned deposits.
- **ADR-0030.** Before the first kept environment, a change that breaks replay records the histories again in its own pull request:
  - `converted-then-stopped.json` ends at a stop that used to close the Workflow, so it is recorded again;
  - two new recorder scenarios are added: a sweep Posting refused and then retried to the payout, and a failed order returned from the Venue.

  The pull request says so.

## Risks / Trade-offs

- **A retry and a late result race.** → The result wins whenever the Workflow sees it first (D3). A retry carried out first publishes under the same reference after a timeout, so the acting service answers once, and the Workflow applies whichever result names its current reference. Tests: `ExchangeWorkflowImplTest` with a signal and a result in one Workflow task.
- **A late success after a timeout, with a numbered retry in flight.** This cannot happen: numbering follows only a refusal or failure, after which no success comes for the old reference.
- **A Venue credit watch that venue-service gave up on answers no retry.** → The spec says so, and the Exchange stops again for the operator.
- **A held Guest address an operator never looks at.** → The Exchange reads Refund Pending with no deadline. It is found with `status=REFUND_PENDING`, like any Refund Pending Exchange. No new alert.
- **Rounding dust stays owed to the Guest.** It is below 10⁻⁸ of the Asset, and visible in the Ledger.
- **The Workflow change is large.** → Each step's loop is tested in `ExchangeWorkflowImplTest` for a stop by failure, a stop by timeout, a retry, a late result and, where offered, a return. The replay test covers the recorded paths (D9).
- **Existing Workflow tests that call `getResult` after a stop now hang** (#38's learning). → Task 5 rewrites them to await the stop.

## Migration Plan

- One Flyway migration, `V20__40_add_exchange_recovery.sql`, which adds nullable columns: existing rows read as having no orders, no refused Postings, no return and no held address.
- The `payout` JSON gains `attempt`. A missing value reads as 1.
- No environment keeps Exchanges across a deploy yet (ADR-0030), so the Workflow change needs no version branch.
- Rollback: revert the commit. The new columns are ignored by the old code.
