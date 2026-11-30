## 1. Scaffold compliance-service

- [ ] 1.1 Copy exchange-service's build into `compliance-service/`, rename the modules, group and packages to `compliance`, and keep `gradle.properties` as a symlink to the root file
- [ ] 1.2 Add `includeBuild 'compliance-service'` to `settings.gradle` and `complianceServiceApiBaselineVersion=` to `gradle.properties`
- [ ] 1.3 Run `make fast` and confirm the new service's architecture tests and `verifySharedArchitectureRules` pass on it

## 2. Amount types

- [ ] 2.1 Write the `Asset` tests (four Assets, coin, network, decimals), then `Asset`
- [ ] 2.2 Write the `CryptoAmount` tests (decimal limit, null refused, addition within an Asset, addition across Assets refused), then `CryptoAmount`

## 3. Screening domain

- [ ] 3.1 Write the `CompliancePolicy` tests (defaults; a configured hold on flagged), then `ScreeningResult`, `Decision` and `CompliancePolicy`
- [ ] 3.2 Write the `RecipientAddressScreeningService` tests (clear, flagged, unavailable; repeat returns the recorded decision with no vendor call; repeat after unavailable screens again; each screening recorded with the Clock's time), then the `ScreeningProvider` and `ComplianceRecordRepository` ports, `AddressScreening` and the service

## 4. Compliance record

- [ ] 4.1 Write the Flyway migration `V1__create_address_screening.sql`
- [ ] 4.2 Write the JPA adapter integration test (save, then find the latest entry for an Exchange ID, Asset and address), then the entity, Spring Data repository, mapper and `ComplianceRecordRepositoryAdapter`

## 5. Didit adapter

- [ ] 5.1 Add the per-JVM WireMock holder on a dynamic port and `DiditStubs` to the test fixtures
- [ ] 5.2 Write the adapter integration test (request body and API key header; sanctions hit, HIGH and CRITICAL give flagged; UNKNOWN, LOW and MEDIUM give clear; PENDING, ERROR, 4xx, 5xx, timeout and an unreadable body give unavailable), then `DiditProperties` and `DiditScreeningAdapter`

## 6. Internal call

- [ ] 6.1 Add the contract to `compliance-service-api`: request, response, `Asset`, `Decision`, `ApiError`
- [ ] 6.2 Write the controller test with MockMvc (200 for each decision; 400 `CSW-CMP-0001` for a missing Exchange ID, unknown Asset or blank address), then the controller, its mapper, `GlobalExceptionHandler` and `CompliancePolicyProperties`
- [ ] 6.3 Write the admission filter test (401 `CSW-CMP-0002` without admission; health reachable), then `CallerAdmission`, the deny-all production bean and `CallerAdmissionFilter`
- [ ] 6.4 Write `ComplianceServiceClient` in `compliance-service-client`, with its test against WireMock

## 7. Business tests and documentation

- [ ] 7.1 Write `RecipientAddressScreeningBusinessTest` through `ComplianceServiceClient`: clear proceeds, flagged refused, Didit unavailable refused, retry returns the recorded decision with one Didit call, and every result in the compliance record
- [ ] 7.2 Add compliance-service to the layout table in `docs/agents/harness.md`
- [ ] 7.3 Run `make check`. Confirm in its output that the domain rules, JaCoCo and PIT ran against compliance-service's domain, and that the amount rule sees the real `CryptoAmount`

## 8. Caller admission (waits on the open question in design.md)

- [ ] 8.1 Record the decision on how one service is admitted to another's internal API in an ADR
- [ ] 8.2 Implement the chosen `CallerAdmission` in place of the deny-all bean, with its tests, and send the credential from `ComplianceServiceClient`
