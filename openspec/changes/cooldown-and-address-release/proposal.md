# Proposal

## Why

Deposit Addresses are reused, so the pool stays bounded (ADR-0004, #3 story 75), but no Exchange ever gives its address back: the Workflow ends at Finished, Refunded or the end of the late-deposit window and the address stays assigned for good. custody-service already consumes the release request (#22); the Exchange Workflow must keep the address through a cooldown and then ask for the release (ADR-0008, ADR-0024: the cooldown is a Workflow timer). Issue #33, with the decisions recorded on it on 2026-12-06; the refund of deposits during the cooldown was split to #140.

## What Changes

- The Exchange Workflow starts a cooldown when the Exchange is finished with its address: once the payout's Posting result is applied (Finished), once the refund's Posting result is applied (Refunded), and when the late-deposit window ends with no deposit (Expired). Its length is configuration, `EXCHANGE_DEPOSIT_ADDRESS_COOLDOWN`, 7 days by default.
- The Exchange record keeps the cooldown: when it ends, and, once settled, when the release was requested or which transfer kept the address.
- When the cooldown's durable timer fires, an Activity records the release and publishes custody-service's `ReleaseDepositAddressCommand` through the outbox, keyed by the Exchange ID, in one transaction; run again it changes nothing, so each address is released once. The Workflow then completes.
- A deposit of a transfer other than the Exchange's own deposit, seen after the deposit was confirmed or after an Expired Exchange's window ended and not dropped since, keeps the address: no release is requested, an Activity records the transfer on the cooldown and logs at ERROR, with the Exchange ID and the transfer ID, that an operator must return it, and the Workflow completes. Refunding such deposits is #140.
- A new ADR exempts the release from ADR-0024's result wait and the Architecture standard's triplet: the release asks for no result, as custody-service's contract already says. ADR-0024 gets a note pointing to it.
- Requirements that said the Workflow completes once the payout's or the refund's Posting result is applied, or once the late-deposit window ends, now say the cooldown follows.

## Capabilities

### New Capabilities

- `deposit-address-cooldown`: the cooldown an Exchange keeps its Deposit Address through, its configuration, the release request to custody-service, and a deposit during it keeping the address for an operator.

### Modified Capabilities

- `exchange-workflow`: the Workflow runs the cooldown after the payout's or the refund's Posting result and after the late-deposit window ends, instead of completing there.
- `exchange-payout`: the payout Posting's result is followed by the cooldown, not the Workflow's completion.
- `exchange-refund`: the refund Posting's result is followed by the cooldown, not the Workflow's completion.
- `exchange-approval`: a refund after Awaiting Approval, once its Posting is recorded, is followed by the cooldown.
- `exchange-deposit`: a late deposit that is dropped leaves the Exchange Expired, and its cooldown starts when the window ends.

## Impact

- exchange-service: the Exchange aggregate and a JSON column (Flyway migration), `ExchangeCommandHandler`, a new Activity interface on the worker, `ExchangeWorkflowImpl`, `ExchangeProperties` and `application.yml`, the outbox publisher, mapper and routing for `ReleaseDepositAddressCommand` (custody-service's `-api` contract, unchanged).
- Workflow code changes for Exchanges whose Workflow is still running at deploy: only steps after the points where it used to complete are added, so an Exchange's recorded history replays unchanged (#132 covers versioning in general).
- Docs: a new ADR, a note in ADR-0024, the exchange-service row of `docs/agents/harness.md`, and the learnings entry that says every request waits for a result.
- custody-service-api's `testFixtures` gains a fixture method for the release command of a given Exchange ID (the Testing standard takes another service's contract objects from its `-api` fixtures); its main code and contract are unchanged. That path is under `custody-service/`, so the pull request waits for a human under step 8.3 of `/issue-to-pr`, although no funds move.
