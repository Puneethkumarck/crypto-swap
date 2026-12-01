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
- [x] 8.2 Move the route to `/internal/v1/screenings/recipient-address` in the controller, `ComplianceServiceClient` and their tests, and drop the client's extra headers, with a client test that no `Authorization` header is sent
- [x] 8.3 Write the route-list test and the refused-path integration and business tests, then add Spring Security with `SecurityConfiguration` and `NotAdmittedEntryPoint`, and remove `CallerAdmission`, `CallerAdmissionFilter` and `TestCallerAdmission`
- [x] 8.4 Run `make check`

## 9. Review round 1

- [x] 9.1 Write the JPA adapter tests (a late unavailable entry after a clear one; addresses differing only in case), then look up the first clear or flagged entry and store the address with a binary collation
- [x] 9.2 Write the adapter tests for a SCREENED answer without `sanctions_hit` or with a missing or unlisted severity, then map it to unavailable
- [x] 9.3 Assert that an invalid request, an unknown Asset and a refused path record nothing and call no vendor
- [x] 9.4 Move to the standard's packages and names (`domain.screening.model.core`, `infrastructure.db.screening` with `mapper`, `infrastructure.client.didit`, `InternalScreeningController`)
- [x] 9.5 Rename the migration to `V1__11_create_address_screening.sql`, with `CHAR(36)` UUID columns mapped by `@JdbcTypeCode(VARCHAR)` and ids made in the domain by `uuid-creator`
- [x] 9.6 Add `ErrorCodes` (one code per kind of failure), `ApiErrors` with `documentLink` from `application.api.error-docs-url`, the reason phrase on 500, and 4xx logged at INFO
- [x] 9.7 Replace the hand-rolled clients with OpenFeign: `DiditFeignClient` behind the adapter, and the standard's client module with its auto-configuration; `ComplianceServiceException.error()` returns an `Optional`
- [x] 9.8 Add the fixtures, the invalid-request provider, `StubDefinition` with one stub definition per Didit endpoint, and `RestControllerAbstractTest`
- [x] 9.9 Run `make check`

## 10. Actuator on a management port (ADR-0018)

- [x] 10.1 Write the tests first: the route-pinning test pins two lists; the integration test refuses `/actuator/health`, `/actuator/health/liveness`, `/actuator/env` and `/actuator/prometheus` on the application port; the business tests read `@LocalManagementPort` and show the probes, health, info and the scrape answer on the management port and are refused on the application port
- [x] 10.2 Set `management.server.port: ${MANAGEMENT_PORT:8081}` and enable the probe groups in `application.yml`, `0` in both test profiles; drop `HEALTH_ROUTES` and admit `EndpointRequest.toAnyEndpoint()` only for a request on the management port
- [x] 10.3 Run `make check`

## 11. Vendor failures split (ADR-0019)

- [x] 11.1 Write the tests first: the adapter gives unavailable for 5xx, 429 and 418 and throws for 400, 401, 403, 404, 409 and 422, logging Didit's answer at ERROR without the API key; the service records nothing when the provider throws; the controller answers a 429 with refuse recorded as unavailable and a Didit 401, 403 or 400 with a sanitised 500 `CSW-CMP-0007` and nothing recorded; the business test and the client test see that 500 with its `ApiError`; `ErrorCodesTest` pins `CSW-CMP-0007`
- [x] 11.2 Add `InternalException` and `ScreeningProviderClientException` in `domain.exceptions`, throw it from `DiditScreeningAdapter` for a 4xx other than 429 and 418, add `ErrorCodes.SCREENING_PROVIDER_REFUSED` and map it in `GlobalExceptionHandler`
- [x] 11.3 Update the spec and the design, citing ADR-0019
- [x] 11.4 Run `make check`

## 12. Final review

- [x] 12.1 Write the tests first: the contract refuses an address not shaped for its Asset's network (wrong network, surrounding spaces, wrong length, mixed-case bech32) and accepts Base58, bech32 and EIP-55 shapes; the JPA adapter tells addresses apart by trailing spaces; the adapter gives unavailable when the connection to Didit breaks; the adapter refuses to start on an empty or unlisted flagged severity; a business test with the base timeouts gets refuse through the client from a Didit slower than the client's read timeout; the controller test compares the whole recorded entry
- [x] 12.2 Add `@RecipientAddressFormat` and drop `@Size`; move the address column to `utf8mb4_0900_bin`; check the configured flagged severities in the adapter; set Didit's timeouts to 1000 ms connect and 3000 ms read; read the policy and the flagged severities from environment variables
- [x] 12.3 Give `AddressScreening` a package-private builder, `createNew` and a `publicId`; build the fixtures through `createNew`; build `ScreeningProviderClientException` through `refused`
- [x] 12.4 Move the transaction to `AddressScreeningQueryHandler` and `AddressScreeningCommandHandler`, called by the non-transactional service; drop `@Transactional` from the JPA adapter
- [x] 12.5 Move the screening and route-admission business tests under `application`
- [x] 12.6 Run `make check`

