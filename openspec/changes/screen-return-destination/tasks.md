# Tasks

## 1. compliance-service: a screening names an Exchange or an unassigned deposit

- [ ] 1.1 `RecipientAddressScreeningRequest`: nullable `exchangeId`, new nullable `unassignedDepositId`, a constraint requiring exactly one; `ScreeningDecisionResponse` echoes `unassignedDepositId`; invalid-request provider cases
- [ ] 1.2 `V6` migration: `address_screening.exchange_id` nullable, `unassigned_deposit_id CHAR(36) NULL`; entity, mapper and domain `AddressScreening` carry the deposit id; `screens(...)` compares the subject
- [ ] 1.3 `RecipientAddressScreeningService` and the controller pass the subject; unit, integration and business tests for a deposit screening, both-or-neither 400, and a reference reused for another subject

## 2. exchange-service: screen the return destination

- [ ] 2.1 `AddressScreening.screenForUnassignedDeposit`, the adapter sending `unassignedDepositId` and checking the echo; adapter integration test
- [ ] 2.2 `ScreeningReferences.extraDepositReturn` and `unassignedDepositReturn`; unit tests
- [ ] 2.3 `ReturnDestinationRefusedException`, `ErrorCodes.RETURN_DESTINATION_REFUSED` (49), handler 400; `OperatorActionType.RETURN_DESTINATION_REFUSED` in the domain and the api
- [ ] 2.4 A command-handler method recording the refusal in its own transaction for each subject
- [ ] 2.5 `ExtraDepositReturnService.orderReturn` and `UnassignedDepositReturnService.requestReturn` screen after the checks and before the write; unit tests for proceed, hold, refuse, replay
- [ ] 2.6 Integration tests on the two ops routes (refused 400 with the action recorded, 503 records nothing), and proceed stubs for existing return tests
- [ ] 2.7 Business tests: a refused and a cleared return for each deposit kind

## 3. Docs

- [ ] 3.1 `docs/agents/harness.md` rows for compliance-service and exchange-service
