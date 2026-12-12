## Why

An operator returns an extra deposit (#39) or an unassigned deposit (#44) to an address they type. custody-service checks only that address's format, so funds can be sent to an address nobody screened. #183 screens every Refund Address; the decision of 2026-12-11 on #183 extends the same screening to these typed destinations (#187).

## What Changes

- exchange-service screens the destination of each return order with compliance-service after the order's own checks (replay, state, custody-service's validation) and before the order is recorded, under a reference of its own that changes with the order's key and address, so each new order is screened afresh and a redelivered one once.
- Any decision but proceed refuses the order with 400 `CSW-EXC-0049` ("The return destination cannot be used; give another address or contact support"), logs it, and records the operator action `RETURN_DESTINATION_REFUSED` against the subject (the Exchange for an extra deposit, the unassigned deposit for an unassigned one). Nothing else is recorded and nothing is sent.
- compliance-service accepts an address screening that names an unassigned deposit instead of an Exchange: the request carries exactly one of `exchangeId` and `unassignedDepositId`, and the decision echoes it.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `compliance-screening`: an address screening names an Exchange or an unassigned deposit.
- `extra-deposits`: a return's destination is screened before the return is ordered.
- `unassigned-deposits`: a return's destination is screened before the return is requested.
- `operator-audit-trail`: a return refused by screening is recorded.

## Impact

- compliance-service: `RecipientAddressScreeningRequest` and `ScreeningDecisionResponse` (api), `AddressScreening`, `RecipientAddressScreeningService`, the `address_screening` table (`exchange_id` nullable, new `unassigned_deposit_id`).
- exchange-service: `ExtraDepositReturnService`, `UnassignedDepositReturnService`, the `AddressScreening` port and its compliance adapter, `ScreeningReferences`, `OperatorActionType` (domain and api), `ErrorCodes`, `GlobalExceptionHandler`, and every test that orders a return (they need a proceed stub for the destination).
- The pull request changes the path that sends funds out to an operator's address, so it stays open for a human after the gate.
