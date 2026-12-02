# Design

## Context

See proposal.md for why. Today:

- custody-service's `BitGoWalletAdapter` maps a receive whose state is not `unconfirmed` or `confirmed` to an `IncomingTransfer` with `live = false` and no credits, and `DepositCommandHandler.record` logs it and does nothing. The `deposit` table holds one row per (transfer, address) with its confirmations; `Deposit` is a plain record with no status (it "has no lifecycle").
- exchange-service's `ExchangeWorkflowImpl` waits for deposits until the deadline, applies `DepositSignal`s through `DepositActivities.recordDeposit`, and leaves the deposit loop once the deposit is confirmed; after that come the Posting and the screening, and today the Workflow completes once screening is applied. The `Exchange` table has no change out of `DEPOSIT_CONFIRMING` other than to `DEPOSIT_CONFIRMED`.

## Goals / Non-Goals

**Goals:**

- A drop custody-service sees reaches the Exchange, once, and returns a Confirming Exchange to Waiting with its deadlines applying again.
- A drop after the confirmations never changes state; it reaches an operator through an ERROR log.

**Non-Goals:**

- Reversing the deposit's Posting in the Ledger or the screening after a drop of a confirmed deposit: the operator's (#40 brings operator actions). A drop after the confirmations is a deep re-org, which BitGo's required confirmations make rare.
- Reviving a dropped deposit: if BitGo later reports a dropped transfer live again, custody-service logs it at ERROR and publishes nothing; an operator decides. A replacement is a new transfer with its own ID (learnings, #85), so it arrives as a new deposit; whether BitGo ever reports a `removed` transfer live again is not documented, and #47 checks BitGo's behaviour in its test environment.
- A deposit to an address no Exchange holds (#44): its drop is published, keyed by the Deposit Address, and exchange-service skips it as it skips the deposit.
- A dropped-reason field in the contract: the deposit's status history in custody-service records BitGo's state as the reason, and the log names it.

## Decisions

### Only a deposit still gaining confirmations returns the Exchange to Waiting (an interpretation for the reviewer)

The issue says "an Exchange in Confirming" returns to Waiting and a drop "past Confirming" alerts. It was written before #21, which keeps Status Confirming through `DEPOSIT_CONFIRMED`, the Posting and the screening. Read by Status, a drop while the deposit's Posting is requested or recorded would return the Exchange to Waiting with the Ledger still owing the Guest coins custody never kept, which nothing reverses. This change reads the issue by its own reasoning ("No funds move before the required confirmations"): only Stage `DEPOSIT_CONFIRMING` returns to Waiting; from `DEPOSIT_CONFIRMED` on, the drop changes nothing and is logged at ERROR for an operator. No funds move either way. Rejected: the literal reading by Status, which would need a compensating Posting (#40's operator actions, or a new ADR) before it is safe. The pull request stays open for a human (it touches custody-service), who can overturn this reading.

### A separate topic and contract, with the Workflow tolerating the lack of order between topics

`DepositDroppedNotification` on `custody.deposit-dropped-notifications.v1`, owned by custody-service in `custody-service-api` (ADR-0014: a notification topic is owned by its publisher; each topic name carries its contract's version, as `CustodyTopics` does). Fields: `exchangeId` (nullable), `depositAddress`, `transferId`, `transactionHash`, `asset`, `amount`, `droppedAt`.

Alternative: put the drop on `custody.deposit-notifications.v1` beside the deposits, with a type header, which would keep one Exchange's deposit and drop in order. Rejected: every consumer of that topic would then need to tell two payloads apart, and `DepositNotification` cannot gain a field without breaking japicmp; a new contract is the standard's way (Architecture › Naming and versioning). The cost is that a drop may be consumed before an earlier deposit report of the same transfer. The Workflow therefore remembers every dropped transfer and never records a deposit of one (spec: "The Workflow keeps the order of a drop and its reports"). custody-service never publishes a deposit report for a transfer after its drop, so a report of a dropped transfer is always older than the drop.

### custody-service: `Deposit` becomes a standard aggregate

Its drop publishes an event, so ADR-0020's exemption does not apply (learnings: "A record that publishes an event is a standard aggregate from its first change"). `Deposit` gains `publicId` (time-ordered; it never leaves the service, the notifications carry the vendor's transfer ID), `List<StatusHistory> statusHistory` (`domain.deposit.model.core.StatusHistory`, as the transfer's: status, time, actor and a nullable reason; a drop's reason names BitGo's state), `Status {SEEN, DROPPED}` with `external()` mapping to `ExternalStatus {LIVE, DROPPED(final)}`, a static `STATE_MACHINE` with the one transition `SEEN → DROPPED` whose action builds `DepositDropped`, `DepositStateMachineException` (retryable), and `DepositChangeResult`. `firstSeen` becomes `createNew(...)` returning a `DepositChangeResult` with `DepositNotified`; `confirmedFurther` returns `Optional<DepositChangeResult>` and is empty for a dropped deposit; `drop(IncomingTransfer, Clock)` changes state with the transfer's vendor state as the reason. Persistence: a `status` column (the last history entry, as `transfer.status`), `public_id` unique, and a `deposit_status_history` table with a nullable `reason`; migration `V6__76_deposit_status.sql` backfills existing rows as `SEEN` at `first_seen_at`.

### custody-service: telling a drop from other non-live receives

`IncomingTransfer.live` becomes `IncomingTransfer.state`, an enum `ReceiveState {LIVE, DROPPED, OTHER}`, beside `vendorState`, the state as BitGo names it: `unconfirmed`/`confirmed` are `LIVE`, `removed`/`failed`/`replaced` are `DROPPED`, anything else (or no state) is `OTHER`. Only `LIVE` with credits is a deposit (as now); a missing state is never taken for a drop. A dropped receive into the Deposit Address wallet goes to `DepositCommandHandler.drop(transferId)`: a dropped transfer lists no credits and so names no Asset, so it locks every Asset's pool in Asset order (the order `record` takes them in) before it reads anything, then reads the transfer's deposits by transfer ID and drops each `SEEN` one, publishing `DepositDropped` through the outbox in the same transaction. A receive into a holding wallet is not looked at (as now).

### exchange-service: consumer and handler

`DepositDroppedConsumer` (binding `depositDropped`) extends `PayloadValidatingConsumer<DepositDroppedNotification>`, with the deposit notifications' retry settings, `enable-dlq`, and its dead-letter topic added to `DeadLetterConsumer`'s destinations and to `application.event-routing.inbound` (`deposit-dropped-notification`), so the counter exists from start-up. `DepositDroppedHandler implements EventHandler<DepositDropped>`:

- no Exchange ID: logged and skipped;
- otherwise it reads the Exchange (`ExchangeRepository`); when the Exchange's recorded deposit is that transfer and is confirmed, it logs at ERROR for an operator and signals nothing. This covers a closed Workflow (today's Workflow completes after screening);
- otherwise it signals `depositDropped(transferId)`, with `ExchangeWorkflowSignals`' usual terms.

The read is not a write, so ADR-0024's "the consumer changes no record" holds.

### exchange-service: the Exchange

- Table: `DEPOSIT_CONFIRMING → AWAITING_DEPOSIT`, action `statusChanged`.
- `Exchange.dropFitOf(transferId)` → `DropFit {RETURNS_TO_WAITING, AFTER_CONFIRMATION, NOT_RECORDED}`.
- `Exchange.dropSteps(transferId, clock)`: for `RETURNS_TO_WAITING`, one step `returnToWaiting` that clears `deposit` and changes the Stage; none otherwise. `ExchangeCommandHandler.dropDeposit(exchangeId, transferId)` applies them through `ExchangeStateUpdater` and publishes, logs ERROR for `AFTER_CONFIRMATION`, and returns `depositProgress()`. A re-run finds `NOT_RECORDED` (the deposit is forgotten) and changes nothing.

### exchange-service: the Workflow

- New signal `depositDropped(DepositDroppedSignal)`; deposit and drop signals go into one queue of `DepositReport` (a sealed interface both signal records implement) in the order received.
- The deposit loop takes the next report. A drop adds its transfer to `droppedTransfers`; if a deposit of that transfer was handed to `recordDeposit`, it runs `DepositActivities.dropDeposit`. When that answers `WAITING` and the Workflow was not waiting, the Workflow resets: no applied deposit, the deadline back to `start.depositDeadline()`, not expired, and the latest report of every other transfer seen (in first-seen order, kept in a `LinkedHashMap`) not dropped is put back at the head of the queue. A deposit report of a dropped transfer is skipped.
- From there the loop runs as it does for a new Exchange: a deadline already past expires the Exchange at once through `expire`, which answers the late-deposit deadline measured from the original deadline, and the late window ends the Workflow as before.
- Once the deposit is confirmed, a drop can still arrive while the Workflow waits for the Posting or the screening. An `Async.procedure` started when the loop ends takes each later drop of the confirmed transfer and runs `dropDeposit`, which logs the ERROR. Drops after the Workflow completes are covered by the handler's read.

Alternative for the alert: only in the handler, from its read. Rejected alone: the handler can read `DEPOSIT_CONFIRMING` and signal just before the Workflow confirms the deposit, and the drop would then be lost silently.

Temporal versioning (`Workflow.getVersion`) is not added: no Workflow runs in production yet, as with #21 and #29.

## Risks / Trade-offs

- [A drop after the confirmations leaves the Ledger and screening as they were] → ERROR log naming the Exchange and transfer; the operator's actions are #40 (Non-Goal above).
- [A replacement transfer whose last report came while the Exchange was Confirming] → the Workflow keeps each transfer's latest report and applies it after the drop (spec scenario "Replacement seen before the drop"; Workflow test).
- [Drop and deposit reports on two topics arrive out of order] → the Workflow skips deposit reports of dropped transfers (spec scenario "Report after its drop"; Workflow test).
- [Two deliveries of a drop webhook at once] → the pool lock and a read under it (custody integration test with two concurrent deliveries).
- [A live report and a drop of one transfer delivered at once] → the drop takes the locks before its first read, so a live delivery still recording runs first and the drop sees its deposit (`DepositCommandHandlerTest` checks the order). The other order stays: a drop that runs first finds nothing, and a live report BitGo answered before the drop then records the deposit as seen; nothing reports that transfer again.
- [Every drop locks every pool] → drops are rare (re-orgs, failed or replaced transactions), and each lock is one row held for one short transaction.

## Migration Plan

`V6__76_deposit_status.sql` adds `public_id` (filled with `UUID()` for existing rows, then unique and not null), `status` (`SEEN`), and `deposit_status_history` (one `SEEN` row per deposit at `first_seen_at`, by the system user, with no reason). Rollback is a new migration; nothing reads the new columns outside custody-service.
