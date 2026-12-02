# Design

## Context

venue-service already has the two halves this change joins (see proposal.md for why):

- **Venue Orders** (#25): a Kafka command recorded under its reference, held by a committed claim while Binance is called (ADR-0022), settled with its result through the outbox. `VenueOrderService`, `VenueOrderCommandHandler`, `VenueOrder` and `BinanceOrderAdapter` are the template for the send.
- **Deposit watches** (#23): a ShedLock poll that pages through open items with a cursor, counts only failures specific to an item and stops at the first Venue-wide failure (ADR-0021). `DepositCreditService` and `DepositCreditPollJob` are the template for the confirmation poll.

ADR-0021 and ADR-0022 have sections for Binance withdrawals (#27), decided on the issue on 2026-12-02. Binance's documentation (`POST /sapi/v1/capital/withdraw/apply`, `GET /sapi/v1/capital/withdraw/history`): the send answers only `{"id": "..."}`; `withdrawOrderId` is described only as a client ID the history can be queried by; a history query with `withdrawOrderId` must span less than 7 days and defaults to the last 7; the page does not say which time `startTime`/`endTime` filter on. History statuses: 0 email sent, 1 cancelled, 2 awaiting approval, 3 rejected, 4 processing, 5 failure, 6 completed.

## Goals / Non-Goals

**Goals:**
- Send each withdrawal at most once as far as our own records and Binance's history can tell, with the residual risk ADR-0022 names and nothing more.
- Never publish "failed" for coins that may have left the Venue.

**Non-Goals:**
- exchange-service's consumer of the result, and the Ledger Postings of the payout (later tickets).
- An operator action on a PARKED withdrawal or a dead letter (#35 and later).
- Checking the address (custody-service did at creation) or Binance's withdraw minimums and multiples (a refusal of the first send reports them).
- The Travel Rule endpoint (`/sapi/v1/localentity/withdraw/apply`); our account is assumed not to need it, to be checked with #47.

## Decisions

### D1. Two steps in one aggregate: send, then confirmation

`Withdrawal` (package `domain.withdrawal`) follows the standard's triplet rule with two asynchronous steps:

| From | To | Event |
| --- | --- | --- |
| SEND_TRIGGERED | SEND_FAILED | `WithdrawalSettled` (failed) |
| SEND_TRIGGERED | CONFIRMATION_TRIGGERED | none |
| CONFIRMATION_TRIGGERED | CONFIRMATION_COMPLETED | `WithdrawalSettled` (completed) |
| CONFIRMATION_TRIGGERED | CONFIRMATION_FAILED | `WithdrawalSettled` (failed) |
| CONFIRMATION_TRIGGERED | CONFIRMATION_PARKED | none |

SEND_TRIGGERED → CONFIRMATION_TRIGGERED records that Binance accepted the withdrawal (its ID) and hands it from the consumer to the poll. The consumer acts only on SEND_TRIGGERED and the poll only on CONFIRMATION_TRIGGERED, so they never compete for a withdrawal; optimistic locking covers the rest. PARKED is ADR-0021's status, distinct from FAILED because it publishes nothing; it has no way out in this change, so nothing transient leads to it. External status: PROCESSING for SEND_TRIGGERED, CONFIRMATION_TRIGGERED and CONFIRMATION_PARKED (an operator may still settle it); COMPLETED; FAILED. The status columns are `VARCHAR(32)`, since `CONFIRMATION_COMPLETED` is 22 characters.

Alternative: one triplet WITHDRAW_TRIGGERED/COMPLETED/FAILED with a `sent` flag. Rejected: the poll would select by a flag rather than a status, and the history would not show when Binance accepted it.

### D2. The send follows ADR-0022's Binance section, not the Venue Order's "never again"

`WithdrawalService.handle`:
1. `record`: new → recorded and claimed; reused reference for another withdrawal → `IdempotencyException` (dead-lettered); not SEND_TRIGGERED → nothing to do; claimed by another delivery → retryable `WithdrawalRaceException`; otherwise claimed again.
2. If a send was attempted: look up by `withdrawOrderId`. Found → `accept` (CONFIRMATION_TRIGGERED with Binance's ID). Look-up failed → retryable, nothing sent. Not found and the first attempt is more than one day old → retryable `WithdrawalUnsettledException` (stays in flight, dead-lettered), nothing sent. Not found otherwise → go on to send.
3. `recordSendAttempt` commits the attempt time (the first one is kept) and claims again, then `send`.
4. The answer: `Accepted(id)` → `accept`; `Refused(reason)` on a first attempt → `fail` (publishes); `Refused` on a later attempt → unknown; `SendNotTakenException` → release the claim, and forget the attempt only when it was the first; anything else → unknown.

**Claim after an unknown send (D2a).** The Venue Order's `HeldClaim` gives the claim up whenever a delivery settles nothing. For a withdrawal that would let the binder's retry, a second later, look up an empty history (Binance's lag) and send again. So from the moment the Venue is asked to send, the delivery keeps its claim by default, and gives it up only when it recorded the answer or the Venue provably took nothing (a not-taken answer, or a refused first send, which also forgets the attempt so that a failure to record the refusal leads to a fresh first send). A failure to record an accepted send keeps the claim too; the next deliveries meet it, throw the retryable race exception, and the first one after it ends looks the withdrawal up. This follows ADR-0022's Binance section ("the claim keeps a second delivery out while the first is live, so the window opens only when a delivery dies after the send and its claim expires before the history shows the withdrawal") over its general line that "a call that settles nothing clears the claim". A delivery that sent nothing (look-up failed, not taken, past the resend horizon) gives the claim up.

**Claim and retry budget.** One delivery makes at most two Binance calls (look-up, send), each 2 s connect and 5 s read: 14 s. `application.withdrawal.claim` is 30 s, and the `withdraw` binding retries five times with waits of 2, 6, 18 and 54 s. A send whose outcome is unknown restarts the claim just before it on any attempt but the last, so the last wait alone must outlast the claim for the attempt after it to reach the look-up rather than meet the claim and be dead-lettered; `WithdrawalRetryBudgetTest` pins the claim against the calls and the last wait against the claim. `max.poll.records: 1`. No `@Retryable` on the withdrawal adapter, so the budget holds.

**What may publish "failed" from a send.** Only a 400 of the first attempt with a code from an allow-list taken from Binance's wallet error codes: -1100, -1102, -1111, -1130 (a parameter it cannot read), -4007, -4008, -4033, -4034, -4035, -4036, -4106 (an address it will not send to), -4018, -4019 (an Asset it will not withdraw), -4021, -4022, -4023, -4028 (an amount it refuses) and -4024, -4025, -4026, -4060 (a balance too small) (learning #22). Any other 400 code (such as -1000 UNKNOWN, -1006, -1007, -4027) leaves the outcome open, as `BinanceOrderAdapter` does with its `ORDER_REFUSALS`. The spec says this counts as "Binance says so" alongside history statuses 1, 3, 5. Every other answer defaults to in flight.

**Not taken.** As `BinanceOrderAdapter.isNotTaken` (moved to `BinanceCalls`): 429, 418, 401, 403, 400 with -1021, and a connection refused, an unknown host or no route; for a withdrawal also 400 with -1022 (signature) and the rate-limit codes -1003, -4005, -4015, -4041. The Binance client already sends a POST once (`BinanceFeignConfiguration`, learning #25); an integration test pins it for the withdraw call with `Fault.EMPTY_RESPONSE`.

### D3. The history window is anchored at the first attempt

Every look-up and poll query asks `withdrawOrderId` with `startTime` one minute before the first send attempt (clock differences) and `endTime` the earlier of now and `startTime + 6 days`, so the span is always under 7 days whatever `startTime`/`endTime` filter on, and a withdrawal pending for weeks is still found by its apply time. A resend is made only within one day of the first attempt, so every send applies inside the window; a later replay that finds nothing is "unclear" and sends nothing. A test with an advanced clock pins that a withdrawal still processing after eight days is found and completed.

Alternative: query by `idList` (Binance's ID) once accepted. Rejected: it needs a second query shape and has its own 90-day default; one window serves both.

### D4. The confirmation poll

`WithdrawalConfirmationService` mirrors `DepositCreditService`: `openWithdrawals()` pages CONFIRMATION_TRIGGERED internal IDs after a cursor (`application.schedule.withdrawal-confirmation-poll.withdrawals-per-poll`, 100), `check(id)` asks the port and returns CHECKED or VENUE_DOWN. `WithdrawalConfirmationPollJob` loops, catches any per-item exception, and stops at VENUE_DOWN. The port `VenueWithdrawals.status(...)` returns a sealed `VenueWithdrawalStatus`: `Pending`, `Completed(transactionHash, fee)`, `Failed(reason)`, `Unusable(reason)`. Pending covers 0, 2, 4 and "not listed" (advisor; as the deposit poll treats a deposit not listed). Unusable covers status 6 without `txId` or a readable non-negative `transactionFee`, an unknown, missing or unreadable status (the record keeps `status` and `transactionFee` as JSON nodes, so one record's bad field never fails the decoding of the whole answer), another coin, several withdrawals or one under another `withdrawOrderId`, and a 400 about that query's own parameters (-1100, -1102, -1105, -1127, -1128, -1130, -4047; learning #23: a per-item fault must not be Venue-wide, but an account-wide 400 must not park every withdrawal either). Venue-wide (`VenueUnavailableException`, `VenueRefusedException`): timeout, 5xx, 429, 418, 401, 403, every other 400, such as -1021 or -1022, and a 2xx that names no withdrawal (an empty body, `null`, a null entry, or a body that cannot be decoded as a list of records, such as a maintenance page), since it says nothing about the one asked about and five of them in a row would otherwise park every open withdrawal (round-2 review). `recordFailedCheck` counts; at `max-attempts` (5) → CONFIRMATION_PARKED, ERROR log. As the deposit poll already does, the integration-test profile holds the job back (`initial-delay: PT1H`) and its tests call the domain service themselves, while the business-test profile polls every half second, with a history stub that lists nothing for any `withdrawOrderId` a test has not scripted (learning #77).

### D5. Contracts

- `WithdrawCommand(UUID exchangeId, String idempotencyReference, Asset asset, BigDecimal amount, String address)`, with the same amount constraints as `PlaceVenueOrderCommand` and `@Pattern("[\\x21-\\x7E]{1,128}")` on the address (also rules out lone surrogates, learning #37).
- `WithdrawalSettledEvent(UUID withdrawalId, UUID exchangeId, String idempotencyReference, CryptoAmountResponse amount, String address, WithdrawalOutcome outcome, @Nullable String venueWithdrawalReference, @Nullable String transactionHash, @Nullable CryptoAmountResponse fee, @Nullable String failureReason, Instant settledAt)`.
- `WithdrawalOutcome { COMPLETED, FAILED }`; topics `venue-withdraw-commands`, `-dlq`, `venue-withdrawal-status-notifications`.

The fee is Binance's `transactionFee` in the withdrawn Asset, rounded up. Whether Binance takes it from the amount or on top is reported as is, for the payout ticket and #47 to settle.

### D6. Persistence

Flyway `V3__27_create_venue_withdrawal.sql`: `venue_withdrawal` (unique reference and public ID, `status VARCHAR(32)`, `claimed_until`, `send_attempted_at`, `venue_withdrawal_reference`, `transaction_hash`, `fee`, `failure_reason`, `failed_checks`, `settled_at`, `version`) and `venue_withdrawal_status_history`. Instants truncated to microseconds (learning #17).

## Risks / Trade-offs

- [Binance's history lags a send longer than the 30 s claim] → a resend could pass the look-up. Mitigation: ADR-0022's go-live check in #47; the claim is a setting (`WITHDRAWAL_CLAIM`) and the retry budget test fails if the binding's waits stop outlasting it.
- [A withdrawal never listed after Binance accepted it is polled for ever] → accepted by ADR-0021 ("no deadline"); the poll costs one call per run for it and the cursor keeps it from blocking others.
- [`startTime`/`endTime` filter on something other than the apply time] → the window is anchored at the first attempt and capped under 7 days either way; #47 checks it.
- [PARKED and dead letters need operator tooling that does not exist yet] → both are logged at ERROR; dead letters are counted on `messaging.dlq.messages`.

## Migration Plan

Additive: a new migration, new topics, new binding and job. Rollback is removing the binding; the tables can stay.
