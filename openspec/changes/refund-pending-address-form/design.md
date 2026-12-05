# Design

## Context

See proposal.md, Why. Under #30, `RefundRequester.requestRefund` routes an Exchange with no Refund Address to `ExchangeCommandHandler.stopWithoutRefundAddress`, which moves it to `REFUND_ADDRESS_MISSING`. In that Stage the Exchange reads Failed, `delayed` is true and an ERROR is logged. `ExchangeWorkflowImpl.refund` then returns on the null wait (`TODO(#31)`).

Every refund guard counts the refund as decided once `refundReason != null`:

- `RefundRequester.requestRefund`, `requestRefund`, `stopWithoutRefundAddress` and `refundUnrequested` all short-circuit on it.
- `refundUnrequested` also requires `DEPOSIT_SCREENING_COMPLETED`.
- `REFUND_ADDRESS_MISSING` has no outgoing Stage change.

The guest routes are public under `/v1/guest/**` (ADR-0012). The action secret's SHA-256 is kept as `ActionSecretHash` (ADR-0009). An Exchange Workflow learns of anything outside it through a signal (ADR-0024). The Workflow start is relayed through the outbox, so a committed Exchange always gets its Workflow.

## Goals / Non-Goals

**Goals:**

- A Refund Address given with the action secret is written once and reliably reaches the Workflow, which then refunds as #30 does.
- A refused request changes nothing and calls nothing downstream.
- Every existing run-twice guarantee of #30 still holds.

**Non-Goals:**

- #34: the holding wallet and its 7-day timer.
- #41: the email notice and action tokens.
- #42: an operator setting the address.
- #40: an operator's retry.
- Screening the Refund Address. Creation screens only the Recipient Address. "Validated like a Recipient Address" (story 55) means custody-service's address check for the Asset, the same check creation makes of a Refund Address.
- A replay without the key. Once an address is on file, a request with another `Idempotency-Key` answers 409 and the website reads the Exchange again (D8).

## Decisions

**D1. `REFUND_ADDRESS_MISSING` keeps its name and maps to `REFUND_PENDING`.**

The Stage is already stored as text and named in specs and the Ops Console's search. Renaming it to `REFUND_PENDING` would need a data migration and gains nothing, since the Stage is never shown to a Guest. `isDelayed` drops it: the Exchange waits for the Guest, not for an operator. `stopWithoutRefundAddress` logs at INFO.

New transitions from it go to `REFUND_TRIGGERED`, `REFUND_UNAVAILABLE` and `REFUND_FAILED`, each publishing its Status change. Refund Pending then becomes Failed, because each Stage maps to one Status and #3 has an Exchange outside the limits read Failed while its refund is in flight.

- Alternative: map `REFUND_TRIGGERED` to Refund Pending when it follows Refund Pending. Rejected, because a Stage maps to exactly one Status (ADR-0011's test). It would need a second in-flight Stage; #32's decline path will need the same, and can add it then.

**D2. The aggregate decides whether a refund is still to be requested.**

`Exchange.isRefundDecided()` is true when `refundReason != null`, except in `REFUND_ADDRESS_MISSING` with a Refund Address on file. It replaces the `refundReason() != null` checks in `RefundRequester` and the handler. `Exchange.awaitsRefundAddress()` is true in `REFUND_ADDRESS_MISSING` with no address. `Exchange.giveRefundAddress(address)` returns an `ExchangeChangeResult` carrying the Exchange with the address and a `RefundAddressGiven` event, with no Stage change. It throws `RefundAddressNotWantedException` (409, `CSW-EXC-0028`) unless `awaitsRefundAddress()`.

`refundUnrequested` also fails an Exchange in `REFUND_ADDRESS_MISSING` with an address on file, moving it to `REFUND_FAILED`. With no address on file, the Exchange is already decided, so nothing changes.

**D3. The route runs through a non-transactional domain service, `RefundAddressService.give`, in this order.**

1. Find the Exchange, or answer 404.
2. `ActionSecretHash.matches(secret)`, using `MessageDigest.isEqual` on the two hashes, as `OperatorKeys` does. A mismatch throws `ActionSecretRefusedException` (403, `CSW-EXC-0027`).
3. `refundAddressGivenWith(address, key)`: the same `Idempotency-Key` and address answer the Exchange as it is, with no call and no write; the same key with another address throws `IdempotencyException` (422, `CSW-EXC-0018`).
4. `awaitsRefundAddress()`, or 409.
5. `AddressValidator.validate(send Asset, address)`, outside any transaction, as creation does. `InvalidAddressException` has role `REFUND` (400, `CSW-EXC-0016`). custody-service unavailable answers 503, as at creation.
6. `ExchangeCommandHandler.giveRefundAddress`, `@Transactional`. It reads the Exchange again, answers a replay as step 3 does, applies `giveRefundAddress(address, key)`, saves, and publishes the event.

The address starts the refund, which cannot be undone once custody-service sends it, so the route takes an `Idempotency-Key` (Architecture standard, Idempotency keys; review of #31). It is the creation's: a random (version 4) UUID read by `IdempotencyKeyArgumentResolver`. The key is stored with the address on the Exchange's own row (`refund_address_idempotency_key`, V10), one per Exchange, so the row and its `@Version` settle a race; no separate unique key is needed.

Checking the secret first means a caller without it learns nothing about the Stage and reaches no other service. Two racing requests both pass step 3. The save of the second fails on the `@Version` column, and `ExchangeRepositoryAdapter` now translates `OptimisticLockingFailureException` to `ConcurrentChangeException` (409, `CSW-EXC-0022`), as the unassigned-deposit adapter already does. Activities and consumers still retry it, since it is a `RetryableException`.

The request body is `RefundAddressRequest(refundAddress @NotBlank @Size(max=128), actionSecret @NotNull @Pattern(creation's))`. Its `toString` redacts both. Validation runs on the HTTP path only, so no Activity gains an HTTP read (ADR-0024).

**D4. The signal goes through the outbox.**

`OutboxEventPublisher` maps `RefundAddressGiven` to an entry `RefundAddressSignalEntry(exchangeId)` in `infrastructure.workflow`, keyed by the Exchange ID. `ExchangeOutboxHandler` hands that entry to `ExchangeWorkflowSignals.refundAddressGiven(exchangeId)`, as it hands a start to `TemporalWorkflowStarter`. A failure throws, so the outbox retries, as ADR-0024 has it relay the start.

- Alternative: signal after the commit, on the request thread. Rejected: a crash or a Temporal outage between the commit and the signal leaves an address saved and no refund, and a retried request then answers 409.

**D5. A closed Workflow drops the signal at ERROR.**

`TemporalExchangeWorkflowSignals` drops a signal to a closed Workflow at INFO. For `refundAddressGiven` it logs at ERROR instead, naming the Exchange ID and saying an operator must send the refund, because a saved address with no refund needs one.

Only Exchanges stopped under #30's code before this change can be in that state. The service is not in production, so none exists outside tests.

**D6. The Workflow waits, then requests the refund again.**

`ExchangeWorkflow` gains `@SignalMethod refundAddressGiven()`, which sets a flag. `RefundActivities` gains `isRefundPending(exchangeId)`, which reads `getCurrentState() == REFUND_ADDRESS_MISSING` whether or not an address arrived since, so an address given before the Workflow asks is still waited for through its signal. In `refund()`:

```java
var wait = requestRefund(exchangeId, reason);
if (wait == null && refunds.isRefundPending(exchangeId)) {
  Workflow.await(() -> refundAddressGiven);
  wait = requestRefund(exchangeId, reason);
}
if (wait == null) return;
```

A second null after the signal ends the Workflow (`REFUND_UNAVAILABLE` or `REFUND_FAILED`). A second signal only sets the flag again. The wait has no timeout: ADR-0004 says the claim does not expire, and ADR-0024 lists the 7-day holding-wallet timer as #34's. The Activity is a read with no side effect, so it can run again.

- Alternative: return a richer type from `requestRefund`. Rejected: the separate read leaves #30's Activity contract and its tests as they are.

**D7. Guest read.**

`GuestMapper.toRefundResponse` answers `NO_REFUND_ADDRESS` only when `awaitsRefundAddress()`. In `REFUND_ADDRESS_MISSING` with an address on file it answers `REFUNDING` with no amount. The Status comes from the Stage (D1).

**D8. Website.**

`guest-api.ts` gains `giveRefundAddress(exchangeId, refundAddress, actionSecret, idempotencyKey): Result<Exchange>`, built from the regenerated client.

`ExchangeStatus.tsx` gains a `RefundPending` section. It shows the reason (shared with `FailedDetails` through `FAILED_REASONS`) and the fees and no-Margin note. Then, by refund state:

- `NO_REFUND_ADDRESS` with a secret: a `RefundAddressForm`.
- `NO_REFUND_ADDRESS` without a secret: a sentence pointing to the saved link or the email.
- `REFUNDING`: "received, being sent".

The form keeps the typed address in state, trims it, caps it at 128 characters, and disables its button in flight. It makes one `Idempotency-Key` per address (`newIdempotencyKey`, from `crypto.getRandomValues` as the creation's) and sends it again with every retry of that address. Every request about the Exchange, the poll's reads and the form's, is numbered when sent, and an answer is shown only when no answer to a later request was shown, so a poll read sent before the address cannot put the empty form back. It reads the action secret only in its submit handler, through the prop from `useActionSecret`, which the server snapshot holds as null, so a server render never shows the form. Answers:

- ok: shows the answered Exchange through a callback that updates the view.
- `refused` with `CSW-EXC-0016`: shows the message.
- `CSW-EXC-0027`: the cannot-act sentence.
- `CSW-EXC-0028` or `CSW-EXC-0022`: re-reads the Exchange through the same callback.
- any other refusal, such as `CSW-EXC-0001`: asks the Guest to check the address and send it again.
- unavailable or failed: try again.

The input has no `name`. The `NO_REFUND_ADDRESS` branch leaves `FailedDetails`.

## Risks / Trade-offs

- A Refund Pending to Failed to Refunded sequence may surprise a Guest. The Failed section says the deposit is being returned (`REFUNDING`), and the proposal asks the human at the merge to confirm it (D1).
- An Exchange waits for ever with a Workflow open, until #34 adds the 7-day move. Temporal holds a waiting Workflow cheaply. The `Waiting with no signal` scenario pins this.
- The secret is sent in a POST body over the page's own origin (ADR-0023) and is never logged. The request record's `toString` redacts it, and a test checks that an answer body never carries it.
- The signal to a closed Workflow is lost, but logged at ERROR (D5), and covered by a test.

## Migration Plan

No schema change. Exchanges already in `REFUND_ADDRESS_MISSING` keep their Stage and now read Refund Pending. Their Workflows completed under #30, so giving an address hits D5's ERROR. No such Exchange exists outside tests.
