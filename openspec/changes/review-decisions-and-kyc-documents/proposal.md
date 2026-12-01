# Proposal

## Why

A compliance operator closes a Verifying Exchange by releasing it or sending it to refund, and links the KYC documents a Guest emailed to support (user stories 68, 69, 74 and 109 of #3). Both must be on record in compliance-service, apart from the Exchange record, before exchange-service's Ops Console applies the decision to the Exchange (ADR-0014). compliance-service has the screening part of the compliance record (#11, #20) but nothing yet for review decisions or KYC documents (#37).

## What Changes

- A new internal route, `POST /internal/v1/compliance-records/{exchangeId}/review-decisions` (ADR-0017), records an operator's review decision, release or refund, with the operator's identity and the time, under an `Idempotency-Key` header. A repeat with the same key and the same decision answers with the decision on record and records nothing new; the same key with another decision is refused with 422.
- A new internal route, `POST /internal/v1/compliance-records/{exchangeId}/kyc-documents`, links a KYC document reference to an Exchange with the operator's identity and the time, under an `Idempotency-Key` header, with the same replay rules.
- `GET /internal/v1/compliance-records/{exchangeId}` also returns the Exchange's review decisions and KYC document links, oldest first.
- `compliance-service-client` offers both new calls.
- A Flyway migration adds the two append-only tables of the compliance record.

## Capabilities

### New Capabilities
- `compliance-review`: an operator's review decisions and KYC document links in an Exchange's compliance record, recorded through compliance-service's internal routes once per idempotency key, and returned by the compliance record read beside the screenings.

### Modified Capabilities
None. `compliance-screening`'s requirement for the compliance record read is unchanged; `compliance-review` adds what the same answer carries for the review.

## Impact

- compliance-service: domain (two append-only record entries, their repository port, a service and command handlers), infrastructure (JPA entities, repositories, mappers), application (controller routes, request validation, error code `CSW-CMP-0008` for a reused idempotency key), Flyway `V3__37`.
- compliance-service-api: request and response records, two new lists on `ComplianceRecordResponse` (no published baseline, so japicmp does not compare yet), fixtures.
- compliance-service-client: two new methods.
- No other service changes; exchange-service's Ops Console (#35 and later) is the caller.
