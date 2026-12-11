# cooldown-deposit-review Specification

## Purpose

TBD - created by archiving change cooldown-deposit-review. Update Purpose after archive.

## Requirements

### Requirement: An operator decides the review of a held cooldown deposit
exchange-service SHALL answer `POST /ops/v1/exchanges/{exchangeId}/cooldown-deposits/{transferId}/review-decision` for an operator admitted by the operator key (ADR-0025), with an `Idempotency-Key` header of 3 to 36 visible ASCII characters and a body of an outcome (`REFUND` or `KEEP`) and a reason (not blank, at most 200 characters). It SHALL act on the `COOLDOWN` record of that transfer when the record is in `SCREENING_HELD` (the state a `HOLD` or a `REFUSE` leaves it in), and, for `REFUND` only, in `KEPT`. It SHALL answer 200 with the record's Ops Console view. A transfer with no `COOLDOWN` record on the Exchange SHALL be answered 404 `CSW-EXC-0042`; a decision on a record in any other state, and `KEEP` on a record already `KEPT`, SHALL be answered 409 `CSW-EXC-0043`, with nothing recorded in compliance-service or the audit trail and nothing published. An outcome other than `REFUND` or `KEEP`, `RELEASE` included, SHALL be answered 400 `CSW-EXC-0001`.

#### Scenario: Held deposit refunded
- **WHEN** an operator decides `REFUND` for a cooldown deposit in `SCREENING_HELD` whose screening the vendor answered (`FLAGGED`), on an Exchange with a Refund Address
- **THEN** the answer is 200, the record leaves `SCREENING_HELD` for `REFUND_DECIDED`, and its Workflow orders the refund to the Refund Address on file, less the fee estimate for BTC and ETH, as a screened cooldown deposit's refund is ordered

#### Scenario: Refused deposit refunded
- **WHEN** compliance-service answered `REFUSE` for a cooldown deposit, and an operator decides `REFUND`
- **THEN** the refund is ordered as for a held one

#### Scenario: Held deposit kept
- **WHEN** an operator decides `KEEP` for a cooldown deposit in `SCREENING_HELD`
- **THEN** the answer is 200, the record is `KEPT`, nothing is published but the Workflow's change signal, and the Deposit Address stays held for the record

#### Scenario: Kept deposit refunded later
- **WHEN** an operator decides `REFUND` for a record in `KEPT`
- **THEN** the record leaves `KEPT` and its refund is ordered

#### Scenario: Decision on a record in another state
- **WHEN** an operator decides `REFUND` or `KEEP` for a cooldown deposit in `SCREENING_TRIGGERED`, `REFUND_ADDRESS_MISSING` or `RETURN_POSTING_COMPLETED`, or decides `KEEP` for one in `KEPT`
- **THEN** the answer is 409 `CSW-EXC-0043`, compliance-service is not called, and no operator action is recorded

#### Scenario: Not a cooldown deposit
- **WHEN** the transfer ID names an `IRREGULAR` record, or no record of the Exchange
- **THEN** the answer is 404 `CSW-EXC-0042`

#### Scenario: Not admitted
- **WHEN** the request carries no operator key, or a wrong one
- **THEN** the answer is 401 `CSW-EXC-0002` and nothing changes

### Requirement: A REFUND re-screens a deposit held for an unavailable vendor
Before it applies a `REFUND`, exchange-service SHALL read the Exchange's compliance record from compliance-service and find the deposit screening under the record's latest screening reference. When that screening's result is `UNAVAILABLE`, the `REFUND` SHALL request the screening again under the next numbered reference instead of ordering the refund. A `PROCEED` SHALL then refund the deposit; a `HOLD` or `REFUSE` SHALL return it to `SCREENING_HELD`, sending nothing, for a new decision. A compliance record that cannot be read, or holds no screening under that reference, SHALL be answered 503 `CSW-EXC-0020` with nothing changed.

#### Scenario: Refund of a deposit held while the vendor was down
- **WHEN** an operator decides `REFUND` for a record held under `…:SCREENING:1`, whose screening the compliance record shows as `UNAVAILABLE`
- **THEN** the screening request `…:SCREENING:2` is published, no return is requested, and the record awaits screening

#### Scenario: Re-screen after a REFUND lets it proceed
- **WHEN** compliance-service then answers `PROCEED` for `…:SCREENING:2`
- **THEN** the refund to the Refund Address on file is ordered

#### Scenario: Re-screen after a REFUND holds it again
- **WHEN** compliance-service then answers `HOLD` for `…:SCREENING:2`
- **THEN** the record is `SCREENING_HELD` again, no return is requested, and a new decision is needed

#### Scenario: Compliance record unreadable
- **WHEN** compliance-service answers 503 to the compliance record read
- **THEN** the answer is 503 `CSW-EXC-0020`, no decision is recorded in compliance-service, and the record is unchanged

### Requirement: A held deposit is re-screened from the Ops Console
exchange-service SHALL answer `POST /ops/v1/exchanges/{exchangeId}/cooldown-deposits/{transferId}/re-screen`, with an operator's `Idempotency-Key` and a reason, by requesting the screening of a record in `SCREENING_HELD` again under the next numbered reference, when the compliance record shows its latest screening's result as `UNAVAILABLE`. No compliance decision SHALL be recorded for it. A record not in `SCREENING_HELD`, or held on a vendor's answer (`CLEAR` or `FLAGGED`), SHALL be answered 409 `CSW-EXC-0044` with nothing changed. A compliance record that cannot be read, or holds no screening under that reference, SHALL be answered 503 `CSW-EXC-0020` with nothing changed. The operator learns the screening's result from the Exchange's compliance record in the Ops Console.

#### Scenario: Re-screen of an unavailable hold
- **WHEN** an operator re-screens a record held under `…:SCREENING:1` whose screening the compliance record shows as `UNAVAILABLE`
- **THEN** the answer is 200, `…:SCREENING:2` is requested, and a `PROCEED` for it refunds the deposit

#### Scenario: Re-screen of a flagged hold
- **WHEN** an operator re-screens a record whose screening the compliance record shows as `FLAGGED`
- **THEN** the answer is 409 `CSW-EXC-0044`, nothing is published, and no operator action is recorded

### Requirement: Only screenings asked since the hold settle a re-screen
Once a record has been held, a screening decision SHALL change it only when its reference is one of those requested since the latest hold. A decision for an earlier reference, delivered again, SHALL change nothing.

#### Scenario: Old decision delivered during a re-screen
- **WHEN** a record re-screened under `…:SCREENING:2` receives again compliance-service's `HOLD` for `…:SCREENING:1`
- **THEN** the record still awaits `…:SCREENING:2`

### Requirement: A kept deposit stays blocked until a new decision
A record in `KEPT` SHALL refuse an operator's return or close with 409 `CSW-EXC-0040`, and an operator's retry with 409 `CSW-EXC-0041`. Its Workflow SHALL order no refund. It SHALL keep the Deposit Address until a `REFUND` decision settles it or the custody vendor reports its transfer dropped, in which case its drop Posting is requested. Its record SHALL show that a report is due from the `KEEP` on until an operator records when the report was made.

#### Scenario: Return of a kept deposit
- **WHEN** an operator orders the return of a record in `KEPT`
- **THEN** the answer is 409 `CSW-EXC-0040` and nothing is recorded

#### Scenario: Kept deposit at the cooldown's end
- **WHEN** the cooldown ends while a record is `KEPT`
- **THEN** the address is held for it and no release request is published

#### Scenario: Kept deposit dropped
- **WHEN** custody-service drops the transfer of a record in `KEPT`
- **THEN** the drop Posting `…:DROPPED:1` is requested

### Requirement: An operator records when the report on a kept deposit was made
exchange-service SHALL answer `POST /ops/v1/exchanges/{exchangeId}/cooldown-deposits/{transferId}/report`, with an operator's `Idempotency-Key` and a body of the time the report was made (not in the future) and a reason (not blank, at most 200 characters), by recording that time on a record that was kept and has no report recorded, and SHALL answer 200 with the record's view, showing the report as no longer due and when it was made. A record never kept, or whose report is already recorded under another key, SHALL be answered 409 `CSW-EXC-0045`. A time in the future SHALL be answered 400 `CSW-EXC-0001`.

#### Scenario: Report recorded
- **WHEN** an operator records a report made at `2026-12-12T10:00:00Z` for a kept record
- **THEN** the answer is 200 and the view shows the report not due, made at `2026-12-12T10:00:00Z`

#### Scenario: Report of a deposit never kept
- **WHEN** an operator records a report for a record in `SCREENING_HELD` that was never kept
- **THEN** the answer is 409 `CSW-EXC-0045`

### Requirement: Each review action changes state once per key
A review decision, re-screen or report posted again with the same `Idempotency-Key`, the same action and the same body SHALL answer 200 with the record's current view and SHALL change, record and publish nothing. The same key with another action or body, or a key already used by another order or review action of the Exchange's extra deposits, SHALL be answered 422 `CSW-EXC-0018` with nothing changed.

#### Scenario: Decision retried
- **WHEN** the same `KEEP` decision is posted twice with one key
- **THEN** both answers are 200, compliance-service holds one decision, and the audit trail holds one action

#### Scenario: Key reused for another outcome
- **WHEN** a `KEEP` is on record under a key and a `REFUND` is posted under that key
- **THEN** the answer is 422 `CSW-EXC-0018` and the record is still `KEPT`

### Requirement: A decision is recorded in compliance-service before it is applied
A `REFUND` or `KEEP` SHALL be recorded in compliance-service under the Exchange ID, the operator's `Idempotency-Key`, the outcome, the operator and the record's latest screening reference as its deposit reference, before the record changes. When compliance-service is unavailable the answer SHALL be 503 `CSW-EXC-0020` and the record SHALL be unchanged; a key compliance-service reports reused SHALL be answered 422 `CSW-EXC-0018`. A re-screen and a report SHALL NOT be recorded in compliance-service.

#### Scenario: Decision recorded with the deposit
- **WHEN** an operator decides `KEEP` for a record held under `…:SCREENING:1`
- **THEN** compliance-service records a `KEEP` decision with deposit reference `…:SCREENING:1`, and two decisions on one Exchange can be told apart by their deposit references

#### Scenario: compliance-service down
- **WHEN** compliance-service answers 503 to the decision on every try
- **THEN** the answer is 503 `CSW-EXC-0020` and the record is still `SCREENING_HELD`

### Requirement: Business tests play the cooldown deposit review end to end
exchange-service's business tests SHALL cover, through the public and Ops Console routes with compliance-service and custody-service stubbed:
- a held deposit refunded, with the Exchange reading Verifying while held and its own Status once refunded;
- a kept deposit that stays held, reads Verifying and refuses a return, and then has its report recorded;
- a deposit held for an unavailable vendor that is re-screened and then refunded;
- a decision refused from a state other than `SCREENING_HELD` or `KEPT`.

#### Scenario: Business tests run
- **WHEN** `make check` runs exchange-service's business tests
- **THEN** each of these flows passes
