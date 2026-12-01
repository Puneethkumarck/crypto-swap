# Design

## Context

custody-service (#10, #17) holds the Deposit Address pool, validates addresses and turns the vendor's webhook into deposit notifications through its outbox. It consumes no topic yet, and its `key.serializer: StringSerializer` would break dead-lettering through the binder (learnings, #23). venue-service (#23) is the first service with a standard aggregate (`domain.statemachine`, `DepositWatch`) and a binder consumer with a dead-letter consumer; this change copies both shapes. See proposal.md for why.

## Goals / Non-Goals

**Goals:** send each request once, whatever is redelivered or retried; report one result per request; never report "failed" for a send that may have happened.

**Non-Goals:**
- Following a sent transfer to its confirmations. venue-service watches a swept deposit by its hash (#23); a refund's confirmations are not needed for its result.
- The Deposit Address cooldown (#33). A released address is free at once; #33 puts it into a cooldown first.
- BitGo approval policies. The wallets are expected to send without approval; a send left pending approval is treated as unconfirmed (below).
- exchange-service's side: publishing the requests and reading the results come with its own issues.

## Decisions

### "Completed" is the vendor's acceptance of the send

A result is completed when BitGo accepts the send and answers with its transfer ID, the transaction hash and the fee: that is when the coins have left our control, and the hash is what exchange-service hands venue-service to watch the sweep (WatchDepositCommand, #23). Waiting for confirmations would need a poll job or the outgoing transfer's webhooks and, for a job that waits, an ADR (ADR-0011, ADR-0021); the issue asks for none.

### A transfer is a standard aggregate

It publishes an event, so it follows the Architecture standard in full (learnings, #23; ADR-0020 exempts only the pool slot): `Transfer` record with an internal id and a `publicId` (both time-ordered; only the Exchange's public ID must be random, ADR-0012), `@Builder(toBuilder = true, access = PACKAGE)`, `createNew`, transitions returning `TransferChangeResult`, a static `StateMachine` with `TransferStateMachineException` (retryable), an append-only `statusHistory` stored in its own table, and an external status.

| Internal status | External | Final |
| --- | --- | --- |
| `SEND_TRIGGERED` | `PROCESSING` | no |
| `SEND_COMPLETED` | `COMPLETED` | yes |
| `SEND_FAILED` | `FAILED` | yes |

Transitions: `SEND_TRIGGERED → SEND_COMPLETED` (publishes the result) and `SEND_TRIGGERED → SEND_FAILED` (publishes the result). No `FAILED → TRIGGERED`: a failed request is final, and exchange-service asks again with a new reference. `domain.statemachine` is copied from venue-service.

### Sent once: record first, dedupe key at the vendor, reconcile before resending

`TransferService` (not transactional) runs each request in three steps, as `DepositAddressService` does, with no transaction open during a vendor call (Architecture › Transaction boundaries):

1. `TransferCommandHandler.record` (one transaction): look the request up by its idempotent reference (unique key). New: save a `SEND_TRIGGERED` transfer. Seen, same payload: return it. Seen, different payload: `IdempotencyException`, not retryable, so dead-lettered.
2. A finished transfer: stop, nothing is sent or published again. A new one: check it (below), then send. One found in flight (`SEND_TRIGGERED` before this delivery): ask the vendor for a transfer under its dedupe key first, and send only when there is none.
3. `TransferCommandHandler.complete` or `fail` (one transaction): the transition, and the result to the outbox.

The dedupe key is the transfer's `publicId`, BitGo's `sequenceId` (BitGoJS `sendCoins.ts`: "the system only confirms one send request per sequenceId"), looked up with `GET /api/v2/{coin}/wallet/{walletId}/transfer/sequenceId/{sequenceId}` (`wallet.ts` `transferBySequenceId`); a 404 there means not sent. A transfer BitGo reports `failed`, `rejected` or `removed` never went out and fails; one reported `replaced` went out under another transaction and stays unconfirmed for an operator.

**Ambiguous is not failed.** Only a definite refusal of a first attempt (a 4xx other than 429 and 418, `WalletClientException`) fails a transfer. A timeout, 5xx, 429/418 (`WalletServerException`, retryable) or an answer without a transaction hash, a pending approval among them (`TransferUnconfirmedException`, retryable), leave it `SEND_TRIGGERED`; the binder tries the record again (each attempt reconciles first), then dead-letters it for an operator. A refusal of a resumed attempt is ambiguous too: a send waiting for approval is not yet a transfer BitGo finds by its sequenceId, and the sequenceId refuses a second send. A failed result could otherwise make exchange-service refund coins that were sent.

### Checks before sending

- A destination address goes through the existing `AddressValidator` (format, checksum, vendor); a refused address fails the transfer without a send.
- A return of one deposit names the deposit by the vendor's transfer ID and its Deposit Address, the key `Deposit` already has (one transfer can credit two of our addresses). It is sent only when that deposit is recorded, in the request's Asset, for the request's Exchange (or none), the amount is at most the deposit's, and no other return of it (under another reference) has been sent or is in flight; otherwise the transfer fails. Requests about one deposit share its Kafka key, so this check runs one at a time.
- Contract shape is checked by Bean Validation on the request; which fields each purpose needs is checked by the domain request `RequestTransfer` as it is mapped (an `@AssertTrue` method in the contract would become a JSON property). Either way `PayloadValidatingConsumer` dead-letters a malformed request before anything is recorded.
- A delivery that asks BitGo holds a claim on the transfer (`claimed_until`, 15 s, beyond the client's 2 s + 5 s timeouts); another delivery of the same request meanwhile throws a retryable `TransferRaceException`. A vendor call that does not settle the transfer gives the claim up before the exception goes back to the binder, so the retry reconciles at once.

### Wallets per purpose

| Purpose | From | To |
| --- | --- | --- |
| `SWEEP_TO_VENUE`, `REFUND`, `RETURN_DEPOSIT` | the Asset's wallet | the request's address |
| `MOVE_TO_HOLDING` | the Asset's wallet | the holding wallet's address for the Asset |
| `REFUND_FROM_HOLDING` | the holding wallet | the request's address |

The domain says `WalletSource.DEPOSITS` or `HOLDING`; the BitGo adapter resolves wallet IDs, the holding address and the passphrase from `BitGoProperties`, where each Asset's wallet gains `wallet-passphrase`, `holding.wallet-id`, `holding.address`, `holding.wallet-passphrase` and `fee-estimate-size`. Passphrases come from the environment and never appear in `toString` or a log. A send uses the Asset's transfer coin (`usdt` for USDT, as `fetchTransfer` does) and the amount in base units as a string.

### The fee is in the Asset it is paid in

`Asset.feeAsset()`: BTC for BTC, ETH for every Ethereum Asset (ADR-0013). The send's `transfer.feeString` (base units of the fee Asset) gives the result's fee; a send whose answer lacks it is still completed, with no fee, and logged at WARN, since the coins have moved. The estimate (`GET /api/v2/{coin}/tx/fee`, BitGoJS `baseCoin.feeEstimate`): Bitcoin `feePerKb × fee-estimate-size / 1000` rounded up to a satoshi; Ethereum `feeEstimate / gasLimitEstimate` (the gas price) `× fee-estimate-size` (gas). Route `GET /internal/v1/network-fees/{asset}` answers `NetworkFeeResponse(asset, feeAsset, fee)`; the client gets `estimateNetworkFee(AssetCode)`, mapping errors as its other methods do.

### Release: by Exchange ID, no event

`ReleaseDepositAddressCommand(exchangeId)` on its own topic. The handler locks the pool of the slot's Asset (as assignment does), finds the filled slot the Exchange holds and calls `DepositAddress.release()`, which clears the Exchange and the assignment time. A slot not held by that Exchange (released already, assigned to another since, a reservation still waiting) is left alone, so a second release changes nothing. It publishes nothing and returns no status, so ADR-0020's trigger for the full pool-slot aggregate is not hit; the slot stays an internal record. Deposit notifications already keep the Exchange ID of first sight (#17).

### Messaging

- `EventRouting` gains `inbound` (contract simple name → topic), checked like `outbound`. Topics: `custody.transfer-requests.v1`, `custody.deposit-address-releases.v1` in, `custody.transfer-results.v1` out, as custody names `custody.deposit-notifications.v1`. Contract names and topics are constants in `custody-service-api` (`CustodyTopics`).
- Bindings `requestTransfer-in-0` and `releaseDepositAddress-in-0`: `max-attempts: 3`, back-off, `enable-dlq` with `dlq-name: <topic>-dlq`; `NonRetryableMessageException`, `MessageConversionException` and `JacksonException` not retryable (learnings, #23). A `DeadLetterConsumer` per dead-letter topic counts `messaging.dlq.messages{queue}`.
- The binder-wide `key.serializer` goes; `CustodyOutboxHandler` sets the key as UTF-8 bytes (learnings, #23).
- `TransferEventPublisher` (infrastructure.stream) implements `EventPublisher<TransferSettled>` beside the deposit one and keys by `Transfer.key()`: the Exchange ID, else the Deposit Address of the returned deposit (ADR-0014).

### Persistence

`V3__22_create_transfer.sql`: `custody_transfer` (unique `idempotency_reference`, unique `public_id`, `version` for optimistic locking, amounts as `DECIMAL(38, 18)` read back with `CryptoAmount.ofBaseUnits`-style stripping) and `custody_transfer_status_history`. Entities, a MapStruct mapper and a repository adapter as for `Deposit`; a duplicate reference in a race surfaces as `DataIntegrityViolationException` (learnings, #19), which the consumer retries, and the retry finds the record.

## Risks / Trade-offs

- [A send stays unconfirmed past the bounded attempts] → dead-lettered and alerted on; an operator replays the record, which reconciles by the dedupe key first, so a replay cannot send twice.
- [A second send under the same `sequenceId` while BitGo is still processing the first] → BitGo refuses it, which would read as a refusal; the reconcile before every resend makes this need two in-flight attempts at once, which per-key ordering of the consumer rules out except across a rebalance.
- [A second delivery of a request while the first holds its claim (a rebalance)] → it is retried within the binder's attempts and then dead-lettered; replaying it later is a no-op, since the first settles the transfer.
- [Fee estimate size is configuration] → a rough size gives a rough estimate; the result carries the fee actually paid, which the Ledger records.
- [A released address is free at once] → a late deposit to it after reassignment names the new Exchange; #33's cooldown closes this.

## Migration Plan

New tables only; no data moves. New environment variables: the wallet passphrases, the holding wallet IDs and addresses. Rollback: stop consuming the two topics; results already published stay valid.
