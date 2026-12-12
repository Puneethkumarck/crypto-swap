## Why

Every refund sends coins to the Refund Address, but only the Recipient Address is screened (at creation); a Refund Address is only checked for its format. Sending funds to a sanctioned address is a violation under OFAC's 2021 virtual currency guidance, so the Refund Address must be screened when it comes in, as the Recipient Address is (#183, decided 2026-12-11 and 2026-12-12). compliance-service also answers a repeated screening of the same Exchange, Asset and address with the first result, which would make the fresh screening before each send (#193) a no-op; it must key each screening by a reference instead.

## What Changes

- compliance-service's address screening takes a **reference**. The first clear or flagged result recorded under a reference answers every later screening with that reference; a new reference screens again. A reference reused for another Exchange, Asset or address is refused (422 `CSW-CMP-0008`, as a reused idempotency key) and nothing is screened. The reference is recorded with the result and shown in the compliance record. **BREAKING** for the internal call: the reference is required.
- exchange-service screens the Refund Address, on the send Asset, in every way it comes in: at creation, from the Guest on the status page, from an operator setting it, and when an operator releases a held address (#135). Each request has its own reference; a replay of the same request repeats it.
- An address with any decision but proceed is not accepted and nothing is recorded on the Exchange: 400 `CSW-EXC-0048` for the Guest and the operator. An unavailable compliance-service answers 503 `CSW-EXC-0020`, as at creation.
- The Recipient Address is screened at creation as today, under a reference derived from the Exchange ID.
- The website shows `CSW-EXC-0048` beside the Refund Address field, on the form and on the status page.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `compliance-screening`: the address screening is keyed by a reference, which is recorded and shown in the compliance record.
- `exchange-creation`: creation screens a Refund Address, and the Recipient Address under its reference.
- `exchange-refund`: a Refund Address from the Guest, from an operator, or released from hold is screened before it is accepted.
- `exchange-creation-website`: `CSW-EXC-0048` is shown beside the Refund Address field.
- `exchange-status-page`: `CSW-EXC-0048` is shown beside the Refund Address field.
- `ops-console-exchanges`: the compliance record's address screenings carry their reference.

## Impact

- compliance-service: `compliance-service-api` request and record response (a `reference` field), the screening service and its repository query, a Flyway migration adding `address_screening.reference`, the error code.
- exchange-service: the `RecipientScreening` port takes a reference; `ExchangeCreationService`, `RefundAddressService`, `OperatorRefundAddressService` and a new service in front of the held-address decision screen the Refund Address; a new error code and exception; the Ops compliance record carries the reference.
- website: two error-code cases.
- No Workflow, Activity or Kafka change, and no funds move: the screening before each send is #193.
