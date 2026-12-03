## Context

custody-service publishes a deposit to an address no Exchange holds with no Exchange ID, keyed by the Deposit Address (deposit-notification, deposit-drop). It already sends a `RETURN_DEPOSIT` transfer for such a deposit (custody-transfers): the transfer names the deposit by vendor transfer ID and Deposit Address, refuses more than the deposit, lets one return at a time hold it, and keys its result by the Deposit Address. exchange-service skips these notifications today.

ledger-service requires an Exchange ID on every Posting. The human's decisions on #44 (issue comment of 2026-12-03) settle the two open questions:

- **Ledger:**
  - Extend the contract with a nullable `exchangeId` and a Deposit Address, keyed by the Deposit Address when there is no Exchange.
  - Add a new credit-side account `OWED_TO_UNKNOWN_SENDERS`.
  - Amend ADR-0014.
- **Amount:**
  - BTC and ETH: the deposit less custody-service's current fee estimate, refused when not above it.
  - USDT and USDC: the whole token amount, with the ETH fee as our expense.
- **Smaller points:**
  - Identity is the pair (transfer ID, Deposit Address), and the reference derives from both.
  - Only a confirmed, not-dropped deposit is returned: a drop after the Posting is kept as `droppedAt`, which blocks the return and leaves the Ledger record for an operator (review of #44).
  - A failed return can be sent again under a new reference.
  - The aggregate is a state machine with no timers of its own (ADR-0011).

## Goals / Non-Goals

**Goals:**
- Every deposit with no Exchange ID is kept, its confirmed amount is recorded in the Ledger, and an operator can see it and return it once per attempt.
- The return, its fee and its Ledger record follow the decisions above. A Posting with no Exchange is a first-class Ledger record.

**Non-Goals:**
- **A fee paid by a failed return is not recorded in the Ledger.** A `FAILED` transfer result can carry a network fee, because the send was accepted and failed on chain. Posting it needs its own step and accounts decision. The consumer logs it at ERROR, naming the deposit and the fee, for an operator (a task and a test cover the log).
- **No operator retry of a refused Posting** (`DEPOSIT_POSTING_FAILED`, `RETURN_POSTING_FAILED`). The deposit is logged at ERROR and waits, as an Exchange's refused Posting does (the retry is #40's kind of work).
- **No timeout on a wait for a result.** The decision says no timers. ADR-0011 puts any deadline of a state machine in a ShedLock job, and there is none here: a lost request is caught by the acting service's dead-letter alert and by the deposit's status in the list.
- **No Ledger read by Deposit Address**, and no Ops Console route for one unassigned deposit. The list carries every field.
- **No step-up authorisation on the return.** The Architecture standard asks for it on human-initiated irreversible operations, but v1 has no step-up mechanism. ADR-0025 admits an operator by key and makes the audit trail the control, as for every other Ops Console action.

## Decisions

### The aggregate: `UnassignedDeposit` in `domain.unassigneddeposit`
It is a standard aggregate (learnings: a record that publishes an event is one from its first change):
- a record with a package-private builder and `createNew`, an internal `id`, a random `publicId`, and a `version`;
- `UnassignedDepositChangeResult`, a static `StateMachine` with `UnassignedDepositStateMachineException`, and an `UnassignedDepositStateUpdater` for chained changes;
- a `statusHistory` of `StatusHistory(status, changedAt, changedBy, reason)`, `reason` nullable, with time from the injected `Clock`. The status is copied to a column for the view.

Its fields:
- the transfer ID, Deposit Address, hash, amount (`CryptoAmount`), confirmations, confirmations needed (a snapshot of `DEPOSIT_CONFIRMATIONS_*`) and first-seen time;
- the current return, a nested value object stored as one JSON column (learnings: nested value object). The return holds its attempt, `Idempotency-Key`, destination, amount sent, amount withheld, the operator's reason and operator, its hash, network fee and failure reason.

Statuses and transitions (the triplets are DEPOSIT_POSTING, RETURN and RETURN_POSTING):

| From | To | Event published |
| --- | --- | --- |
| CONFIRMING | CONFIRMED | none |
| CONFIRMING | DROPPED (final) | none |
| CONFIRMED | DEPOSIT_POSTING_TRIGGERED | Posting request (deposit) |
| DEPOSIT_POSTING_TRIGGERED | DEPOSIT_POSTING_COMPLETED, DEPOSIT_POSTING_FAILED | none |
| DEPOSIT_POSTING_COMPLETED, RETURN_FAILED | RETURN_TRIGGERED | transfer request |
| RETURN_TRIGGERED | RETURN_COMPLETED, RETURN_FAILED | none |
| RETURN_COMPLETED | RETURN_POSTING_TRIGGERED | Posting request (return) |
| RETURN_POSTING_TRIGGERED | RETURN_POSTING_COMPLETED, RETURN_POSTING_FAILED | none |

- `RETURN_FAILED → RETURN_TRIGGERED` meets the standard's rule for a failed step: each attempt carries its own idempotent reference, and custody-service lets one return hold a deposit at a time.
- `DEPOSIT_POSTING_FAILED` and `RETURN_POSTING_FAILED` have no way out in this change.
- A rise in confirmations while CONFIRMING is a named change that adds no history entry.
- Alternative considered: a Temporal Workflow per deposit. Rejected, because the decision says a state machine with no timers, and nothing here waits on time.

### Identity, key and references
- `{key}` is the first 40 hex characters of SHA-256 over the transfer ID and the Deposit Address, each length-prefixed. It is kept in a unique column (`deposit_key`).
- A unique key on (transfer ID, Deposit Address) settles two first deliveries at once. The loser gets a retryable `ConcurrentChangeException`, and its redelivery finds the row.
- References are `{key}:DEPOSIT_POSTING_TRIGGERED`, `{key}:RETURN_TRIGGERED:{attempt}` (at most 64 characters, custody-service's bound) and `{key}:RETURN_POSTING_TRIGGERED:{attempt}`.
- A result is matched by parsing the `{key}` before the first `:` and comparing the whole reference with the one the deposit waits on.
- Alternative considered: the vendor transfer ID alone. Rejected, because one transfer can credit two of our addresses, and custody-service would refuse the second return as a reused reference.

### Keys on the wire (ADR-0014, amended)
- Every outbox record of an unassigned deposit is keyed by its Deposit Address: the deposit Posting, the transfer request and the return Posting.
- `OutboxEventPublisher` switches on the new events and passes `depositAddress()` as the key. The Architecture standard's "key is the aggregate's public id" yields to ADR-0014, as it does for the Exchange ID.

### Ledger contract
- `PostingRequestedEvent` and `PostingProcessedEvent` get `@Nullable UUID exchangeId` and `@Nullable @Size(min = 1, max = 128) String depositAddress`. The domain `PostingRequest` requires at least one. A request with neither fails in the mapper, which the consumer dead-letters at once.
- `Posting`, `PostingRefusal` and `PostingResult` carry both, nullable. Flyway V3 makes `exchange_id` nullable on `posting` and `posting_refusal` and adds `deposit_address VARCHAR(128) NULL`.
- The outbox key is the Exchange ID, otherwise the Deposit Address.
- The fingerprint keeps its form for a request with an Exchange ID and no Deposit Address, so recorded fingerprints still match redeliveries. A missing Exchange ID is written as an empty field, and a Deposit Address is written as a last field after the entries, whose count is written first, so no field can pass for another.
- `ledgerServiceApiBaselineVersion` is empty, so japicmp is skipped. Records are changed in place, not given V2 types: no version of the contract has been published.

### Return amount, fee and the extra `NETWORK_FEES` credit
- Before the transaction, a non-transactional `UnassignedDepositReturnService` does the following, in order:
  1. reads the deposit (404);
  2. answers a replay;
  3. checks that the deposit can be returned (409);
  4. validates the address through the existing `AddressValidator` (400);
  5. for BTC and ETH, asks a new `NetworkFeeProvider` port for the estimate.
- The fee adapter calls custody-service-client's `estimateNetworkFee`, tried up to three times with `@Retryable` on unavailable, and classified as `CustodyServiceAddressAdapter` does (ADR-0019).
- The adapter treats as unusable (and so as unavailable, 503) a missing fee, a fee that is not positive, a fee in another Asset (BTC must be paid in BTC, ETH in ETH), or a fee with more decimals than its Asset has.
- The aggregate's `returnRequested` refuses a deposit no larger than the fee with `DepositBelowNetworkFeeException` (400, `CSW-EXC-0025`).
- Return Posting entries, for a deposit D, an amount sent A = D − E, a withheld estimate E (zero for tokens) and a reported fee F:
  - `DEBIT OWED_TO_UNKNOWN_SENDERS D`;
  - `CREDIT CUSTODY A`;
  - `CREDIT NETWORK_FEES E`, only when E > 0;
  - `DEBIT NETWORK_FEES F` and `CREDIT CUSTODY F`, in F's Asset, only when F is reported and positive.
- Worked BTC case: D 0.01, E 0.00005, F 0.00004. Custody falls by A + F = 0.00999. `OWED_TO_UNKNOWN_SENDERS` falls by 0.01 to zero. `NETWORK_FEES` nets −0.00001: the sender paid 0.00005 toward a fee that cost 0.00004.
- The human's entry list names only the two-leg return and the fee. Without the `CREDIT NETWORK_FEES E` leg, `OWED_TO_UNKNOWN_SENDERS` would keep E for a deposit already returned, and its balance would no longer be "what is still waiting to be returned". The leg is called out in the pull request for the human.

### Operator action and transaction
- `UnassignedDepositCommandHandler.requestReturn` runs in one transaction (ADR-0026). It locks the deposit with `getAndLock` (pessimistic write, the standard's rule for an irreversible operation) and re-checks the replay and the status under the lock.
- It then applies `returnRequested`, saves, publishes the transfer request through the outbox, and saves the `OperatorAction`: type `RETURN_UNASSIGNED_DEPOSIT`, subject `UNASSIGNED_DEPOSIT` and the public ID.
- `exchange_operator_action.subject_type` widens to `VARCHAR(32)` (`UNASSIGNED_DEPOSIT` is 18 characters).
- Every return's order (key, destination, reason, operator) is kept in `exchange_unassigned_deposit_return_order`, unique on (deposit, key), so a key names one request for good (Architecture standard, Idempotency keys): the same key with the same destination and reason, for the current return or an earlier attempt, is a replay (200, nothing new), and with another payload it gets 422 `CSW-EXC-0018`. Two different keys at once serialise on the lock, and the second meets a status that cannot be returned (409).

### Inbound routing
- The deposit notification and drop consumers map an event with no Exchange ID to its own event and call the new `UnassignedDepositNotifiedHandler` or `UnassignedDepositDroppedHandler`, one handler per listener call (Coding standard, Message listeners). These are `@Transactional` and idempotent from the aggregate's state.
- `PostingResultConsumer` maps a result with an Exchange ID to `DepositPosted` as now, and one with only a Deposit Address to `UnassignedDepositPosted`.
- A new `TransferResultConsumer` on `custody.transfer-results.v1` maps a `RETURN_DEPOSIT` result with no Exchange ID to `UnassignedDepositReturnSettled` and skips everything else with an INFO line.
- A reference whose key no deposit has is an `UnassignedDepositNotFoundException`. It is not retryable, so it is dead-lettered.
- Configuration: a new binding `transferResult-in-0` with its own dead-letter topic, added to the dead-letter logger's destinations, and a new outbound route `RequestTransferCommand` → `custody.transfer-requests.v1`.

### Ops Console routes and error codes
- `GET /ops/v1/unassigned-deposits` reads `exchange_unassigned_deposit_view` through `UnassignedDepositViewEntity` and `ListUnassignedDepositsQuery` (`MAX_PAGE`, `MAX_SIZE`), ordered by first seen, then by id.
- `POST /ops/v1/unassigned-deposits/{unassignedDepositId}/return` takes `ReturnUnassignedDepositRequest(destinationAddress, reason)`, both `@NotBlank`, `@Size` bounded and `\P{Cs}*` (learnings: well-formed text), plus the `Idempotency-Key` header.
- New codes:
  - `CSW-EXC-0023`: unassigned deposit not found, 404;
  - `CSW-EXC-0024`: not returnable now, 409;
  - `CSW-EXC-0025`: deposit no larger than its network fee, 400;
  - `CSW-EXC-0026`: invalid return address, 400.
- Both routes join the pinned list in `RouteAdmissionIntegrationTest`.

## Risks / Trade-offs

- **[A Posting result or transfer result arrives before its deposit is committed]** → Not possible: each request is published through the outbox after its commit.
- **[A deposit notification and its drop are unordered]** → A drop first creates the deposit in DROPPED, and a later notification of a DROPPED deposit changes nothing. A test covers both orders.
- **[Two operators return at once]** → `getAndLock` serialises them, and the second gets 409. An integration test shows one request and one action.
- **[The fee estimate changes between the call and the commit]** → The estimate is a snapshot, kept on the return, and the Ledger records what was withheld. This is accepted.
- **[A return fails after custody-service took the coins]** → custody-service publishes FAILED only when nothing moved, or when a send failed on chain, which returns the coins to the wallet. A failed result's fee is a Non-Goal, logged at ERROR.
- **[Changed contract records]** → Every consumer of `PostingRequestedEvent` and `PostingProcessedEvent` is in this repository and is built in this change. The full `make check` runs because an `-api` module changes.

## Migration Plan

- ledger-service V3 (nullable `exchange_id`, new `deposit_address`) and exchange-service V5 (the new tables, view and widened column) are additive. Existing rows keep their Exchange IDs.
- To roll back, revert the change. The nullable columns accept the old code's writes.
