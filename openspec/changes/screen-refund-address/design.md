# Design

## Context

- compliance-service's `POST /internal/v1/screenings/recipient-address` takes an Exchange ID, an Asset and an address. `RecipientAddressScreeningService.screen` answers with the first clear or flagged result on record for the same Exchange, Asset and address (`findFirstSettled`), else calls the vendor and records the result. An unavailable vendor is recorded as `UNAVAILABLE` (decision refuse by default) and is not settled, so a later call screens again. `address_screening` has no reference column.
- exchange-service calls it only from `ExchangeCreationService`, for the Recipient Address, through the `RecipientScreening` port (`ComplianceServiceScreeningAdapter`, retried while unavailable; an unusable answer counts as unavailable, 503 `CSW-EXC-0020`).
- A Refund Address comes in four ways, each in an HTTP request, none in an Activity:
  1. at creation (`ExchangeCreationService`)
  2. from the Guest (`RefundAddressService.give`, `POST /v1/exchanges/{id}/refund-address`)
  3. from an operator (`OperatorRefundAddressService.set`)
  4. from an operator releasing a held address (`OpsExchangeController.decideHeldRefundAddress`, which calls the transactional `ExchangeOperatorCommandHandler.decideHeldRefundAddress` directly)
- Each path validates the address with custody-service first, except the release, whose address was validated when the Guest gave it.

## Goals / Non-Goals

**Goals:**
- Screen the Refund Address on the send Asset on all four paths, before anything is recorded. Accept it only on proceed.
- Key each address screening by a reference: a replay answers its first settled result, and a new reference screens again.
- Keep the Recipient Address screening at creation working as today.

**Non-Goals:**
- The screening before each send (#193).
- The destination an operator types for a return (#187).
- Blocking and reporting a sanctioned hit to OFAC (owner's compliance question).

## Decisions

1. **The reference decides replay, and the stored address must match it.**
   - `screen(reference, exchangeId, asset, address)` looks up the first clear or flagged result under the reference (oldest first, as today, so a late unavailable result does not hide a settled one).
   - When one exists for the same Exchange, Asset and address (compared exactly), its decision is the answer and the vendor is not called.
   - When it exists for anything else, the call is refused with `ReusedScreeningReferenceException` (422 `CSW-CMP-0008`), and nothing is screened or recorded. This fails closed. For example: A screens proceed under R, the Exchange write then fails, and the same request key comes back with address B. Answering R's result would accept B unscreened.
   - With no settled result, the vendor is called and the result is recorded with the reference.
   - The old lookup by Exchange, Asset and address is removed.
   - *Alternative rejected:* a unique key on the reference. An unavailable result is recorded and then screened again under the same reference, so one reference can have several rows.

2. **Schema.** `V5__183_add_address_screening_reference.sql`:
   - adds `reference VARCHAR(128) utf8mb4_0900_bin NULL` after `exchange_id`
   - adds an index on `(reference, screened_at)`
   
   Rows from before have no reference and never answer a reference lookup. A creation replayed across the deploy screens its Recipient Address again, which is harmless. The column is nullable for those rows only; every new row has a reference, and the domain record requires it.

3. **References.** Each is derived from the request, so a replay repeats it and a new request does not. They are built by the domain class `ScreeningReferences`:
   - Recipient Address at creation: `<exchangeId>:RECIPIENT_ADDRESS`. A creation replay keeps its Exchange ID, so this matches today's behaviour.
   - Refund Address at creation: `<exchangeId>:REFUND_ADDRESS:CREATION`.
   - From the Guest: `<exchangeId>:REFUND_ADDRESS:G<h>`.
   - From an operator: `<exchangeId>:REFUND_ADDRESS:O<h>`.
   - Release: `<exchangeId>:REFUND_ADDRESS:R<h>`.
   - `<h>` is the first 16 hex characters of SHA-256 of the request's idempotency key, a newline and the address, so a key retried with another address after a refusal is screened afresh rather than colliding with the first address's record in compliance-service (422 `CSW-CMP-0008`); it keeps a 128-character key within the column (at most 36 + 16 + 1 + 16 = 69 characters).

4. **Where the screening runs.** Each path screens after its own checks (credentials, replay, state, custody validation) and before the transactional write, outside any transaction:
   - creation: after the Refund Address validation and before the Recipient screening, so both screenings come before `depositAddresses.assign`
   - `RefundAddressService.give`: after the replay check and validation
   - `OperatorRefundAddressService.set`: after the replay check and validation
   - release: a new `HeldRefundAddressService.decide` takes over the controller's call. It returns a replayed order as it is, screens only a `RELEASE`, on the send Asset, of the address the order names, and then calls the command handler. A `REFUSE` is not screened. The order names the held address, and the service checks `Exchange.requireHeldRefundAddress` before screening (409 `CSW-EXC-0039` for an address no longer held, with nothing screened); `decideHeldRefundAddress` checks it again in the transaction, so the address released is always the address screened.
   
   A replay returns before screening, so it does not screen again.

5. **Refusal.** Any decision but proceed throws `RefundAddressRefusedException.byScreening()`:
   - answered as 400 `CSW-EXC-0048` (`REFUND_ADDRESS_REFUSED`), message "The Refund Address cannot be used for an Exchange; give another address or contact support"
   - nothing is recorded on the Exchange, and on the release path no operator action is recorded either
   
   An unavailable compliance-service is retried by the adapter and then answers 503 `CSW-EXC-0020`, as at creation.

6. **Port.** `RecipientScreening` becomes `AddressScreening.screen(String reference, UUID exchangeId, Asset asset, String address)`. Recipient and Refund Addresses go through the same call: compliance-service's Recipient Address policy decides both, and the reference tells them apart in the record. The endpoint path stays `/recipient-address`, to keep the change small; the path names the policy.

7. **Compliance record.**
   - `ComplianceRecordResponse.RecipientAddressScreening` gains a nullable `reference`.
   - exchange-service's `ComplianceRecord` and `OpsComplianceRecordResponse` pass it through, so an operator can tell a Refund Address screening from a Recipient one.

8. **Website.** `CSW-EXC-0048` is shown beside the Refund Address field:
   - in `ExchangeFlow` (creation), with a screening message like the Recipient one
   - in `ExchangeStatus`, with the server's message

9. **Merge.** No path under `ledger-service/` or `custody-service/` changes, and nothing sends funds: this change only refuses addresses. The issue comment saying "the change also sends funds" was written before the split and applies to #193. The pull request merges after the gate.

## Risks / Trade-offs

- [Existing tests that create, give, set or release a Refund Address now meet a screening call] → The compliance stub in exchange-service's integration and business tests answers every address. Each such test class is checked to stub proceed, and the stub is made to answer the refund screening.
- [A vendor outage now also blocks a Guest from giving a Refund Address] → It is answered 503 and the Guest can try again. This is the decided fail-closed behaviour.
- [The endpoint is named for the Recipient Address but also screens Refund Addresses] → It is an internal call, and the reference names the role. A rename can come with #193 if wanted.
