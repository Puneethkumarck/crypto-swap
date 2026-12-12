## Context

#183 put an `AddressScreening` port in exchange-service, a compliance-service route keyed by a `reference`, and `ScreeningReferences`. Returns of extra deposits (`ExtraDepositReturnService.orderReturn`) and of unassigned deposits (`UnassignedDepositReturnService.requestReturn`) are reached only from the Ops controllers, in an HTTP request, so ADR-0024 (no HTTP from Activities) is not touched. An unassigned deposit has no Exchange, and compliance-service's address screening requires an `exchangeId`.

## Goals / Non-Goals

**Goals:** screen the typed destination of every return order afresh; refuse anything but proceed; record the refusal in the operator audit trail; key an unassigned deposit's screening by the deposit.

**Non-Goals:** screening before each send (#193); changing the Refund Address screening of #183; an Ops Console UI (there is none in this repo: "the Ops Console shows" means the API error code and message).

## Decisions

1. **The subject of an address screening.** `RecipientAddressScreeningRequest` gains a nullable `unassignedDepositId`; `exchangeId` becomes nullable; a class-level constraint requires exactly one (400 otherwise). `ScreeningDecisionResponse` echoes both. The `address_screening` table makes `exchange_id` nullable and adds `unassigned_deposit_id CHAR(36) NULL`. `AddressScreening.screens(...)` compares the subject (both ids), the Asset and the address, so a reference reused for another subject is still refused (422 `CSW-CMP-0008`). The compliance record read by Exchange is unchanged: a deposit's screening has no `exchange_id` and is not in any Exchange's record. Reusing `exchangeId` to carry the deposit id was rejected: compliance records are read by that column.
2. **References.** Following the #183 learning, the reference changes with the order's key and the address:
   - extra deposit: `<exchangeId>:RETURN_DESTINATION:X<h>` where `<h>` is the first 16 hex characters of SHA-256 of the deposit id, the key and the address, joined by newlines;
   - unassigned deposit: `<depositId>:RETURN_DESTINATION:U<h>` where `<h>` hashes the key and the address.
   At most 36 + 20 + 16 = 72 characters, within the 128-character column. A new order (another key or address) gets a new reference, so its screening is fresh; a redelivered order reuses its reference and screens once.
3. **Where the screening runs.** After the replay check, the returnable check and custody-service's validation, before the fee estimate and the transactional write, outside any transaction. A replay is answered as it is and not screened.
4. **The refusal.** Any decision but proceed: log at INFO, record one `OperatorAction` `RETURN_DESTINATION_REFUSED` with the ordering operator, the subject (`EXCHANGE`/exchangeId for an extra deposit, `UNASSIGNED_DEPOSIT`/depositId for an unassigned one) and the order's reason, in its own transaction through a command handler, then throw `ReturnDestinationRefusedException` from the service, outside that transaction, so the record is committed. This is the only write, so ADR-0026 (change and record in one transaction) is not at stake: there is no change. A retry of the same refused order records another action; each attempt is an operator's act, so this is accepted. When compliance-service is unavailable the answer is 503 `CSW-EXC-0020` and nothing is recorded. The action name fits `exchange_operator_action.action VARCHAR(32)`.
5. **Error code.** 400 `CSW-EXC-0049`, a new code, so the refusal is told apart from an invalid address (`CSW-EXC-0016`-style custody refusals).
6. **Port.** `AddressScreening` gains `screenForUnassignedDeposit(reference, depositId, asset, address)`; the adapter sends the request with `unassignedDepositId` and checks the echoed subject as it checks the Exchange today.
7. **Merge.** This changes the path that sends funds to an address an operator typed. Under `/issue-to-pr` step 8.3 the pull request stays open for a human once the gate passes.

## Risks / Trade-offs

- Every existing test that orders a return now reaches compliance-service; each needs a proceed stub for its destination, or WireMock's 404 becomes a 500. The business tests' `givenEveryCheckPasses` and the return tests' setups get those stubs.
- Two operators ordering the same return at the same moment could both be screened; the second write is refused by the existing replay and state checks.
