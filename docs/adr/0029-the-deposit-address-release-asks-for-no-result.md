# The Deposit Address release asks for no result

ADR-0024 makes every request the Exchange Workflow sends another service a wait for its result, with a timeout past which an operator is alerted, and the Architecture standard makes every such step a `{STEP}_TRIGGERED/_COMPLETED/_FAILED` triplet. Both exist so the Workflow can act on the outcome, and so that a request lost on the way leaves no Exchange hanging unseen. Once an Exchange has kept its Deposit Address through its cooldown (ADR-0004, #33), it asks custody-service to return the address to the pool with `ReleaseDepositAddressCommand`, which custody-service already consumes and answers with no result (#22). Neither reason applies to that request, so we exempt it (the user's decision on #33, 2026-12-06).

## What this means

- **The release is one Activity and no wait.** When the cooldown's durable timer fires, an Activity records on the Exchange when the release was requested and publishes `ReleaseDepositAddressCommand` through the outbox, keyed by the Exchange ID, in one transaction. The Workflow then completes. No Stage changes, no result is consumed and no timeout applies.
- **The exemption is for this request only, and holds while all of these do:**
  - nothing follows the release in the Workflow, so a result would have nothing to act on;
  - the Exchange's Status is already final (Finished or Refunded) or Expired with its late-deposit window over, so no Guest waits on it;
  - the release moves no funds;
  - custody-service's consumer is idempotent on the Exchange ID, never frees an address assigned to another Exchange since, retries a bounded number of times and dead-letters a request it cannot apply, for an operator (ADR-0014).

  A request that fails any of these is a triplet with a result wait, as ADR-0024 says.
- **`releasedAt` means requested.** The Exchange records when the release was published, not when custody-service freed the address.

## Considered Options

- **custody-service publishes a release result, and the Workflow waits for it with a timeout**: the shape ADR-0024 asks for. It changes custody-service's contract, makes the pool slot a full aggregate (ADR-0020 exempts it today), and adds an operator path for a state with no next step.
- **Release from a scheduled job in custody-service, with no request**: custody-service would need to know when each Exchange is finished with its address, which is exchange-service's to decide (ADR-0004, ADR-0008).

## Consequences

- A release custody-service dead-letters leaves the Exchange recorded as released while the slot stays assigned. custody-service's dead-letter alert brings in an operator, and the low-pool alert (#46) shows the slot it holds; no funds are at stake.
- A release lost before the outbox commits cannot happen: the record and the request commit together.
- Exchanges finished before #33 was deployed never ask for a release; an operator releases their addresses once, by publishing the command, which is safe to repeat.

An extra deposit (#39) refines this: a Deposit Address held at the cooldown's end for an open extra deposit is released by that deposit's Workflow when the last record closes, under the same conditions and through the same command, once.

A cooldown deposit (#168) refines it once more: settling one moves the cooldown's end to the settlement time plus the cooldown, and that deposit's Workflow releases the address at the new end, through the same command, once, unless the end has moved again or a record still keeps the address. The Exchange's Workflow, reaching the old end, records nothing; a release that runs before an end no deposit moved still fails and is retried, as before.
