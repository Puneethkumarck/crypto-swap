# Tasks

## 1. Build skeleton

- [x] 1.1 Create `custody-service/` from exchange-service's build files and modules, renamed to `com.cryptoswap.custody`, with the `gradle.properties` symlink, no Kafka starter or container, and `includeBuild 'custody-service'` in the root `settings.gradle`; add `custodyServiceApiBaselineVersion=` to `gradle.properties`; verify `make fast` builds the three new modules and `verifySharedArchitectureRules` passes
- [x] 1.2 Add `CustodyServiceApplication`, the layer `package-info.java` files, base `application.yml` (port 8080, MySQL from environment variables), `application-local.yml`, `TestcontainersConfiguration` (MySQL only), `FullContextIntegrationTest`, `TestUtils` and a context test showing MySQL is reached and Flyway left nothing pending; verify with the integration suite
- [x] 1.3 Add `ArchitectureTest` (verbatim), `CryptoSwapArchitectureTest` and `TestPackageArchitectureTest` at `com.cryptoswap.custody`; add a row for custody-service to the layout table in `docs/agents/harness.md`; verify `make fast` passes

## 2. Dependencies

- [x] 2.1 Add `springCloudVersion=2026.0.0` and `uuidCreatorVersion` to `gradle.properties`; import the Spring Cloud BOM in custody-service; add OpenFeign to the application and `-client` modules, `spring-boot-starter-security` to the application, and uuid-creator; verify the context test still starts (Spring Cloud's compatibility check accepts Boot 4.2.0) and `verifyVersionPins` passes

## 3. Access (ADR-0017)

- [x] 3.1 Test-first `SecurityConfig` with pinned `PUBLIC_ROUTES` (empty) and `INTERNAL_ROUTES` (`/internal/v1/**`), CSRF off, stateless, ERROR dispatch permitted, everything else denied; verify a unit test pins both lists and a MockMvc test shows a `PUT` under `/internal/v1/` reaches its handler without a credential while `/actuator/health`, `/v1/guest/x` and `/internal/v2/x` get 403
- [x] 3.2 Replace the copied health business test with an access business test over real HTTP on the random port: `/actuator/health` and `/internal/v2/x` refused with 403; verify `businessTest` passes

## 4. Domain amounts

- [x] 4.1 Test-first `Network`, `Asset` (four Assets, network, decimals) and `CryptoAmount` (extra scale refused, cross-Asset arithmetic refused) in `domain.common.model`; verify unit tests pass and PIT runs on them
- [x] 4.2 Confirm the gates switched on with the first domain class: the standard's two domain rules select classes, JaCoCo and PIT ran against the domain, and the amount rule fires on the real `CryptoAmount` (a deliberate class using `CryptoAmount` beside `Money` fails `make fast`, then is removed)

## 5. Address validation

- [x] 5.1 Test-first `AddressFormat` per network (Bitcoin base58 and bech32, Ethereum hex) and the `Wallet` port with `WalletServerException`, `WalletClientException` and `WalletResponseException`; verify unit tests cover each pattern's accepted and refused examples
- [x] 5.2 Test-first `AddressValidator`: `WRONG_FORMAT` without calling the Wallet, `NOT_VALID_ON_NETWORK` when the Wallet refuses, valid otherwise; verify the unit tests cover each scenario of `specs/address-validation`

## 6. Deposit Address pool

- [x] 6.1 Test-first `DepositAddress` (`createNew`, `assignTo` with the injected `Clock`), `PoolCapacities`, `DepositAddressPool`, the pool exceptions and the `DepositAddressRepository` port; verify unit tests
- [x] 6.2 Test-first `DepositAddressCommandHandler` (transactional steps, no Wallet) and `DepositAddressService` (calls the Wallet between them): replay returns the same address, other Asset refused, free address reused, Wallet asked only below capacity and with no transaction open, empty pool refused without a Wallet call, a concurrent assignment for the same Exchange replayed; and `DepositAddressPoolQueryHandler` (capacity, remaining); verify unit tests cover each scenario of `specs/deposit-address-pool`
- [x] 6.3 Add the Flyway migration, JPA entities, Spring Data repositories with the pool row lock, the MapStruct entity mapper and `DepositAddressRepositoryAdapter`; verify integration tests on MySQL: holder and assignment time recorded, address unique across Assets, same Exchange ID in parallel gives one address, two Exchange IDs racing for the last slot give one address and one pool-empty refusal, one Exchange ID with two Assets in parallel gives one address and one 422; the adapter tests roll back, the concurrency tests do not

## 7. BitGo adapter

- [x] 7.1 Add `BitGoProperties` (URL, access token, coin and wallet ID per Asset, all from environment variables), `BitGoFeignClient` with its bearer-token interceptor and 2 s / 5 s timeouts, its DTOs and `BitGoWalletAdapter`; add the WireMock holder, `StubDefinition` and `BitGoStubs` to `testFixtures`; verify integration tests against the stub: issue and verify requests match BitGo's documented paths and bodies with the bearer token, a 4xx becomes `WalletClientException`, a 5xx and an unreachable server `WalletServerException`, a broken answer `WalletResponseException`

## 8. Contract, controllers and client

- [x] 8.1 Add the request and response records, `AssetCode`, `AddressRefusalReason`, `ApiError` and their fixtures to `custody-service-api`; verify it compiles and japicmp reports the skipped baseline
- [x] 8.2 Test-first `ErrorCodes`, `GlobalExceptionHandler` and the two internal controllers with MockMvc: 200 answers for assign, query and validate; 400 `CSW-CUS-0001` naming the field for each invalid request and for an unknown Asset; 409 `CSW-CUS-0002`; 422 `CSW-CUS-0003`; 500 `CSW-CUS-0004` with the reason phrase only; verify the integration tests
- [x] 8.3 Add `CustodyServiceClient`, `DefaultCustodyServiceClient`, `CustodyServiceFeignClient` and its auto-configuration; verify a client integration test against a WireMock stub shows each call's path and body, the configured base URL, and no `Authorization` header
- [x] 8.4 Add a test that fails when a custody credential setting or field (BitGo token, `access-token`, `Authorization`) appears in the `-api` or `-client` sources; verify it passes

## 9. Business flows and full check

- [x] 9.1 Business tests through `custody-service-client` on a random port with BitGo on WireMock: assignment until the pool is empty with a repeated Exchange ID and the remaining size queried, an Exchange ID reused with another Asset, and validation valid, wrong format and refused by the vendor; verify `businessTest` passes and the stub received exactly the expected requests
- [x] 9.2 Verify `make check` exits 0 on the committed clean tree, with custody-service's JaCoCo, PIT and japicmp gates in the output

## 10. ADRs 0018, 0019 and the ADR-0004 reservation (merged from main after review)

- [x] 10.1 Test-first the management port (ADR-0018): `management.server.port: ${MANAGEMENT_PORT:8081}` in the base `application.yml` and `0` in both test profiles, probes enabled, `health`, `info`, `prometheus` exposed; `SecurityConfig` admits `EndpointRequest.toAnyEndpoint()` only for a request whose local port is `local.management.port`; verify a business test reading `@LocalManagementPort` shows the probes, `info` and the scrape answering 200 on the management port and 403 on the application port, and the route-pinning and MockMvc tests still pin both lists and refuse `/actuator/**`
- [x] 10.2 Test-first ADR-0019: `WalletServerException` no longer an `InternalException`, answered 503 with `CSW-CUS-0006` and a message naming no vendor; a BitGo 4xx logged at ERROR with its answer and still a sanitised 500 (`CSW-CUS-0004`); `CustodyServiceUnavailableException` and `CustodyServiceErrorCodes` in the client; verify the controller, adapter and client integration tests and a business test where BitGo is down
- [x] 10.3 Test-first the reservation in the domain: `DepositAddress` slot transitions (`reserveFor`, `claimFor`, `fillIn`, `assignTo`), `Reservation`, `ReservationTimings`, the `Pause` port, `DepositAddressCommandHandler.reserve`/`fillIn`/`release` and the `DepositAddressService` loop; verify unit tests cover each branch listed in design.md and PIT stays above its threshold
- [x] 10.4 Change the migration (nullable `address`, `issued_at`, new `claimed_until`), the entity, the Spring Data queries (free = filled with no Exchange; abandoned = unfilled with a lapsed claim; slots counted) and the adapter (`delete`, `findById`); verify integration tests on MySQL counting BitGo requests: same Exchange in parallel with a slow vendor asks once, last-slot race asks once, two Assets in parallel ask once, vendor failures beyond the capacity then a success assign, a duplicate address releases its slot and the Exchange's retry succeeds, abandoned reservations of the same and of another Exchange are reused
- [x] 10.5 Verify `make check` exits 0 on the committed clean tree

## 11. Final review round

- [x] 11.1 Test-first: a 2xx body BitGo sends that cannot be decoded, or a 3xx, becomes `WalletResponseException` (sanitised 500), not 503; a BitGo timeout becomes `WalletServerException`; verify the adapter integration tests
- [x] 11.2 Test-first the EIP-55 checksum for mixed-case Ethereum addresses (`Keccak256`, `AddressFormat.checksumHolds`, `AddressValidator`); verify the unit tests against EIP-55's examples and published Keccak-256 digests
- [x] 11.3 Rename `AssignDepositAddressHandler` to `DepositAddressCommandHandler` with an `AssignDepositAddressCommand`; replace bare `RuntimeException` catches and `IllegalStateException` throws with typed exceptions; remove generic matchers, keep one call under `// when`, compare whole objects recursively; move the business tests under `application/`
- [x] 11.4 Narrow `verifyNoFixedTestPorts`'s exclusion to the build output directories; verify a test package named `build` is still scanned
- [x] 11.5 Verify `make check` exits 0 on the committed clean tree

## Workflow follow-up

- Review, learnings, archive and the pull request are later stages of `/work-issue`.
