# Proposal

## Why

A Refund Address is screened when it comes in (#183), but a refund can be sent days later, and sanctions lists change in between. The user decided on #183 and #193 that every send to the Refund Address is screened afresh, through Kafka as ADR-0024 prescribes, and failing closed. This first slice of #193 (#201) adds compliance-service's screening topics, which #202 and #203 reuse, and screens the Exchange's own refunds.

## What Changes

- compliance-service consumes an address screening request (`AddressScreeningRequest`: Exchange ID, reference, Asset, address) from `compliance-address-screening-requests`. It has bounded retries and a dead-letter topic. It screens the address under the Recipient Address policy, records the screening under the reference, and publishes the decision (`AddressScreeningDecision`) on `compliance-address-screening-results` through the outbox, keyed by the Exchange ID. A redelivered request whose reference is on record screens nothing and publishes nothing again. A reference on record for another Exchange, Asset or address is dead-lettered.
- exchange-service puts a screening step before every send to the Refund Address that the Exchange makes itself:
  - the refund from custody, for every reason;
  - the refund from the holding wallet;
  - the retry of a failed refund, which sends under a new reference.

  An Activity enters `REFUND_SCREENING_TRIGGERED` and publishes the request under `{exchangeId}:REFUND_SCREENING_TRIGGERED:{n}`. The Workflow waits for the decision as a new signal, with `EXCHANGE_SCREENING_TIMEOUT`. A proceed for the address on file is applied by one Activity, which moves the Exchange through `REFUND_SCREENING_COMPLETED` and requests the refund transfer at once. That Activity reads the fee estimate, and is bounded and falls back to `REFUND_FAILED` as the refund request is today.
- Any other decision, or the timeout, stops the Exchange in `REFUND_SCREENING_FAILED` for an operator, logged at ERROR, with nothing sent. A late decision on the current reference is still applied. An operator's `RETRY` screens again under the next number. An operator's new Refund Address, admitted in that Stage, is screened in turn. A decision for an earlier reference, or for an address no longer on file, sends nothing.
- A retry of a failed refund screens again before it sends, instead of resending at once. A retry after a refund's timeout keeps its reference and is not screened, because it repeats the same send.
- The new Stages read as Refund Pending; `REFUND_SCREENING_FAILED` reads `delayed`.
- The Workflow change is behind `Workflow.getVersion("refund-screening", DEFAULT_VERSION, 1)`. The recorded histories replay, and new histories are recorded: a refund screened and sent, and a refusal followed by an operator's address.
- ADR-0024 gains a refinement for the screening before a refund, beside the cooldown deposit's: its retry after a refusal or a timeout asks under a new reference.

## Capabilities

### New Capabilities

- `refund-screening`: the fresh screening of the Refund Address before the Exchange sends its refund: the request, the wait and its stop, applying a decision, and the operator's retry or new address.

### Modified Capabilities

- `compliance-screening`: compliance-service answers address screening requests on Kafka.
- `exchange-refund`: the refund transfer follows a proceed. The operator's Refund Address is admitted in `REFUND_SCREENING_FAILED`.
- `exchange-operator-recovery`: the refund retry after a failure screens first, and `REFUND_SCREENING_FAILED` offers a retry.
- `exchange-workflow`: the Stage-to-Status mapping and the listed transitions gain the screening Stages.

## Impact

- `compliance-service-api`: two new contract records, with fixtures. They are additive, so japicmp passes.
- compliance-service: a new consumer binding, dead-letter binding and outbox route. It needs no new table: the address screening record already carries a reference.
- exchange-service:
  - the `Exchange` aggregate (new Stages, transitions and a `refund_screening` JSON column through a Flyway migration);
  - the command handler, a new Activity interface with its own name prefix, a new signal and result consumer;
  - the outbox mapping, the Workflow, the Ops Console's offers, configuration and the `harness.md` row.
- The change gates refunds, so the pull request waits for a human (step 8.3). It touches neither `custody-service/` nor `ledger-service/`.
