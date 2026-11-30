## 1. Scaffold compliance-service

- [x] 1.1 Copy exchange-service's build into `compliance-service/`, rename the modules, group and packages to `compliance`, and keep `gradle.properties` as a symlink to the root file
- [x] 1.2 Add `includeBuild 'compliance-service'` to `settings.gradle` and `complianceServiceApiBaselineVersion=` to `gradle.properties`
- [x] 1.3 Run `make fast` and confirm the new service's architecture tests and `verifySharedArchitectureRules` pass on it

## 2. Amount types

- [x] 2.1 Write the `Asset` tests (four Assets, coin, network, decimals), then `Asset`
- [x] 2.2 Write the `CryptoAmount` tests (decimal limit, null refused, addition within an Asset, addition across Assets refused), then `CryptoAmount`

## 3. Screening domain

- [x] 3.1 Write the `CompliancePolicy` tests (defaults; a configured hold on flagged), then `ScreeningResult`, `Decision` and `CompliancePolicy`
- [x] 3.2 Write the `RecipientAddressScreeningService` tests (clear, flagged, unavailable; repeat returns the recorded decision with no vendor call; repeat after unavailable screens again; each screening recorded with the Clock's time), then the `ScreeningProvider` and `ComplianceRecordRepository` ports, `AddressScreening` and the service

## 4. Compliance record

- [x] 4.1 Write the Flyway migration `V1__create_address_screening.sql`
- [x] 4.2 Write the JPA adapter integration test (save, then find the latest entry for an Exchange ID, Asset and address), then the entity, Spring Data repository, mapper and `ComplianceRecordRepositoryAdapter`

## 5. Didit adapter

- [x] 5.1 Add the per-JVM WireMock holder on a dynamic port and `DiditStubs` to the test fixtures
- [x] 5.2 Write the adapter integration test (request body and API key header; sanctions hit, HIGH and CRITICAL give flagged; UNKNOWN, LOW and MEDIUM give clear; PENDING, ERROR, 4xx, 5xx, timeout and an unreadable body give unavailable), then `DiditProperties` and `DiditScreeningAdapter`

## 6. Internal call

- [x] 6.1 Add the contract to `compliance-service-api`: request, response, `Asset`, `Decision`, `ApiError`
- [x] 6.2 Write the controller test with MockMvc (200 for each decision; 400 `CSW-CMP-0001` for a missing Exchange ID, unknown Asset or blank address), then the controller, its mapper, `GlobalExceptionHandler` and `CompliancePolicyProperties`
- [x] 6.3 Write the admission filter test (401 `CSW-CMP-0002` without admission; health reachable), then `CallerAdmission`, the deny-all production bean and `CallerAdmissionFilter`
- [x] 6.4 Write `ComplianceServiceClient` in `compliance-service-client`, with its test against WireMock

## 7. Business tests and documentation

- [x] 7.1 Write `RecipientAddressScreeningBusinessTest` through `ComplianceServiceClient`: clear proceeds, flagged refused, Didit unavailable refused, retry returns the recorded decision with one Didit call, and every result in the compliance record
- [x] 7.2 Add compliance-service to the layout table in `docs/agents/harness.md`
- [x] 7.3 Run `make check`. Confirm in its output that the domain rules, JaCoCo and PIT ran against compliance-service's domain, and that the amount rule sees the real `CryptoAmount`

## 8. Admitted routes (ADR-0017)

- [x] 8.1 Record the decision on how one service is admitted to another's internal API in an ADR (ADR-0017)
- [ ] 8.2 Move the route to `/internal/v1/screenings/recipient-address` in the controller, `ComplianceServiceClient` and their tests, and drop the client's extra headers, with a client test that no `Authorization` header is sent
- [ ] 8.3 Write the route-list test and the refused-path integration and business tests, then add Spring Security with `SecurityConfiguration` and `NotAdmittedEntryPoint`, and remove `CallerAdmission`, `CallerAdmissionFilter` and `TestCallerAdmission`
- [ ] 8.4 Run `make check`
