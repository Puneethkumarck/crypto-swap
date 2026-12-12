## 1. compliance-service: screening keyed by a reference

- [ ] 1.1 `compliance-service-api`: add a required `reference` (not blank, at most 128 characters) to `RecipientAddressScreeningRequest` and a nullable `reference` to `ComplianceRecordResponse.RecipientAddressScreening`; update their fixtures and the invalid-request provider; request validation tests first
- [ ] 1.2 Flyway `V5__183_add_address_screening_reference.sql` (nullable `reference` after `exchange_id`, byte-for-byte collation, index on `(reference, screened_at)`); `AddressScreening` carries a required reference; entity, mapper and `ComplianceRecordRepository.findFirstSettledByReference` replace `findFirstSettled`; repository adapter integration test first
- [ ] 1.3 `RecipientAddressScreeningService.screen(reference, exchangeId, asset, address)`: first settled result under the reference answers when Exchange, Asset and address match exactly, `ReusedScreeningReferenceException.forAnotherAddress` otherwise, else screen and record with the reference; unit tests first (redelivery, new reference, unavailable then clear, late unavailable, other address, letter case)
- [ ] 1.4 `GlobalExceptionHandler` answers `ReusedScreeningReferenceException` with 422 `CSW-CMP-0008`; controller, mapper and record mapper pass the reference; `InternalScreeningControllerIntegrationTest` and the compliance-record controller test first
- [ ] 1.5 `RecipientAddressScreeningBusinessTest`: a redelivered reference screens once; a new reference screens again

## 2. exchange-service: the port and creation

- [ ] 2.1 Rename the `RecipientScreening` port to `AddressScreening.screen(reference, exchangeId, asset, address)`; the adapter sends the reference; static reference builders on `Exchange` (`recipientScreeningReference`, `refundScreeningReference(source, key)`); adapter integration test and reference unit tests first
- [ ] 2.2 `RefundAddressRefusedException.byScreening()` answered 400 `CSW-EXC-0048` (`REFUND_ADDRESS_REFUSED`) by `GlobalExceptionHandler`
- [ ] 2.3 `ExchangeCreationService` screens a Refund Address on the send Asset before the Recipient Address, both before the Deposit Address; unit tests first (refused, held, none given, references)

## 3. exchange-service: the Guest, the operator and the release

- [ ] 3.1 `RefundAddressService.give` screens after validation, under the `G` reference; unit tests first (refused, hold, proceed, replay not screened)
- [ ] 3.2 `OperatorRefundAddressService.set` screens after validation, under the `O` reference; unit tests first
- [ ] 3.3 New `HeldRefundAddressService.decide`: replay returned, `RELEASE` screened under the `R` reference on the held address, `REFUSE` not screened; `ExchangeOperatorCommandHandler.decideHeldRefundAddress` takes the screened address and answers `ConcurrentChangeException` when the held address differs; the controller calls the service; unit tests first
- [ ] 3.4 The compliance record's address screening carries its reference into `ComplianceRecord` and `OpsComplianceRecordResponse`; mapper tests first
- [ ] 3.5 Integration tests: the Guest, operator, release and creation routes answer 400 `CSW-EXC-0048` with nothing recorded when the compliance stub refuses; every existing integration and business test that creates with, gives, sets or releases a Refund Address has the compliance stub answer proceed for it

## 4. website

- [ ] 4.1 `ExchangeFlow` shows `CSW-EXC-0048` beside the Refund Address field with the screening message; `ExchangeStatus` shows its message beside the field; tests first

## 5. Docs

- [ ] 5.1 `docs/agents/harness.md` service rows: compliance-service keys address screenings by reference; exchange-service screens the Refund Address on its four paths (#183)
