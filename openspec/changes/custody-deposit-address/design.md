# Design

## Context

See proposal.md for why. The repo has one backend service, exchange-service (#4): three modules, the standard's layers as empty packages, `ArchitectureTest` and `CryptoSwapArchitectureTest`, Testcontainers in `testFixtures`, and a `BusinessTest` base on a random port (ADR-0016). custody-service copies that shape. Constraints: ADR-0004 (Wallet interface, BitGo first, bounded pool), ADR-0008/0010 (layers, `com.cryptoswap.custody`, `CSW-CUS-NNNN`, MySQL with Flyway, assignment as the one synchronous state change, keyed by the Exchange ID), ADR-0013 (`Asset`, `CryptoAmount` in `domain.common.model`, where the shared rule looks for them), ADR-0015 (no AWS, no OAuth2, secrets from environment variables), ADR-0016 (random ports), ADR-0017 (`/internal/v1/**` admitted without a credential, everything else denied, both lists pinned, clients send no `Authorization`).

## Goals / Non-Goals

**Goals:**
- A custody-service that passes every gate exchange-service passes, from its first domain class.
- Assignment and validation behind a `Wallet` port, with a thin BitGo adapter.
- A `-client` exchange-service can use without knowing BitGo exists.

**Non-Goals:**
- The vendor webhook, deposit notifications, Kafka, sweeps, refunds and payouts (later tickets). No Kafka container is started.
- Returning an address to the pool after the cooldown, and the low-pool alert. The pool model leaves room for release (an address with no holder is free).
- Wiring the client into exchange-service.

## Decisions

### Build: a copy of exchange-service's shape
`custody-service/` with `settings.gradle`, `build.gradle`, `lombok.config`, `gradle/scripts/publish-lib.gradle`, the `gradle.properties` symlink and three modules renamed to `com.cryptoswap.custody`; one `includeBuild 'custody-service'` line in the root `settings.gradle`. The root aggregate tasks already iterate included builds. Kafka's starter and container are left out until a ticket publishes or consumes. Alternative, a shared convention plugin: less copying, but #4 chose per-service build files as the standard prescribes.

### Spring Cloud OpenFeign for both HTTP clients
The standards put a Feign client behind every outbound HTTP adapter and inside every `-client`; #4 deferred OpenFeign until a ticket used it. This one does: `springCloudVersion=2026.0.0` (the train built on Spring Boot 4.2.0) is imported as a BOM in custody-service only. Alternative, Spring's `@HttpExchange` on `RestClient`: no Spring Cloud, but a departure from two standards that no ADR records. Timeouts: 2 s connect, 5 s read, set per client under `spring.cloud.openfeign.client.config`.

### Security (ADR-0017)
`spring-boot-starter-security` with one `SecurityFilterChain` in `application.security.SecurityConfig`: CSRF off and sessions stateless (no browser, no cookies), `PUBLIC_ROUTES` empty and `INTERNAL_ROUTES = ["/internal/v1/**"]` permitted, `anyRequest().denyAll()`. With no login mechanism Spring Security answers a denied request with 403. The ERROR dispatch is permitted so a failed internal call still returns our `ApiError`, not a bare 403. The actuator is denied: ADR-0017 admits the internal and public routes "and nothing else"; health probes for the deployment are decided with the deployment. The standard's `@Secured` roles do not apply: there is no authenticated principal (ADR-0015, ADR-0017). A test asserts the two lists equal their pinned values, and an HTTP-level test (business tier, real filter chain) shows `/actuator/health`, `/v1/guest/x` and `/internal/v2/x` refused and a `PUT` under `/internal/v1/` admitted without a credential.

### Domain
- `domain.common.model`: `Asset` enum `BTC(BITCOIN, 8)`, `ETH(ETHEREUM, 18)`, `USDT_ERC20(ETHEREUM, 6)`, `USDC_ERC20(ETHEREUM, 6)`; `Network` enum `BITCOIN`, `ETHEREUM`; `CryptoAmount` record refusing extra scale and cross-Asset arithmetic. `CryptoAmount` has no caller yet; it is required by the issue and checked by the amount rule.
- `domain.wallet`: the `Wallet` port (`String issueDepositAddress(Asset)`, `boolean isValidAddress(Asset, String)`); its failure is `domain.exceptions.WalletUnavailableException extends InternalException`. Named after ADR-0004's "Wallet interface" rather than the standard's `{Resource}Provider`/`Executor`, because it does both and the ADRs call it that.
- `domain.address`: `AddressFormat` (per `Network` patterns: Bitcoin base58 `^[13][a-km-zA-HJ-NP-Z1-9]{25,34}$` or bech32 `^bc1[ac-hj-np-z02-9]{11,71}$`; Ethereum `^0x[0-9a-fA-F]{40}$`), `AddressValidation` record (valid, reason, message) with `AddressRefusalReason` `WRONG_FORMAT`, `NOT_VALID_ON_NETWORK`, and `AddressValidator` (format first, then `Wallet.isValidAddress`). Checksums are left to the vendor: it already knows every network's rules, and duplicating them adds Keccak and bech32 code for no gain.
- `domain.depositaddress`: `DepositAddress` record (`id`, `asset`, `address`, `exchangeId` nullable, `assignedAt` nullable, `version`), with `issue(...)` and `assignTo(exchangeId, clock)`; a free address is one with no `exchangeId`. No state machine: until release exists there are only two states and the holder decides them. `DepositAddressRepository` port, `DepositAddressPool` record (asset, capacity, remaining), `PoolCapacities` value (capacity per Asset), `AssignDepositAddressHandler` (`@Transactional`) and `DepositAddressPoolQueryHandler`. Exceptions in `domain.exceptions`: `DepositAddressPoolEmptyException` and the standard's `IdempotencyException` (factory `exchangeHoldsAnotherAsset`).
- Internal IDs are time-ordered UUIDs from uuid-creator (allowed in the domain by the standard); the Exchange ID is the caller's.

### How the pool is filled and bounded
The pool is per Asset and filled lazily: an assignment takes a free address if there is one, else asks the Wallet for a new address while the Asset has issued fewer than its capacity, else refuses. Capacity per Asset is configuration (`application.deposit-address-pool.capacity.{asset}`, from environment variables with a default of 100). Remaining = capacity − addresses held. This keeps the number of addresses at the vendor bounded without a separate top-up job or operator route; release after the cooldown will make an address free again. Alternative, a pre-filled pool topped up by a scheduled job: an assignment never waits on the vendor, but it needs ShedLock, a job and a low-water mark for a v1 with few Exchanges.

### Idempotency and concurrency
`deposit_address` has unique constraints on `address` (alone, since ERC-20 Assets share Ethereum's address space and later lookups go from address to Exchange) and on `exchange_id`. The handler, in one transaction: looks up the Exchange ID (same Asset → return it; other Asset → 422); locks the Asset's row in `deposit_address_pool` (`SELECT … FOR UPDATE`, one row per Asset seeded by the migration) so assignments of one Asset are serialised; looks the Exchange ID up again; takes a free address (`FOR UPDATE SKIP LOCKED` is not needed under the pool lock) or issues one; saves. Two requests for the same Exchange ID therefore queue on the pool lock and the second finds the first's address. The vendor call is made under the lock; an address issued and then rolled back is left unrecorded at the vendor and never shown to a Guest.

### HTTP API and contract
`application.controller.depositaddress.InternalDepositAddressController` and `application.controller.address.InternalAddressController`:
- `PUT /internal/v1/exchanges/{exchangeId}/deposit-address` with `{asset}` → 200 `DepositAddressResponse {exchangeId, asset, address}`. `PUT` because the call is idempotent on a key in the path.
- `GET /internal/v1/deposit-address-pools/{asset}` → 200 `DepositAddressPoolResponse {asset, capacity, remaining}`.
- `POST /internal/v1/address-validations` with `{asset, address}` → 200 `AddressValidationResponse {asset, address, valid, reason, message}`. A `POST` because it carries the address in a body, though it changes nothing.

`custody-service-api` holds the request and response records, `AssetCode` (the four Asset names), `AddressRefusalReason`, and `ApiError`, with fixtures in `testFixtures`. Errors follow the standard's table through one `GlobalExceptionHandler`: `CSW-CUS-0001` validation (400), `CSW-CUS-0002` pool empty (409), `CSW-CUS-0003` same Exchange ID with another Asset (422), `CSW-CUS-0004` internal or vendor failure (500, message replaced by the reason phrase), `CSW-CUS-0005` a request no route supports under `/internal/v1/` (404, 405, 415).

### Client
`custody-service-client`: `CustodyServiceClient` interface, `DefaultCustodyServiceClient`, `CustodyServiceFeignClient` (Spring MVC annotations), `CustodyServiceClientAutoConfiguration` registered in `AutoConfiguration.imports`, reading `application.clients.custody-service.url`, with no request interceptor (ADR-0017). Errors surface as Feign exceptions for the consumer's adapter to translate, as the standard's error-translation rule expects. Business tests build the Feign client for the `@LocalServerPort` URL with Spring Cloud's `FeignClientBuilder`, the same contract and codecs consumers get.

### BitGo adapter
`infrastructure.client.bitgo`: `BitGoFeignClient`, its DTOs, `BitGoWalletAdapter implements Wallet`, and `BitGoProperties` (`application.clients.bitgo`: `url`, `access-token`, and per Asset a `coin` and `wallet-id`) in `application.config`. Calls go to BitGo Express (BitGo's documented local proxy), which serves both:
- `POST /api/v2/{coin}/wallet/{walletId}/address` → `{address, …}` (issue).
- `POST /express/api/v2/{coin}/verifyaddress` with `{address}` → `{isValid}` (verify; an Express utility, hence the `/express` prefix in BitGo's documentation).

Both carry `Authorization: Bearer ${BITGO_ACCESS_TOKEN}` from a request interceptor scoped to the BitGo client. ERC-20 Assets use coin `eth` and the Ethereum wallet: BitGo forwarder addresses receive tokens. Any non-2xx or I/O failure becomes `WalletUnavailableException`, logged at `ERROR` without the token.

### Persistence
Flyway `V1__10_create_deposit_address.sql`: `deposit_address(id CHAR(36) PK, asset VARCHAR(16), address VARCHAR(128) UNIQUE, exchange_id CHAR(36) UNIQUE NULL, issued_at, assigned_at NULL, version)` and `deposit_address_pool(asset VARCHAR(16) PK)` seeded with the four Assets. JPA entities, Spring Data repositories, a MapStruct entity mapper and `DepositAddressRepositoryAdapter` under `infrastructure.db.depositaddress`. Hibernate writes instants in UTC (`hibernate.jdbc.time_zone`), whatever the JVM's zone. The assignment runs at `READ_COMMITTED`, so the lookup after the pool lock sees an assignment a concurrent request committed while it waited.

### Tests
- Unit (`src/test`, under `domain..` so PIT counts them): `CryptoAmount`, `Asset`, `AddressFormat`, `AddressValidator`, `DepositAddress`, both handlers with a mocked repository and Wallet.
- Integration: repository adapter and concurrency on MySQL (same Exchange ID in parallel; two IDs racing for the last slot), BitGo adapter against the WireMock holder, controllers with MockMvc and the global handler, the route-list pin, context and Flyway, `ArchitectureTest`, crypto-swap rules, a credential check over the `-api` and `-client` sources.
- Business: assignment flow, pool-empty flow, validation flow and the access check, through `custody-service-client` on a random port with BitGo on WireMock.

## Risks / Trade-offs

- [The vendor is called while the Asset's pool row is locked] → assignments of one Asset wait on BitGo at most the 5 s read timeout; acceptable for v1 volumes, and a pre-filled pool can come later without changing the API.
- [An address issued during a rolled-back transaction is lost to the pool] → it counts against nothing (capacity counts recorded addresses), no Guest sees it, and BitGo addresses cost nothing to hold.
- [BitGo Express paths verified from BitGo's developer docs, not against a live sandbox] → the vendor sandbox run is #47; the adapter is thin, so a path change is a one-line fix.
- [Actuator denied] → no health endpoint for a deployment yet; when the deployment is chosen, a management port or a permitted probe path is decided with it.
- [Spring Cloud 2026.0.0 enters the build] → its compatibility verifier must accept Boot 4.2.0; the BOM declares exactly that version.
