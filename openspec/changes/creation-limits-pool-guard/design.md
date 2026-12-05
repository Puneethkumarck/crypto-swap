# Design

## Context

ADR-0027 decides the source of the address (`X-Client-IP` only), where the limits are counted (exchange-service's MySQL), and what is stored (an HMAC of the address, or of its /64 for IPv6). This design covers how. Today `ExchangeCreationService.create` binds the idempotency key, answers a replay, checks the pause, then asks venue-service, custody-service and compliance-service, and writes the Exchange in one transaction at the end. custody-service already refuses an empty pool with 409 `CSW-CUS-0002`, which `CustodyServiceAddressAdapter` turns into a sanitised 500. exchange-service has a `@Scheduled` gauge refresh but no ShedLock yet. venue-service and custody-service both use ShedLock.

## Goals / Non-Goals

**Goals:**
- Neither limit can be passed by sending requests in parallel or through other instances. The rate limit never lets more through than its maximum. The cap is bounded by the rate limit.
- The address and its key stay out of logs, events, Workflow input, answers and views.

**Non-Goals:**
- Rate limiting the Estimate or read routes. Only creation takes a Deposit Address.
- Showing the IP key to operators. ADR-0027: an operator investigates by hashing a suspect address under the same key.

## Decisions

### Where the header is read
A `ClientAddressArgumentResolver` (`@ClientAddressHeader ClientAddress`) in `application.controller.guest.argumentresolver` reads `X-Client-IP`. A missing header throws Spring's `MissingRequestHeaderException`, which the handler already answers with 400 `CSW-EXC-0001`. A value that does not parse throws `InvalidClientAddressException`, whose message never holds the value, so the existing `refused` path logs and answers it safely. The resolver keeps the header out of the OpenAPI document, as `IdempotencyKeyArgumentResolver` does, because the browser never sends it. The ingress does.

Parsing uses `InetAddress.ofLiteral` (JDK 22+), which never resolves a name. It returns an `Inet4Address` for an IPv4-mapped IPv6 literal. A value with a comma, a zone ID (`%`) or surrounding spaces is refused before parsing.

### The IP key
`IpKey` is a domain value object holding 64 lowercase hex characters, made by `IpKeyHasher`, a domain service built from `CreationLimits` configuration. It computes `HmacSHA256(secret, bytes)` with `javax.crypto.Mac`, a JDK class, so no new library is needed. The bytes are the 4 IPv4 bytes, or the first 8 bytes of an IPv6 address. `IpKey.toString()` returns `IpKey[redacted]`, so a record that holds it cannot log it by accident. The `CreateExchange` command does not carry the key: the controller passes the `ClientAddress` beside the command, so `payloadHash()` is unchanged and a replay from another address still replays.

Alternative considered: a key in a vault. ADR-0015 rules that out for v1. The key is a variable, like `OPS_OPERATORS`.

### The rate limit: insert, commit, then count
`CreationAttemptRepository.record(ipKey, at)` saves a row in its own transaction, which commits before `countSince(ipKey, at - window)` reads. An attempt is admitted only when the count, its own row included, is at most the maximum. With N rows committed before a count, a count can be at most N. So the (max+1)-th row to commit always counts more than the maximum and is refused, and the limit is never exceeded. Two racing attempts may both see each other and both be refused even though one could have passed. That is the safe side, and the spec says so. The rows of refused attempts are kept, so a script that keeps trying stays refused.

Alternatives considered:
- Count, then insert: N parallel requests all count 0.
- A per-key lock row with `SELECT ... FOR UPDATE`: exact, but needs another table and a lock held across two statements, for no gain over the safe side.

### The open-Exchange cap
`exchange.creation_ip_key CHAR(64) NULL` is indexed. `Exchange` gains `@Nullable IpKey creationIpKey`. `createNew` sets it from `NewExchange`. `recordDeposit` and `expire` build the changed Exchange with `creationIpKey(null)`, so every path that funds or expires an Exchange clears it. A deposit after expiry goes through `recordDeposit` on a key that is already null. `returnToWaiting` keeps null. The cap counts `exchange` rows with the key (`ExchangeRepository.countByCreationIpKey`). Creations in flight are not counted (spec). The rate limit bounds them.

The key is only on the aggregate and its entity. `ExchangeCreated` and every other event carry the Exchange ID and Stage data only. The Workflow's start input is the Exchange ID. The `exchange_search_view` selects named columns and gains none. The Ops Console and guest mappers map named fields only, so MapStruct maps no target field from the key. A test asserts that serialising each event and answer of a created Exchange does not contain the key.

### Order in creation
The order is bind key → replay → pause → `CreationLimiter.admit(ipKey)` (rate, then cap) → Estimate → address checks → screening → Deposit Address → write. `CreationLimiter` is a domain service in `domain.creationlimit`. Its ports are `CreationAttemptRepository` and `ExchangeRepository.countByCreationIpKey`. Its limits are a `CreationLimits` record (max attempts, window, max open), built from `CreationLimitsProperties` (`application.creation-limits`), which is separate from `ExchangeProperties`.

### Status codes
All three refusals are 409. The Architecture standard maps "not eligible now" to 409 and has no 429, and the pause already answers 409 `CSW-EXC-0021`. The codes are 27 (rate), 28 (cap) and 29 (pool empty), each a new exception with its own handler. #31 is in flight and may take number 27. On a merge of main, renumber ours past main's highest and update the specs and the website to match.

### Pool empty
`DefaultCustodyServiceClient` turns a 409 whose body has the code `CSW-CUS-0002` into `DepositAddressPoolEmptyException`. It matches the code with a regex, as it already does for `CSW-CUS-0006`. `CustodyServiceAddressAdapter.assign` catches it and throws the domain's `DepositAddressPoolEmptyException(asset)`. Any other 409 or 4xx stays `DependencyRefusedException` (sanitised 500).

### exchange-service-client
`createExchange(String idempotencyKey, String clientIp, CreateExchangeRequest)` sends `X-Client-IP`. `GuestRoutes.CLIENT_IP_HEADER` names the header for the controller and the client. Changing `GuestRoutes` in `-api` is source-compatible because it only adds a constant.

### Clean-up job
`application.job.CreationAttemptCleanupJob` has `@Scheduled` and `@SchedulerLock(name = "creationAttemptCleanupTask")`. It calls `CreationAttemptCommandHandler.deleteBefore(now - window)`. `SchedulingConfiguration` gains `@EnableSchedulerLock` and a `JdbcTemplateLockProvider` using database time, as venue-service's does. The job is a bean only when `application.schedule.creation-attempt-cleanup.enabled` is not false. Both test profiles set it to false, and its own integration test switches it on.

### custody-service alert
The `DepositAddressPoolGauges` component in `application.config` registers two gauges per Asset. Each reads `DepositAddressPoolQueryHandler.poolOf(asset)` when scraped. A read that throws is logged at WARN and the gauge reports NaN, so the scrape does not fail. `PoolLowLevels` is a domain record checked against `PoolCapacities` at start-up. `DepositAddressService`, after an assignment returns an address, reads the pool. Below its level, it logs at ERROR "Deposit Address pool low". The read runs outside the assignment's transaction and lock, so two assignments at once may each log. That is acceptable for an alert. A failure of that read is caught and logged at WARN, so it never fails the assignment.

### Website
`ExchangeFlow.errorsFor` maps the four codes to four exported messages, shown as the form-level refusal. None states a figure.

## Risks / Trade-offs

- [A deployment whose ingress does not set `X-Client-IP` refuses every creation] → ADR-0027 makes it a precondition of v1. The 400 makes the fault visible at once rather than sharing one bucket.
- [The rate limit refuses an attempt that a strict order would have admitted when attempts race] → It only errs toward refusing. The spec states it, and the concurrent-attempts test asserts at most the maximum.
- [The cap does not count creations in flight] → Bounded by the rate limit. Stated in the spec.
- [Many Guests behind one NAT share a key] → The limits are configuration, and an operator can raise them.
- [Changing the HMAC secret resets every limit] → Harmless (ADR-0027).

## Migration Plan

`V10__46_creation_limits.sql` (renumbered past main's highest if #31 lands first) creates `exchange_creation_attempt` with an index on (ip_key, attempted_at), adds the nullable `exchange.creation_ip_key` with an index, and creates `shedlock`. Existing Exchanges carry no key and are not counted. Deploy needs `CREATION_IP_KEY_SECRET` and the ingress header. Rollback is the previous release: the new column and tables are ignored.
