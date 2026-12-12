# Proposal

## Why

#201 screens the Refund Address afresh before the Exchange's own refunds, and #202 does so before the Venue return. A cooldown deposit's refund still goes to the address on file with no fresh screening. That refund can come days after the address was given, and sanctions lists change in between. #193 asks that every send to the Refund Address is screened afresh and fails closed. This slice (#203) covers the extra deposit's refunds, reusing the screening topics #201 added.

## What Changes

- An extra deposit gets the step `ADDRESS` (its reference `…:ADDRESS:{n}`, short enough for the 64-character limit) with its triplet `REFUND_SCREENING_TRIGGERED`, `_COMPLETED` and `_FAILED`, and a copy of its latest screening (number, reference, address, state, decision).
- Wherever a cooldown deposit's refund to the Refund Address was ordered, the record now enters `REFUND_SCREENING_TRIGGERED` and publishes an address screening request under `{exchangeId}:X{hash}:ADDRESS:{n}`. The request goes through the outbox on the topic #201 uses. This covers:
  - the refund after screening proceeds (#168);
  - the refund after an operator's `REFUND` review decision (#169);
  - the refund once a Refund Address reaches a waiting record (#168, #170);
  - the refund from the holding wallet (#170), which includes its retry after a failure under the next `CLAIM` number.
- compliance-service's decision for an `X` reference reaches the extra deposit's Workflow, not the Exchange's. The Activity that applies a proceed for the current reference and the address on file moves the record through `REFUND_SCREENING_COMPLETED`. In the same transaction it requests the refund, from the Deposit Address or from the holding wallet. The fee estimate is read in that Activity, so the refund is requested as it was before.
- Any other decision stops the record in `REFUND_SCREENING_FAILED` for an operator, logged at ERROR. Nothing is sent, and the coins stay at the Deposit Address or in the holding wallet.
- Past the screening timeout the record is marked delayed for an operator. A late decision for the current reference is still applied.
- An operator's retry in either stop screens again under the next number. An operator may set another Refund Address while a record is stopped. That address is screened in turn, under the next number.
- The extra deposit's Workflow code is unchanged: the new step waits on the screening signal the Workflow already has. Its recorded histories replay, and new histories are recorded for each path the step adds.
- ADR-0024's #201 refinement gains the extra deposit's refunds.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `refund-screening`: adds the screening of a cooldown deposit's refunds, with its decision, stop, timeout, retry and new address.
- `extra-deposits`: the refund of a screened cooldown deposit is screened before it is ordered. The operator orders and the drop take in the new states. Address screening decisions with an `X` reference reach the extra deposit's Workflow.
- `cooldown-deposit-refund-pending`: a told record, and a claim from the holding wallet, is screened before it is sent. An operator may give another address to a record whose refund screening stopped.

## Impact

- exchange-service only:
  - the `ExtraDeposit` record (step, states, screening copy) and the `Exchange` aggregate (routing, operator address);
  - the command handler and stepper, and the extra deposit's screening Activity;
  - the routing of the address screening consumer;
  - a Flyway migration for the screening copy's JSON column and the api's `ExtraDepositStatus`;
  - tests, recorded histories, business tests, ADR-0024 and the `harness.md` row.
- compliance-service is untouched: its address screening contract and topics already carry any reference.
- The change gates a refund to a Guest, so the pull request waits for a human (step 8.3).
