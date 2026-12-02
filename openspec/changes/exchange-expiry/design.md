# Design

## Context

The Exchange Workflow (`ExchangeWorkflowImpl`) already waits for a deposit signal or for a durable timer at the deposit deadline taken from its start entry, and returns when the timer wins (`TODO(#29)`). Deposits are applied one at a time through `DepositActivities.recordDeposit`, which calls `ExchangeCommandHandler.recordDeposit`; the `Exchange` aggregate decides what a deposit does (`depositSteps`, `fitOf`, `depositProgress`) and its state machine table lists the Stage changes. ADR-0024 makes the 24-hour expiry and the 7-day late-deposit window Workflow timers, has Activities write the Stage change with its outbox entry, and requires Workflow code to be deterministic with time read from Temporal; ADR-0011 has domain code read time from the injected `Clock` and requires each Activity to change state once when run twice. Parent spec #3: "Expired is not final for 7 days: a deposit in that window returns the Exchange to Confirming and is processed like any other. The cooldown starts when the window ends."

## Goals / Non-Goals

**Goals:**
- Expire a Waiting Exchange at its deadline, and accept a first deposit within the late-deposit window after it.
- Keep the Workflow deterministic and every new Activity idempotent.
- Prove the race between a deposit and the timer on the time-skipping environment with the real aggregate.

**Non-Goals:**
- The cooldown and Deposit Address release when the window ends, and refunding a deposit that arrives after it (#33). After the window the Workflow has completed, so such a notification is logged and dropped as for any closed Workflow, as today.
- The fresh Estimate and drift check on a late deposit (#21, #32).
- Irregular deposits to an Expired Exchange going to Verifying (#39): a wrong-Asset deposit changes nothing, as in Waiting.

## Decisions

**1. A new Stage `EXPIRED`, with `AWAITING_DEPOSIT → EXPIRED` and `EXPIRED → DEPOSIT_CONFIRMING`.** Both publish the Status change through the table's action, as `AWAITING_DEPOSIT → DEPOSIT_CONFIRMING` does. A late deposit goes to the same `DEPOSIT_CONFIRMING` Stage as an on-time one, so everything after it (confirmations, screening) is unchanged. `fitOf` treats `EXPIRED` as `AWAITING_DEPOSIT` (a first deposit fits); `depositProgress` reports `WAITING` for it. No migration: the Stage columns are `VARCHAR(32)`.
- Alternative: a separate `LATE_DEPOSIT_CONFIRMING` Stage. Rejected: nothing downstream treats a late deposit differently yet, and a Stage per origin would multiply the table.

**2. Expiry is an Activity on `DepositActivities`: `Instant expire(UUID exchangeId)`.** It calls `ExchangeCommandHandler.expire`, which, in one transaction, moves a Waiting Exchange to Expired at the clock's time, saves it and publishes the Status event. On any other Stage it logs and changes nothing; it never throws a state machine exception, which is retryable and would retry the Activity for ever. It returns when the late-deposit window ends.
- Alternative: a second Activity interface. Rejected for now: the Activity is about the deposit that did not come, and one interface keeps the worker wiring and the test mock as they are.

**3. The window end is `depositDeadline + lateDepositWindow`, computed by the domain and returned by the Activity.** Workflow code cannot read Spring configuration. The Activity's result is written to the Workflow's history, so replay is deterministic. Measuring from the deadline, not from when the Activity ran, keeps the window fixed when a worker outage delays the expiry.
- Alternative: carry the window end in `ExchangeWorkflowStart`. Rejected: a new non-null field breaks start entries and running Workflows whose input lacks it, and the window would be fixed at creation rather than when configuration is read.

**4. Workflow loop.** The loop keeps one `deadline` and an `expired` flag:
- While no deposit is recorded (`WAITING`), wait for a signal until `deadline`.
- If the wait times out and the Exchange is not yet expired, run `expire`, set `deadline` to the window end it returns, mark it expired and wait again.
- If it times out after expiry, the window has ended: complete (`TODO(#33)` for the cooldown).
- Otherwise take the next signal and apply it, as today.
Signals queued while `expire` runs stay in the queue and are applied after it, in order, so nothing is dropped. When the timer and a signal land in the same Workflow task, `Workflow.await` reports the timeout; the loop then checks the queue and applies the queued deposit first, so the Exchange is never expired after a deposit it had received. A deposit that changes nothing (another Asset) leaves `WAITING`, and the loop waits again to the same `deadline`.

**5. Configuration.** `application.exchange.late-deposit-window: ${EXCHANGE_LATE_DEPOSIT_WINDOW:P7D}` on `ExchangeProperties`, wrapped in a domain `LateDepositWindow` record that refuses a non-positive duration, so the service does not start with one.

**6. Tests.**
- `ExchangeTest`: the Stage-to-Status map, the transition table and its Status events, expiry, `fitOf` and `depositProgress` in `EXPIRED`, a late deposit.
- `ExchangeCommandHandlerTest`: expire saves and publishes once, changes nothing when not Waiting, and returns the window end from the deadline.
- `ExchangeWorkflowImplTest` (mocked Activities): expiry at the deadline, the window timer, a deposit in the window, the end of the window.
- A race test on the time-skipping environment with the real Activities and `ExchangeCommandHandler` over an in-memory repository: a deposit a second before the deadline, one signalled while the expiry Activity runs, and one a second after, asserting the Stage history, the Status events and that the deposit is recorded once. A signal landing in exactly the Workflow task in which the timer fires cannot be placed on the test environment (it rejects the cancelled timer's task), so that branch is held by the code and its comment.
- `DepositActivitiesImplTest` for the new Activity.
- An `ExchangeExpiryBusinessTest` on the Temporal dev server with a deposit window of a few seconds: Expired through the API and the Status topic, then a deposit gives Confirming.
- Website: `ExchangeStatus` tests for Expired.

**7. Website.** In `EXPIRED`, `ExchangeStatus` shows a notice and a `next/link` to `/?send=<send>&receive=<receive>`, lower-case codes as the home page reads them. Polling continues: Expired is not final.

## Risks / Trade-offs

- [A Workflow already waiting on its timer when this ships runs the new code when the timer fires] → The timer's firing is the next history event, so the new `expire` Activity is scheduled after it and replay stays deterministic. Workflows that already completed at the deadline under the old code are not revisited; there is no production yet.
- [A deposit after the window is dropped, as for any closed Workflow] → #33 handles it; the closed-Workflow log line remains the trace.
- [The business test depends on wall-clock seconds on the dev server] → The deposit window is a few seconds and assertions wait with Awaitility, with the patience the deposit business test uses.
