# Tasks

## 1. Client address and IP key (exchange-service)

- [x] 1.1 Add `ClientAddress` (parse with `InetAddress.ofLiteral`, refusing empty, comma, `%`, spaces and non-literals with `InvalidClientAddressException` whose message never holds the value; IPv4-mapped counts as IPv4), `IpKey` (64 lowercase hex, `toString` redacted) and `IpKeyHasher` (HMAC-SHA256 of the 4 IPv4 bytes or the IPv6 /64, secret of at least 32 characters) in `domain.creationlimit`; verify with unit tests for each spec scenario of "The Guest's address" and "Only a keyed hash" (mapped, same /64, other /64, secret changes key, not plain SHA-256, `example.com` not looked up, short secret refused)
- [x] 1.2 Add `GuestRoutes.CLIENT_IP_HEADER`, `@ClientAddressHeader` and `ClientAddressArgumentResolver` (missing → `MissingRequestHeaderException`), register it in `WebConfiguration`, and pass the `ClientAddress` from `GuestExchangeController` to `ExchangeCreationService.create`; verify with the resolver's unit test and `GuestExchangeControllerIntegrationTest` cases: missing header, `X-Forwarded-For` only, each malformed value answering 400 `CSW-EXC-0001` with no other service called and the value absent from the body

## 2. Limits in creation (exchange-service)

- [x] 2.1 Add migration `V10__46_creation_limits.sql` (attempt table with (ip_key, attempted_at) index, nullable indexed `exchange.creation_ip_key`, `shedlock`), the `CreationAttemptRepository` port with its entity, JPA repository and adapter (`record` committing in its own transaction, `countAfter`, `deleteBefore`); verify with a repository integration test
- [x] 2.2 Add `creationIpKey` to `Exchange`, `NewExchange`, `ExchangeEntity` and its mapper; set in `createNew`, cleared in `recordDeposit` and `expire`, never restored by `returnToWaiting`; add `ExchangeRepository.countByCreationIpKey`; verify with `ExchangeTest` cases (created carries it, deposit clears, expiry clears, late deposit after expiry, drop keeps null) and a repository integration test of the count
- [x] 2.3 Add `CreationLimitsProperties` (`application.creation-limits`: `ip-key-secret`, `rate.max-attempts`, `rate.window`, `max-open-unfunded`, validated), the `CreationLimits` record and `IpKeyHasher` beans, and set them in `application.yml` (`CREATION_IP_KEY_SECRET` with no default) and both test profiles; verify a properties test that a missing or short secret fails start-up
- [x] 2.4 Add `CreationLimiter.admit(IpKey)` (record, count in window, refuse `CreationRateLimitedException`; then count Exchanges with the key, refuse `TooManyOpenExchangesException`) and call it in `ExchangeCreationService` after the pause check; verify with unit tests of order (replay and pause record no attempt; refusal asks no other service; refused attempts count; window passed admits) and an integration test of ten concurrent attempts admitting at most the maximum
- [x] 2.5 Add error codes 27 to 29 with handlers answering 409 and the spec's messages; verify through `GuestExchangeControllerIntegrationTest` (rate limit, cap, another address admitted)
- [x] 2.6 Verify the key leaks nowhere: a test that serialises the creation's events, the Workflow start input, the guest answer and the Ops Console answer of a created Exchange and finds neither the address nor the key, and that `exchange_search_view` has no key column

## 3. Pool empty refused cleanly

- [x] 3.1 In custody-service-client, turn a 409 carrying `CSW-CUS-0002` into `DepositAddressPoolEmptyException`; verify in `CustodyServiceClientIntegrationTest` (that 409, a 409 with another code, a 409 with no body)
- [x] 3.2 In exchange-service, map it in `CustodyServiceAddressAdapter.assign` to the domain's `DepositAddressPoolEmptyException(asset)` answered 409 `CSW-EXC-0029`; verify the pool-empty and other-refusal scenarios in the adapter's integration test, and the pool-empty and retry-after-pool-empty scenarios in `CreationLimitBusinessTest`

## 4. exchange-service-client and tests that create Exchanges

- [x] 4.1 Change `ExchangeServiceClient.createExchange` to take `clientIp` and send `X-Client-IP`; verify with `ExchangeServiceClientTest` that the header is sent
- [x] 4.2 Send a distinct `X-Client-IP` per creation from every existing test that creates an Exchange (business test helper, creation, pause, expiry, refund and unassigned-deposit tests, OpenAPI drift test); verify they pass
- [x] 4.3 Add a business test of the limits through the client: rate limit refusal, cap refusal, another address admitted, pool empty, missing header refused (cap freed by a deposit in the controller integration test, by expiry in `CreationLimiterIntegrationTest`)
- [x] 4.4 Keep `X-Client-IP` out of `exchange-service/openapi/guest-api.json` (springdoc ignores `@ClientAddressHeader`, so the document and the website's generated client are unchanged); verify the OpenAPI drift test and the website's drift test pass and the document has no `X-Client-IP` parameter

## 5. Attempt clean-up job

- [x] 5.1 Add ShedLock to exchange-service's build, `@EnableSchedulerLock` with a database-time `JdbcTemplateLockProvider` in `SchedulingConfiguration` (fixing its comment), and `CreationAttemptCleanupJob` under `application.schedule.creation-attempt-cleanup` (switched off in both test profiles); verify with a unit test of the job and an integration test of what it runs, deleting old rows and keeping recent ones

## 6. Pool-low alert (custody-service)

- [x] 6.1 Add `low-level` per Asset to `DepositAddressPoolProperties` and `application.yml` (`DEPOSIT_ADDRESS_POOL_LOW_LEVEL_*`, default 10) and a `PoolLowLevels` record checked against the capacities; verify with unit tests (above capacity, negative, missing Asset fail)
- [x] 6.2 Register the `deposit.address.pool.remaining` and `deposit.address.pool.low` gauges per Asset, read at scrape, tolerating a failed read; verify with an integration test of the spec's below, at, back-above and level-zero scenarios
- [x] 6.3 Log at ERROR in `DepositAddressService` each assignment leaving the pool below its level, never failing the assignment; verify with a unit test capturing the log line and its absence at the level and for level zero

## 7. Website

- [x] 7.1 Map `CSW-EXC-0021`, `0027`, `0028` and `0029` to their own form-level messages in `ExchangeFlow.errorsFor`; verify with `ExchangeFlow` tests for each code, keeping the entries, and the other-refusal test unchanged

## 8. Documentation and checks

- [x] 8.1 Update `docs/agents/harness.md`'s Layout rows for exchange-service (header, limits, codes, job, client), custody-service (gauges, ERROR line, low level) and the website (messages)
- [x] 8.2 Run `make check-changed` and verify it exits 0
