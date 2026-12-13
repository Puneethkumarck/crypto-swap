# Learnings

What an agent found out while working an issue that the next agent would otherwise have to find out again. `/issue-to-pr` reads this file before proposing a change and adds to it before opening the pull request.

## What belongs here

A fact that is true of this repo and not obvious from the code, the ADRs, `CONTEXT.md`, `docs/agents/harness.md` or the standards. For example: a check that fails for a reason its message does not give, a tool that behaves differently here than its docs say, a step that costs a review round when skipped.

Leave out what happened on one issue (it is in the pull request), and what the code or a doc already says.

## How to add one

- One entry per learning, newest at the bottom, in this form:

  ```markdown
  ### <the learning in one line>

  #<issue>, <YYYY-MM-DD>. <What happens, and what to do about it. Two or three sentences, with file paths or commands.>
  ```

- When a learning is already here, sharpen that entry rather than adding a second one.
- When an entry turns out to be wrong or no longer true, delete it.
- When an entry is really a rule for every change, move it into `docs/agents/harness.md` (or propose it for an ADR or standard) and delete it here.

## Entries

### A line-matching check costs review rounds unless its samples come first

#51, 2026-11-30. Reviewers probe a regex check in `build.gradle` (such as `verifyNoFixedTestPorts`) with names instead of numbers (`DYNAMIC_PORT`, `WIRE_MOCK.port()`), words that contain the keyword (`support`), comments, string literals and non-HTTP URLs; #51 took two rounds of these. Write the violating and allowed samples (`config/fixed-test-ports/` shows the shape: `<rule> | <line>`) before the patterns, decide what the check does not promise, and state that in the ADR and `harness.md`. In Groovy, `~/a/ + x` applies `~` to the first literal only: build the regex as a string and `Pattern.compile` it, and scope `(?i:...)` so it does not leak into the rest of the pattern.

### The agent shell is zsh: a variable holding several arguments is not split

#51, 2026-11-30. `T="a b"; ./gradlew $T` passes one argument in zsh, so Gradle reports a task named `a b`. Write a small `bash` script in the scratchpad for commands that build argument lists, such as running two checkouts' suites at once.

### Feign's exception type does not say whether an answer arrived

#7, 2026-12-01. Feign's default error decoder makes any error answer that carries a `Retry-After` header a `RetryableException`, whatever its status, and keeps the answer's body on its cause; a timeout or refused connection is a `RetryableException` with no status. Classify a `FeignException` by `status()` first (`<= 0` means no answer), then read the body from the exception or its cause, as `BinanceVenueAdapter.translate` and `DefaultVenueServiceClient` do; a `catch (RetryableException)` before the status check turns a 401 into a retry and a 503 into "unreachable". A body read that fails for an I/O error (reset, broken chunk, read timeout after the status line) is a `FeignException` or `DecodeException` carrying the headers' status, often 200: check the cause chain for an `IOException` before trusting the status (`DefaultVenueServiceClient.brokenOff`, `DefaultExchangeServiceClient.brokenOff`, and exchange-service's `BrokenOffAnswers` for the custody-service and compliance-service clients, which pass the failure through or wrap it). Every `-client` and every adapter over one needs this, so when fixing one, search the others (`grep -rn 'status <= 0\|status() <= 0\|httpStatus()'`). WireMock's `Fault.MALFORMED_RESPONSE_CHUNK` reproduces it, `withChunkedDribbleDelay` does not, as the headers wait for the first chunk).

### A route that retries vendor calls needs a budget below its client's read timeout

#7, 2026-12-01. Several vendor reads of 5 s each, tried three times by `@Retryable`, can hold a request for close to a minute, so the caller's client times out and never sees the retryable 503 of ADR-0019. `@Retryable(timeout = ...)` only stops new attempts; it does not cut a call in flight. venue-service bounds the whole quote with a `WebAsyncTask` timeout (`application.quote.timeout`, 10 s) and its `-client` ships a 13 s read timeout; do the same for any service whose route chains vendor calls. Tomcat checks async timeouts only once a second (`AbstractProtocol.startAsyncTimeout`), so leave the client more than a second past the budget.

### A vendor's timeouts must add up to less than the caller's client read timeout

#11, 2026-12-01. A service whose contract answers "unavailable" for a slow vendor (ADR-0019) only gets that answer to its caller when the vendor's connect plus read timeout ends before the caller's `-client` read timeout (5 s by the standard); with the standard's 2 s + 5 s on the vendor, the caller times out first and the decision is lost. The test profiles shortened the vendor's `read-timeout`, which hid this for a review round: leave the base timeouts in the business-test profile and pin the budget with a business test whose stub is slower than the client's `READ_TIMEOUT`.

### An aggregate's package-private builder needs a fixture builder over `createNew`

#11, 2026-12-01. `@Builder(toBuilder = true, access = PACKAGE)` hides the builder from `test.fixtures`, which every other test package uses. Put a Lombok `@Builder(builderMethodName = ..., builderClassName = "{Aggregate}Builder")` on a private static fixture method that calls `{Aggregate}.createNew(...)`, so call sites keep `fixtureBuilder().field(x).build()`; only tests in the aggregate's own package use its real builder, for the null-field cases (`compliance-service/.../test/fixtures/AddressScreeningFixtures.java`).

### Catching `FeignException` after the 4xx catch also catches broken answers

#10, 2026-12-01; #102, 2026-12-02. Feign's `DecodeException` (a 2xx body that cannot be read) and the plain `FeignException` of a 3xx extend `FeignException`, so a catch-all after the 4xx catch hides that the vendor sent a broken answer. ADR-0019 answers both 503, but map them to their own exception (`WalletResponseException` in custody-service) so the log says which, and list the unavailable causes by name: `RetryableException` (timeout, I/O) and `FeignException.FeignServerException` (5xx); see `BitGoWalletAdapter`. A test profile can shorten the client's read timeout (`spring.cloud.openfeign.client.config.<client>.read-timeout`) so a timeout test stays fast.

### Do not trust a vendor's address check to verify checksums; get hash vectors from OpenSSL

#10, 2026-12-01. BitGo Express `verifyaddress` for Ethereum only checks `0x` + 40 hex (ethereumjs-util `isValidAddress`), not EIP-55, so custody-service checks it itself. Read the vendor SDK's source before leaving a check to the vendor. The JDK's `SHA3-256` is not Ethereum's Keccak-256; `openssl dgst -keccak-256` (OpenSSL 3.2 or later) gives reference digests for tests.

### In a worktree, run multi-line edits as script files, not heredocs

#10, 2026-12-01. The worktree guard refused several `cd ... && python3 - <<'EOF'` and `cat >> ... <<'EOF'` commands as "too complex to verify" (others of the same shape ran, so the rule is not predictable), while the same edits ran as `python3 -I <scratchpad>/script.py`. Write the script with the Write tool into the scratchpad and run it by absolute path; keep each git command in its own call. A command that names a path with `../`, or `cd`s into a subdirectory and runs a heredoc, is refused the same way; the Write and Edit tools never are.

### `BigDecimal` equality counts the scale, so build amounts from base units with `CryptoAmount.ofBaseUnits`

#17, 2026-12-01. `new BigDecimal("500000000000000000").movePointLeft(18)` is `0.500000000000000000`, which is not `equals` to `0.5`, so a `CryptoAmount` made that way fails every record comparison in tests, and a `DECIMAL(38, 18)` column reads back the same way. custody-service's `CryptoAmount.ofBaseUnits` strips the trailing zeros (and never leaves a negative scale such as `1E+3`); use it for vendor base units and for values read from a wide decimal column.

### Run a single test task with `DOCKER_HOST` set, as the `Makefile` does

#17, 2026-12-01; #35 and #33. `./gradlew ...:integrationTest` or `...:businessTest --tests ...` outside `make` fails every container test with "Could not find a valid Docker environment" on OrbStack, because Testcontainers does not follow the Docker CLI context and only the `Makefile` sets `DOCKER_HOST`. Run `export DOCKER_HOST=$(docker context inspect --format '{{.Endpoints.docker.Host}}')` in the same command first. A `docker.host` in `~/.testcontainers.properties` naming a socket that is down (Docker Desktop not running) fails the same way, even under `make`; `DOCKER_HOST` overrides it (#38, #168, #188).

### `Clock.systemUTC()` gives nanoseconds on Linux and microseconds on macOS

#17, 2026-12-01. An instant taken from the system clock and stored in a `TIMESTAMP(6)` column comes back to the microsecond, so a value compared before and after a database round trip matches on a Mac and differs on the CI runner, which runs only after the merge. Truncate instants a record stores to `ChronoUnit.MICROS` when they are made, as custody-service's `Deposit` does. exchange-service's transitions take `clock.instant()` as it comes (only `createNew` and some value objects truncate), so a controller integration test that saves a lifecycle fixture walked with the real clock and compares it after reading back needs `Clock.tick(Clock.systemUTC(), Duration.of(1, ChronoUnit.MICROS))` (#32, `GuestExchangeControllerIntegrationTest.ApprovalTests`).

### An outbox handler must wait for the broker: Kafka sends are asynchronous by default

#17, 2026-12-01. Spring Cloud Stream's `StreamBridge.send` (and a bare `KafkaTemplate.send`) returns once the record is handed to the producer, so a broker that never takes it leaves the outbox record completed and the event lost. custody-service sets `spring.cloud.stream.kafka.default.producer.sync: true` and checks it through the binder (`OutboxEventPublisherIntegrationTest`); with `KafkaTemplate`, wait on the returned future (`send(...).get(...)`) inside the `@OutboxHandler`.

### The Kafka binder's defaults undo a consumer's group, ordering and dead letters

#20, #73, 2026-12-01. The binder ignores `spring.kafka.consumer.group-id` (it logs a warning), so set `group` on every consumer binding; a renamed group starts again from the earliest offset. It writes a dead letter to the same partition it was read from, so a dead-letter topic with fewer partitions loses records and one Exchange's dead letters scatter; a `DlqPartitionFunction` bean returning `null` places them by key (compliance-service's `MessagingConfiguration`, proved by a test that sends to the partition the key does not select). Its back-off doubles by default (`back-off-multiplier: 2.0`). It creates a producer's topic only on the first send, so a test that reads the result topic first finds no partitions. A `NewTopic` with a partition count grows an existing topic at start-up and breaks per-Exchange order (ADR-0014); declare topics without one.

### Bound a BigDecimal with `@DecimalMax`, not only `@Digits`, and never ask `Set.copyOf` about null

#20, 2026-12-01. Hibernate Validator's `@Digits` computes whole digits as `precision() - scale()`, which overflows for `1E+2147483647`, so that value passes and later `toPlainString()` runs out of memory; add `@DecimalMax`. `Set.copyOf(...).contains(null)` (and `List.of`, `Map.of` lookups) throws `NullPointerException`, so test a vendor field for null before looking it up in an immutable set.

### A Spring test context with `@MockitoBean` gets its own MySQL and Kafka containers

#20, 2026-12-01. `TestcontainersConfiguration` declares the containers as beans, so every distinct test context starts its own broker; a listener in one context never consumes another context's records. Mocking a domain port with `@MockitoBean` is how compliance-service drives a retryable listener failure, which no vendor answer produces (an unavailable vendor is a result); drive vendor answers through WireMock in the business tests.

### Under JPA a duplicate key is a DataIntegrityViolationException, not a DuplicateKeyException

#19, 2026-12-01. A `saveAndFlush` that breaks a MySQL unique key reaches the adapter as Spring's plain `DataIntegrityViolationException`; `catch (DuplicateKeyException)` never fires, and only an integration test shows it. Check the cause instead: Hibernate's `ConstraintViolationException` with kind `UNIQUE` and a constraint name ending in the key's name, as `ledger-service/.../infrastructure/db/posting/UniqueKeys.java` does.

### Spring Cloud Stream's Kafka binder does not see @ServiceConnection

#19, 2026-12-01. The binder reads `spring.kafka.bootstrap-servers` (or its own `brokers`) and ignores the connection details a `@ServiceConnection` Kafka container supplies, so in tests it dials the profile's placeholder and the health check reports DOWN. Register `spring.cloud.stream.kafka.binder.brokers` from the container with a `DynamicPropertyRegistrar` bean in `TestcontainersConfiguration` (ledger-service). jqwik 1.10 needs `exclude group: 'org.junit.platform'` beside JUnit 6, or no test engine starts; `harness.md` records both.

### Error bodies need an explicit JSON content type, or a 406 turns into the not-admitted 401

#8, 2026-12-01. A request whose `Accept` header the route cannot satisfy (`Accept: text/plain` on a JSON route) makes the `@RestControllerAdvice` answer unwritable too; Spring then calls `sendError`, the container dispatches to `/error`, and the deny-by-default chain answers 401. MockMvc does no error dispatch, so its tests pass anyway. Build every error `ResponseEntity` with `.contentType(MediaType.APPLICATION_JSON)`, as exchange-service's `GlobalExceptionHandler` does.

### MapStruct takes any `T name(T)` method on a target type for a fluent setter

#8, 2026-12-01. Mapping into `CryptoAmount` failed with "Unmapped target property: max" because the record had an instance method `CryptoAmount max(CryptoAmount)`. Make such helpers static on a type MapStruct builds (`CryptoAmount.larger(a, b)`), rather than ignoring the phantom property.

### Write tests to the Testing standard's letter from the start; reviewers check it line by line

#8, 2026-12-01. A second review round went almost entirely on test form: one call under `// when` (two calls wrapped in one `List.of(...)` count as two; #35 lost a finding to it), whole objects compared (wrap an exception's fields in a small record), shared data in `testFixtures` (the `-api` module's `{Resource}Fixtures` too), one `{Endpoint}StubDefinition` per called endpoint, invalid inputs in an `ArgumentsProvider` fixture, `hasMessage` on every fixed message, and no `ApplicationContextRunner` under `src/test` where an integration-test source set exists. #29 lost four findings to the same rules: `never()` still takes real arguments, not `any()` (count invocations through `Mockito.mockingDetails` instead); a Temporal signal followed by `environment.sleep` under `// when` is two calls, so signal in `// given`; a handler test that verifies interactions does not also assert the return value, so split it. #21 lost three findings to the same rule: another service's contract objects (its requests and results) come from that service's `-api` fixtures, added there when missing, through `testFixturesApi testFixtures("<group>:<service>-api")` (the bare coordinate gives the main jar, not the fixtures); a derived string such as a request reference is one fixture method, never a literal in each test; and steps two business tests share (create and wait for the Workflow, publish another service's event, read the Status topic) live in `src/business-test/.../common/` as `{Flow}BusinessTestHelper` with a `TestContext` record from the first such test. #24 lost all four of its code findings to rules already listed here, so check a diff for them before the review. A Workflow that passes an `ActivityFailure`'s cause on as text gets the `ApplicationFailure` message `message='<exception message>', type='<exception class>', nonRetryable=false`, so a test can stub and verify that exact string rather than `eq(...)` and `contains(...)` (`ExchangeWorkflowImplTest.causeOf`). #26 lost three findings to the same file of rules: tests of a new feature on an existing class go into that class's `{ClassUnderTest}Test` as a `@Nested` group (`ExchangeCommandHandlerTest.ConversionTests`), never a new `{Feature}{Class}Test`; each value object gets its own test class with its positive case, as its siblings have; and a handler test that verifies a save or publish asserts no return value, even for an idempotent re-run (split it into a `shouldWrite...` and a `shouldAnswer...` test). #126 lost a finding to a lifecycle chain (settle, post, pay out) built inline in two test classes: once a second test class needs the same walk through the state machine, it becomes a `{Name}Fixtures` method (`PayoutFixtures.twoOrdersPaidOutExchange`). #30 lost two more: a domain test of a transition builds the whole expected `ExchangeChangeResult` list with a `withStages` helper and one `usingRecursiveComparison()` (`ExchangeRefundTest`, after `ExchangePayoutTest`), with a derived flag such as `isDelayed()` in a test of its own; and a lifecycle fixture that needs a field changed at creation calls `Exchange.createNew` with `createExchangeBuilder().<field>(...)` and walks the transitions, never the record's canonical constructor (`RefundFixtures.screenedExchangeWithoutRefundAddress`). #46 lost four more: a `lenient().when(port.read(any()))` in `@BeforeEach` to feed a new call every older test now makes (stub it with real values in the tests that reach it), several calls in a `boolean[]` or a loop under `// when` (move the earlier calls to `// given`), and status plus one body field asserted where the whole `ApiError` can be compared. #31 lost a finding to a business test that posted to a new guest route with a raw `HttpClient`: a route the service adds gets its `-client` method in the same change, and the business tests call it and compare the `ExchangeServiceException`'s status and `ApiError` whole. A lifecycle fixture builds a new aggregate (new internal id) on every call, so keep one instance for both the stub and the expected value.

### Spring Cloud Stream's Kafka binder: list exception classes as plain keys, and send record keys as bytes

#23, 2026-12-01. Under Boot 4, `retryable-exceptions` keys in bracket form (`"[com.x.FooException]": false`) fail binding with "Configuration property name ... is not valid"; write them as plain YAML keys (`com.x.FooException: false`). The binder dead-letters with its own `ByteArraySerializer`, so a binder-wide `key.serializer: StringSerializer` makes every dead letter fail with a `ClassCastException`; leave the serializer alone and set `KafkaHeaders.KEY` to the key's UTF-8 bytes (`VenueOutboxHandler`). A body that is not JSON fails with Jackson's `JacksonException` wrapped by the binder, so list `tools.jackson.core.JacksonException` as not retryable too, or it is tried three times.

### A record that publishes an event is a standard aggregate from its first change

#23, 2026-12-01; #76, 2026-12-02. ADR-0020 exempts only custody-service's pool slot from the Architecture standard's aggregate (public ID, `ChangeResult`, static `StateMachine` table with its exception, `statusHistory` whose entries carry status, time, actor and a nullable `reason`, status map) and says "Nowhere else"; #76 left the `reason` out of a new history and a reviewer flagged it. A new record whose change publishes an event, such as venue-service's deposit watch, needs all of it in the proposal; a code reviewer flags a hand-rolled record with guarded methods. Plan it in `design.md` and `tasks.md` before applying. venue-service's `domain.statemachine` and `DepositWatch` are the first full one to copy. Where the standard's sample does not fit here: `StatusHistory.newStatus` takes the `Clock` (ADR-0011), the outbox key stays the Exchange ID (ADR-0014), an internal id a job pages by stays `getTimeOrderedEpoch`, and a query by status needs the current status copied to a column beside the history table.

### The standard's scheduled-job attempt rule needs an ADR before a job may depart from it

#23, #27, 2026-12-02. Architecture › Scheduled jobs counts attempts per item and fails the item at `max-attempts`. A job that polls a vendor until something happens (a credit, a confirmation) cannot count every poll, and ADR-0010 requires an ADR for any departure, which is the user's to accept. Raise it at the proposal step, not after review. A job that calls no vendor and changes no status still falls under the rule: a design.md waiver "by decision" was rejected on #85. Count each item's failures in a column, give the item up at `max-attempts` with an ERROR, catch per item so one failure does not end the run, re-read the item in its own transaction, and page by keyset (`TransferOverdueService`); otherwise a failing item stays at the head of an oldest-first page. A poll that stops at the first vendor-wide failure stalls for good on any per-item fault classed as vendor-wide (a field missing from one answer, a 4xx one item's parameters cause): return those as a result about the item, validate item parameters at the consumer, and move the poll's cursor only past items the vendor answered about (`DepositCreditService`). The reverse costs a review round too: an answer that names no item (an empty body, `null`, a null entry, a maintenance page) is vendor-wide, or a short outage parks every open item. A Feign `DecodeException` cannot tell a broken body from one record's bad field, so keep the fields a record may garble as `JsonNode` and read them in the adapter (`BinanceResponses.WithdrawalRecord`); then every `DecodeException` is about the whole answer.

### A website test that loads the ESLint configuration needs a longer timeout

#9, 2026-12-01. The first `ESLint.lintText` in a Vitest file loads the Next and typescript-eslint configurations, which takes 10 to 25 s while other builds share the machine, so the test passes alone and fails in `make fast` on Vitest's 5 s default. Give such a test (or a `beforeAll` that lints once to warm up) a 60 s timeout, as `direct-fetch-lint.test.ts` and `action-secret-in-client-only.test.ts` do; reproduce by running `npx vitest run` four times at once from `website/`.

### An npm library with a TypeScript peer below 6 breaks `npm ci` on the website

#9, 2026-12-01. The website pins TypeScript 6.0, so a library declaring `typescript: ^5.x` as a peer (`openapi-typescript` 7) fails `npm ci` with ERESOLVE. Check `npm view <pkg> peerDependencies` before choosing one; the generated client uses `@hey-api/openapi-ts`, whose peer range includes 6.

### The OpenAPI document lists an error status per route, not per cause

#75, 2026-12-01. springdoc adds one response for each `@ResponseStatus` on a `@RestControllerAdvice` handler to every route, with only the reason phrase as its description, so `exchange-service/openapi/guest-api.json` never says which failure a 400 or 500 stands for. Moving one cause from 400 to 500 leaves the document unchanged while another handler still answers 400; run `OpenApiDriftIntegrationTest` to prove it rather than editing the file. Prove which cause gets which status with controller and business tests instead.

### A send to a custody vendor is ambiguous once a send was attempted, but not every refusal is

#22, 2026-12-01. A timeout, a 5xx, an answer without a hash, a BitGo transfer reported `replaced`, a 4xx other than 400 and 422 (401, 403, 404 are our configuration; 408, 409 say nothing), and a refusal of a resend that names the sequenceId (or names nothing) can all mean coins left custody. custody-service records the transfer before the call, commits `send_attempted_at` just before the send, gives BitGo its public ID as `sequenceId`, and looks it up (`/transfer/sequenceId/{id}`) before any resend once an attempt is recorded. It fails a transfer on a 400 or 422 of a first attempt, a check failing before any attempt, BitGo reporting the send `rejected`, `failed` or `removed`, or a resend refused with an error code about something else; everything else stays in flight and is dead-lettered for an operator (`TransferService`). Two more guards keep a transfer from being stuck for good or sent twice: a send BitGo never took (connection refused, 429) forgets the attempt, and a send held for approval records the approval and is never sent again. Make each such answer its own `VendorSend` type: one `Refused` for "a 400" and "a dead state" could not be told apart on a resend. "Was the row already there" is not "was it sent". Do the same for any payout or refund path.

### A claim must outlast one delivery's vendor calls, and the retries must outlast the claim

#22, 2026-12-01. With a committed claim (ADR-0022), a delivery that dies holding it makes every redelivery meet it (`TransferRaceException`). If the binder's attempts end before the claim does, the request is dead-lettered with coins possibly sent and no result. Size the claim from every vendor call one delivery makes (look-up + check + send, each connect + read timeout), take it again just before the send, and make the binding's `max-attempts`, `back-off-multiplier` and `back-off-max-interval` (default 10 s) span longer than it, under `max.poll.interval.ms`. Keep the same shape in the test profiles and prove it with a seeded row holding a live claim (`TransferBusinessTest.shouldCompleteFromTheVendorsRecordOnceTheClaimOfADeadDeliveryEnds`); equal short values in both hide it.

### The domain cannot catch Spring's data exceptions: give up a claim with try-with-resources

#22, 2026-12-01. `ArchitectureTest` forbids `org.springframework.dao` in `domain..` and the Coding standard forbids catching bare `RuntimeException`, so a domain service cannot catch the failure of its own clean-up call. An `AutoCloseable` that gives the claim up in `close()` unless the work settled (`TransferService.HeldClaim`) runs on every exception without catching any, and a failure in `close()` is added to the exception in flight as a suppressed one instead of masking it.

### A scheduled job runs against the WireMock server every test shares, so switch it off in the test profiles

#77, 2026-12-01. A `@Scheduled` job in a cached integration or business context keeps calling the per-JVM WireMock server while other test classes stub it, and its first run can come before `BusinessTest.resetStubs()` or after it. custody-service's `TransferWebhookReconciliationJob` is a bean only when `application.schedule.transfer-webhook-reconciliation.enabled` is not false, and both `application-test.yml` files set it false. Its business tests switch it on with `@TestPropertySource` and 200 ms delays, stub BitGo in a static `@BeforeAll` (before the context starts), make the stubs answer as BitGo would after each change (WireMock scenarios, so a later run does not add again), and wait for the outcome itself rather than for a gauge that also reads 0 before the first run.

### A test's vendor read timeout must sit well above a normal stub answer on a loaded machine

#77, 2026-12-01; #146, 2026-12-08. A WireMock answer with no delay took over the test profiles' 1 s vendor read timeouts when several suites ran at once (custody-service's BitGo; venue-service's Binance in `VenueOrderBusinessTest`), so the test saw a timeout it did not ask for ("Read timed out" or "request timed out" in the XML report under `build/test-results/`). The test profiles now read with 3 s, and a stub slowed on purpose to prove a timeout answers after 4 s; keep a new slowed stub above the read timeout it runs with, and when a profile states a relation (a claim outlasting its vendor calls), recompute it with the new timeout. A delay equal to a route's own budget (a `WebAsyncTask` timeout) races it, since Tomcat checks async timeouts once a second.
### `withSystemProperties("X=")` removes X rather than setting it empty

#77, 2026-12-01. Spring Boot's `TestPropertyValues` (behind `ApplicationContextRunner.withSystemProperties` and `withPropertyValues`) treats an empty value as "clear the property", so a test of an empty environment variable runs with `application.yml`'s default instead. Add a `SystemEnvironmentPropertySource` with the empty value through `withInitializer` instead, as `custody-service/.../application/config/DepositConfirmationsPropertiesTest` does.

### Feign's default client sends a POST without a body twice when the connection ends without an answer

#25, #91, 2026-12-02. With `spring-cloud-starter-openfeign` and no `feign.Client` bean, Feign runs on `HttpURLConnection`, which resends a request once by itself when the server closes the connection before answering (`sun.net.http.retryPost`, default true), so `Retryer.NEVER_RETRY` does not make a vendor write happen once. A WireMock stub with `aResponse().withFault(Fault.EMPTY_RESPONSE)` shows two POSTs for Binance's order, whose parameters are in the query. It shows one for BitGo's `sendcoins`, because Feign's `DefaultClient` streams a body and `HttpURLConnection` never resends a streamed request. So an `EMPTY_RESPONSE` test of a POST with a body passes on either client. Pin the client itself: venue-service (`BinanceFeignConfiguration`) and custody-service (`BitGoFeignConfiguration`) give their vendor client a JDK `Http2Client` bean pinned to HTTP/1.1, which retries only a connection it could not make. `BitGoFeignConfigurationIntegrationTest` asserts it through `FeignClientFactory.getInstance("bitgo", Client.class)`. Do the same for any vendor write. A bare `Http2Client` leaves the body unbounded on Java 25: Feign's read timeout becomes the JDK request timeout, which ends at the headers, and Feign reads the body later with no limit. `Http2Client` also reads a gzipped answer's header inside `execute`, so a deadline that starts after `execute` returns misses that stall. And it follows redirects whenever the Feign `Options` say so (Spring Cloud OpenFeign's default is to follow), rebuilding its `HttpClient` from them whatever `Redirect` policy the bean was built with; a 307 or 308 then sends the POST again to the Location. custody-service's `DeadlineClient` runs the call and the body's read under one connect-plus-read deadline and hands the delegate `Options` with `followRedirects` false; `StalledBodyServer` (WireMock cannot stall a body after its headers, plain or gzipped) shows the hangs. venue-service's Binance client runs on a bare `Http2Client` and still has both gaps.

### A fee summed from a vendor's trade list must check the list is complete

#25, 2026-12-01. A trade list can lag the order or end at one page, and summing its commissions then understates the fee for good. Use the list only when its quantities add up to the order's executed quantity, and treat any other answer as unusable (`BinanceOrderAdapter.tradesOf`). Write every final status of a vendor order into the spec from the vendor's documentation (Binance also has `EXPIRED_IN_MATCH`): a reviewer checks the code's list against the spec's.

### Free text compared on an idempotent retry must be well-formed Unicode

#37, 2026-12-01. A lone UTF-16 surrogate (`"ops-\ud800"`, sent as the JSON escape) passes `@NotBlank`, `@Size` and `@Pattern`, but the JDBC driver writes it to MySQL as `?`, so an identical retry no longer equals the row and is refused. Add `@Pattern(regexp = "\\P{Cs}*")` to every text field a retry compares (`ReviewDecisionRequest.WELL_FORMED`). Test it through MockMvc with a raw JSON body holding the `\\ud800` escape, as `InternalComplianceRecordControllerIntegrationTest` does, rather than a serialized request whose surrogate must survive the String-to-bytes step intact.

### An operator identity is personal data: log the Exchange ID and key, not who acted

#37, 2026-12-01. Reviewers flagged `log.info("... by {}", operator)` under the Logging standard's "never personal data": the Ops Console sends a person's name or email. The compliance record keeps who acted; log lines carry only the Exchange ID, the idempotency key and the outcome.

### `encodeURIComponent` throws on text a Guest typed or pasted

#16, 2026-12-01. A lone UTF-16 surrogate (half an emoji from a cut paste) makes `encodeURIComponent` throw `URIError`, so a form that builds a link from free text silently does nothing. Replace lone surrogates with U+FFFD first, with the regex in `website/src/support/support-mailto.ts` (`String.prototype.toWellFormed` is missing from browsers Next.js still targets, such as Firefox before 119) and test it with `'\uD83D'`; a review round found it on #16.

### A BitGo transfer in state `replaced` still moves the coins, under the transfer it names

#85, 2026-12-02. BitGo's transfer reference (`GET /api/v2/{coin}/wallet/{walletId}/transfer/{id}`) defines `replaced` as a stuck low-fee transfer replaced by a new transfer with a higher fee, and lists `replacedBy`/`replaces` (transaction IDs, and transfer IDs under `metadata`). So a failed result for a replaced send risks paying twice (ADR-0022: never a guessed result). Follow `replacedBy` or leave it in flight. `removed` is a re-org of a transfer that was already `confirmed`, so it can come after a completed result. Neither the docs nor the reference say whether the replacement keeps the `sequenceId`; check that in the test environment (#47).

### Guest-facing copy must not state a figure that is configuration

#16, 2026-12-01. The Exchange expiry and the Estimate drift threshold are configuration (#3, story 77), even where an ADR gives an example value, so copy that says "24 hours" or "2%" goes stale when an operator changes them and costs a review round. Describe the behaviour and point to what the Exchange's own pages show, or read the figure from the same configuration the service uses.

### A 404 is "not found" only when exchange-service's error code says so

#14, 2026-12-02. exchange-service answers a 404 for an unknown route too (`CSW-EXC-0003`), and an ingress or proxy can answer one with no body at all, so a website page that shows "no such Exchange" on any 404 tells a Guest their Exchange is gone when the API is merely misrouted. Match the code (`CSW-EXC-0019` for an unknown Exchange, see `website/src/api/guest-api.ts`) and treat every other 404 as a failed read; review found this twice on #14.

### A page that polls must not chain an independent read onto the polled one

#14, 2026-12-02. On the status page, reading the Assets together with the Exchange let a slow Assets answer delay both the shown Status and the next poll. Give each read its own loop with one request in flight at a time, and test it with a fake answer that never arrives (`service.on(path, () => new Promise(() => {}))`, see `website/src/exchange-status/ExchangeStatus.test.tsx`). #31, 2026-12-05: an action on the same page races the poll, so a read sent before the action and answered after it put the old state back; number every request about the Exchange when it is sent and show an answer only when no answer to a later request was shown (`ExchangeStatus` `isNews`). Test it with a read whose answer the test releases after the action's, and later reads that never answer.

### Run website tests through Gradle, not `npx`: the system Node is too new for `npm ci`

#13, 2026-12-02. A fresh worktree has no `website/node_modules`, and `npm ci` with the system Node (23) fails on an engines check (`@exodus/bytes` wants 20.19, 22.12 or 24+), so `npx vitest run` cannot load `@vitejs/plugin-react`. `./gradlew :website:unitTest` installs and runs the pinned Node (`nodeVersion` in `gradle.properties`); use it for a single red-green step.

### A parsed value that can come out empty needs its own message, not a silent write

#13, 2026-12-02. `addressFromQr` returns `""` for a payment URI with no recipient (`ethereum:<token>/transfer?uint256=1`, `bitcoin:?amount=0.5`), and the scanner handed that to the field, wiping what the Guest had pasted; the final review round found it. When a parser of Guest input can find nothing, treat the empty result as a failed read at the call site (`QrScanner` shows `NO_ADDRESS_IN_CODE` and leaves the field alone) and write the "holds nothing" scenario into the spec at the proposal.

### Make a database write fail with a temporary check constraint, not a spied repository

#35, 2026-12-02. A `@MockitoSpyBean` on a repository adapter (and the `any()` its stubbing needs) breaks the Testing standard's integration-test mocking rule and cost a review round. To prove that a failed write rolls back its transaction, add a constraint the request can break in `@BeforeEach` and drop it in `@AfterEach` (`alter table ... add constraint chk_test_... check (reason <> '...')`, then `drop check`), as `CreationPauseFailureIntegrationTest` does; MySQL 8.4 enforces it and the class shares the cached context.

### Bound a page number too: Spring Data JPA answers an offset past `Integer.MAX_VALUE` with a 500

#35, 2026-12-02. `PageRequest.of(page, size)` accepts any page, but the query throws `InvalidDataAccessApiUsageException("Page offset exceeds Integer.MAX_VALUE")`, which reaches `handleUnexpected`. Give every paged route `@Max(Integer.MAX_VALUE / MAX_SIZE)` on `page` beside the size bounds (`ListOperatorActionsQuery.MAX_PAGE`).

### Every vendor read in an adapter follows ADR-0019, follow-up reads included

#85, 2026-12-02. A second read inside one adapter method (BitGo's replacement read through `replacedBy`) that returned null on a 4xx or an unreadable body turned the webhook's answer into 200, so BitGo never delivered it again; the final review round found it. Classify every vendor call as the method's first call is: unavailable to `WalletServerException` (503), a 4xx to `WalletClientException` (500), an unreadable or empty body to `WalletResponseException` (503, and tried again on the request path).

### design.md binds the change: a Risks line is a requirement, and a Non-Goal cannot waive a standard or ADR

#85, 2026-12-02. design.md said a redelivered request "also looks the send up and completes it if confirmed" as the backstop for a missed webhook, but nothing did, and the final review round reported it as missing. Reviewers read every Risks line against the code. Give each mitigation a task in `tasks.md` and a test, or move it to Non-Goals. #21, 2026-12-02: the reverse holds too. A Posting request published as the action of the deposit's confirmation, with "consuming ledger-service's results" listed as a Non-Goal, was reported as a breach of the triplet rule and ADR-0024's wait, and cost a rework at the fix stage. Every request exchange-service sends another service is a step: a `{STEP}_TRIGGERED/_COMPLETED/_FAILED` triplet whose result the Workflow waits for with a timeout, even when nothing downstream reads the result. Departing from that needs an ADR (ADR-0010), which is the user's to accept, so raise it at the proposal; the Deposit Address release is the one exemption so far (ADR-0029), under the conditions it lists. #31, 2026-12-05: a Non-Goal "an idempotent replay of the route" did not waive Architecture › Idempotency keys; a Guest's POST that starts a refund or other transfer takes an `Idempotency-Key` stored on the aggregate from the proposal on, with the website's form keeping one key per payload for its retries.

### A multi-step change needs a `{Aggregate}StateUpdater`, and a nested value object is a JSON column

#18, 2026-12-02. Reviewers check two rules a design can miss: an aggregate method returns one `{Aggregate}ChangeResult`, and a chain of changes runs through `{Aggregate}StateUpdater.apply(aggregate, steps)` in `domain.{aggregate}`, with each Stage change logged at INFO with its from and to (`ExchangeStateUpdater`, `Exchange.depositSteps`). A nested value object with no identity of its own is stored as one `@JdbcTypeCode(SqlTypes.JSON)` column, not `@Embedded` columns (`DepositJson`). Hibernate maps it with the Jackson on the classpath without any configuration; keep amounts as decimal strings inside it, because MySQL reads a JSON number back as a double. A value read from a consumer's record, such as an amount, also needs its domain guard (positive), so bad data is dead-lettered at once.

### Renumber your Flyway migration after every merge of `main`: two `V{N}` files merge without a conflict

#35, 2026-12-02. A branch's `V2__35_...sql` and main's `V2__18_...sql` have different names, so git merges them silently, the branch's own `make check` passes, and the merged service fails at start-up with "Found more than one migration with version 2". After each `git merge origin/main`, `ls exchange-service/exchange-service/src/main/resources/db/migration` (or the service's own folder) and move yours past the highest version before running `make check`.

### After a merge of `main`, look for main's new tests that build what your change made required

#21, 2026-12-02. A merge with no conflict in a file still broke it: the branch added required fields to `ExchangeProperties` (`posting-timeout`, `screening-timeout`), and main's new `LateDepositWindowPropertiesIntegrationTest` set only the old properties, so its context failed to start under `make check`. Main's new business test also brought another copy of the helper steps the branch had just moved to `ExchangeBusinessTestHelper`. After `git merge origin/main`, list the files main added (`git diff --name-only --diff-filter=A HEAD^1 HEAD`) and fix the ones that build a record, configuration or Workflow your change altered, before running `make check`.

### Every list route pages, even over a set that cannot grow: plan the page and a view from the proposal

#35, 2026-12-02. `GET /ops/v1/creation-pauses` answered a plain list of at most 13 scopes, loaded as whole aggregates, and the review reported both breaches; the Architecture standard's paging and database-view rules have no exception for a bounded set. Give every list route a `List{Aggregate}Query` with page bounds and a read-only `{Aggregate}ViewEntity` over a database view from the start (`CreationPauseViewEntity`, `exchange_creation_pause_view`), and let the view do the ordering.

### A client component's form works as a plain HTML form until hydration

#15, 2026-12-02. Next server-renders `'use client'` components, so a form whose only guard is a React `onSubmit` is submitted natively (a GET to the page with its named fields in the query string) when the Guest presses Enter before the script runs; the review caught a pasted private link's secret going to `/track?exchange=...`. Give a field that can hold a secret no `name`, and prove it from the server markup: `renderToStaticMarkup`, `new DOMParser().parseFromString(...)`, fill the input, and expect `new FormData(form)` to be empty (`website/src/app/track/page.test.tsx`).

### A change that reverses a behaviour must also fix learnings.md and every clause it rewrites

#102, 2026-12-02. #102 made an unusable vendor answer 503 instead of 500, but two learnings entries still told agents to expect 500, and a MODIFIED scenario rewritten for the new status dropped a clause of main's (what a redelivered request does), which archiving would have lost; the review round found all three. Before proposing, `grep -n` learnings.md for the old behaviour and fix or delete what it says; when a MODIFIED block rewrites a THEN, carry over each clause of main's version that still holds. #30 amended ADR-0024 to admit two more synchronous reads and reworded ADR-0008 and the port's comment, but `harness.md` still called the funding-address read "the one synchronous call an Activity makes"; after amending an ADR, `grep -rn` the docs and code comments for the exact phrase it retires.

#36, 2026-12-02. The same holds for a call to another crypto-swap service's `-client`: a 200 whose body is not JSON, or one that decodes but lacks a field, is Unavailable (tried three times, then 503), not a sanitised 500; the review round found both in exchange-service's ledger and compliance adapters. A `-client`'s `unreadableAnswer` carries the answer's 2xx status, so a `translate` whose refused branch is "every status below 500" calls it a refusal: refuse only 400 to 499 (`LedgerServicePostingAdapter.translate`). Only an answer about another Exchange stays a 500. Both compliance-service adapters share one classification (`ComplianceServiceFailures.translate`, #115). A requirement in another capability that states the old behaviour needs its own MODIFIED delta too (#135: `exchange-refund` still said the late address is saved).

### After merging `main`, refresh each MODIFIED block from main's spec before archiving

#29, 2026-12-02. A MODIFIED block replaces main's whole requirement, so when another issue merged while yours was open and added a scenario or sentence to the same requirement, `openspec archive` refuses ("current spec contains scenario(s) not present in the modified block") and changes nothing. Copy main's current requirement from `openspec/specs/<capability>/spec.md` into the delta, re-apply your edit, run `openspec validate <change> --type change`, and archive again.

### A pool lock serialises only the paths that take it before their first read

#76, 2026-12-02. custody-service serialises webhook deliveries with the Deposit Address pool row lock (`DepositAddressRepository.lockPool`) under READ_COMMITTED, so a read made before the lock does not see a concurrent delivery's uncommitted insert. #76's drop path first read the transfer's deposits to learn which pools to lock, and a review found that a live report and a drop of one transfer delivered together could then lose the drop for good. Every path into a handler that another path can race must take its locks before its first read; when the input names no key to lock (a dropped BitGo transfer lists no credits), lock every pool in the same order the other paths use, and pin the order with an `InOrder` unit test.

### A change that touches `ledger-service/` or `custody-service/` waits for a human, fixtures included

#36, 2026-12-02. Step 8.3 of `/issue-to-pr` is decided by `git diff --name-only`, so one fixture added to `ledger-service-api`'s `testFixtures` (as the Testing standard asks for another service's contract objects) kept an exchange-service-only change from merging. Decide at propose time whether the change needs such a fixture, and say in the proposal that the pull request will wait for a human.

### NullAway checks `testFixtures` but not the test source sets

#36, 2026-12-02. A fixture that passes `null` to another service's contract record (to stub an answer that lacks a field) fails `compileTestFixturesJava` with NullAway's "passing @Nullable parameter", while the same line compiles in `src/integration-test`. Give such an answer as a JSON string and stub it with the stub definition's `respondsWithBody` (`ComplianceServiceFixtures.recordLackingAList`).

### ADR-0024's list of synchronous calls is closed: an Activity's HTTP read is a hand-off, not a design argument

#24, 2026-12-03. ADR-0024 (and ADR-0008's refinement note) says Activities do not call other services over HTTP and names the only synchronous calls left; ADR-0014's "data needed to finish a request" does not admit a new one, and a design.md that argues otherwise is overruled in review. When a Workflow step needs another service's data (#24's Venue funding address), hand off at step 2 with the options (amend the ADR, a Kafka request and result, configuration, a read at creation) instead of building it. A port an HTTP request path already uses does not carry over: #30 needed custody-service's fee estimate (`NetworkFeeProvider`, used by the Ops Console's return) and the pair's limits (`VenueTermsProvider`, used by the Estimate API) inside the Workflow, and each was a hand-off. An Activity that can fail before its Stage changes has no result wait and so no timeout: the unbounded retry of `ExchangeWorkflowImpl.ACTIVITY` loops forever on a 4xx or a wrong answer with no operator stop, so such a call needs non-retryable failures and a Stage for the operator.

### `gh issue view` prints nothing in the agent shell; read issues as JSON

#44, 2026-12-03. `gh issue view <n> --comments` exits 0 with no output when its output is not a terminal, so an issue looks empty and its later decisions are missed. Read it with `gh issue view <n> --json title,body,labels,comments` and print the fields, as `docs/agents/issue-tracker.md`'s list command already does with `--json`.

### Another service's contract change is the user's decision: raise it at the proposal

#44, 2026-12-03. Recording coins no Exchange holds needed ledger-service's `PostingRequestedEvent` to take a Deposit Address in place of an Exchange ID, a new account (`OWED_TO_UNKNOWN_SENDERS`) and an amendment to ADR-0014's keying exception; the return also needed a fee policy no spec gave. None of that is design.md's to settle. When an issue's acceptance criteria need a contract, account or policy another service or ADR does not give, hand off at the proposal with a proposed answer, as #44's first run did.

### An operator's Idempotency-Key is not a Guest's: give an Ops Console route its own resolver

#44, 2026-12-03. `application.controller.guest.argumentresolver.IdempotencyKeyArgumentResolver` accepts only a random UUID (ADR-0012); reusing it on an Ops Console route refuses the standard's 3 to 36 character keys. Ops routes take `@OperatorIdempotencyKeyHeader String` (`application.controller.ops.argumentresolver`), and the header name is `OpsRoutes.IDEMPOTENCY_KEY_HEADER`.

### Keep every attempt's Idempotency-Key, not only the latest

#44, 2026-12-03. An aggregate whose failed step can be asked again (a return after a failed return) must check a request's key against every earlier attempt, or a late retry of the first request starts a third send. Store the keys in a child table unique on (aggregate, key), as `exchange_unassigned_deposit_return_order` does.

### The HTTP client resends a GET after a reset connection: count tries on a 5xx stub

#44, 2026-12-03. With WireMock's `CONNECTION_RESET_BY_PEER` fault on a GET, an adapter with `@Retryable` up to three tries shows six calls, because the client retries an idempotent request once on its own. Assert the try count with a 500 or 503 stub, and only the exception for a fault.

### Commit a test class as soon as it compiles, even mid-task

#44, 2026-12-03. The first apply run of #44 ended mid-task with its unit tests, a repository test and fixtures uncommitted in a worktree, so a resuming run had to find and verify them by hand. Commit and push work in progress (the skill's "every commit is pushed") at each test class, not only at a task's end.

### Two branches can take the same Flyway version without a git conflict

#24, 2026-12-04. #24 and #44 ran in parallel and both added `V5__…` to exchange-service's migrations; the file names differ, so the merge showed no conflict and only an integration test failed ("Found more than one migration with version 5"). After merging `main` into a branch, list `db/migration` and renumber the branch's own migration past `main`'s highest. Never renumber one already on `main`. The same merge left two consumers for one binding (`TransferResultConsumer`): when both sides add a class at one path, merge their routing, not one side's.

### A design's Non-Goal cannot narrow the user's decision on the issue

#26, 2026-12-04. The decision comment defined the tradable remainder by "step size and minimum notional"; `design.md` waived the notional as a Non-Goal because it needed a vendor read at settlement, and the spec reviewer took the decision comment as the authority and flagged it. When a decision names a rule the design finds costly, implement it (venue-service now reads `exchangeInfo` and `ticker/price` once a part-filled order exists) or hand off with the cost, rather than recording the gap as a Non-Goal.

### Before ticking a task that names test cases, find a test for each named case

#28, 2026-12-04. Task 3.3 named "not positive" among `ExchangeWorkflowImplTest`'s cases, but every payout test stubbed `requestPayout` to answer a wait; the null answer was covered only by the Mockito default in other nested groups, and the spec review flagged it as partial. Grep the test class for each case a ticked task or spec scenario names, and give a request Activity's null answer its own test with an explicit `willReturn(null)` (`WhenConverting.shouldCompleteWithoutWaitingWhenThePayoutCannotBeRequested`). The same review again caught `never()` with `any()`: keep the ignored signal in a variable and verify `never()` with it. #41 missed it again: four consumer cases named in task 5.1 were tested only in the handler's unit test, not through the binding the task named. Before the tick, list the task's cases beside the test method that plays each, in the test class the task names.

#30, 2026-12-05. ADR-0011's run-twice rule covers every new handler method an Activity calls, the ones that apply a result or a timeout included: the review found the refund's Posting result and Posting timeout without one while every request Activity had its test. List the handler's new public methods and grep `ExchangeCommandHandlerTest` for a `shouldWriteNothing...` test of each (`RefundTests.shouldWriteNothingForARefundPostingResultAppliedAgain`).

#46, 2026-12-05. A stub written for a scenario is not a test of it: `CustodyServiceStubs.stubPoolEmptyForAnyExchangeOnTheFirstTry` was added for "pool empty, then a retry", the task was ticked, and no test called it. Before the review, grep each new `testFixtures` method for a caller; one with none marks a scenario left untested.

### A change to what a service does must also change its row in `harness.md`'s Layout table

#126, 2026-12-05. The exchange-service row of the Layout table spells out every Posting's legs, topics and timeouts, and each feature PR (#24, #26, #28) updated it; #126 changed the payout Posting's legs without touching the row, and both reviewers flagged it. Tasks and issues never name the row, so before step 4 `grep -n` the row for each term the change alters (an Account, a reference, a variable) and rewrite the clause.

### `new EnumMap<>(map)` throws on an empty map that is not an `EnumMap`

#46, 2026-12-05. The copy constructor needs at least one key to learn the enum type, so a configuration record that copies an absent block (`Map.of()`) fails start-up with "Specified map is empty" instead of its own "No ... for [every Asset]" message. Copy into `new EnumMap<>(Asset.class)` entry by entry, as custody-service's `ConfirmationThresholds` and `PoolLowLevels` do, and test the empty map.

### A JSON column loses an `Instant`'s microseconds; store times as ISO-8601 strings

#32, 2026-12-05. Jackson writes an `Instant` field of a `@JdbcTypeCode(SqlTypes.JSON)` record as a number of seconds, which is read back as a double, so `10:28:07.946765Z` returns as `10:28:07.9467652Z`. The fixtures' times happen to survive a double, so a round-trip test passes until a real clock's time is stored. Keep times in a `*Json` record as `String` (`Instant.toString()` and `Instant.parse`), as amounts are kept as decimal strings (`ApprovalJson`), and round-trip one time with odd microseconds in `ExchangeRepositoryAdapterIntegrationTest`.

### A Workflow test whose Activity returns a result wait it never gets hangs `getResult` forever

#32, 2026-12-05. On the time-skipping environment an unstubbed Activity mock returns null, which most request Activities treat as "nothing requested", but one stubbed with a `ResultWait` (such as `requestRefund`) leads to the next request (`requestRefundPosting`), and an unstubbed wait there keeps the Workflow running, so `getResult` never returns and the Gradle run sits past ten minutes. Stub and signal every wait a test's path reaches, as `WhenNoRefundAddressIsOnFile` does, and run a single Workflow test class with `timeout` so a hang shows; `jstack` on the `GradleWorkerMain` process names the stuck test line.

### A new Stage that feeds existing steps needs every `*Unrequested` guard widened too

#32, 2026-12-05. Adding a transition from a new Stage into an existing step (`AWAITING_APPROVAL` → `SWEEP_TRIGGERED`, `SWEEP_FAILED`, `REFUND_FAILED`) is not enough: `ExchangeCommandHandler`'s `sweepUnrequested` and `refundUnrequested` act only from the Stages listed in their guards, and answer "changes nothing" otherwise, so the Exchange is stranded with no ERROR line while the Workflow ends. Workflow tests mock the Activities and never catch it; both reviewers did. For each step a new Stage feeds, add a handler test that enters its `*Unrequested` method from that Stage, and check whether the same method is also the fallback of an earlier step (`sweepUnrequested` follows a failed `checkAmountReceived`) before widening its guard.

### A consumer of exchange-service's own Status topic runs under every full-context test

#41, 2026-12-05. The Notifier reads `exchange-exchange-status-notifications`, which every integration and business test that moves an Exchange writes to, so a vendor it calls is called from tests that never mention it; with no stub each call fails and is retried until dead-lettered. `FullContextIntegrationTest` and `BusinessTest` therefore stub Postmark to take any email in `resetStubs`, and a test that wants another answer stubs a send of its own, which WireMock prefers because it was added later. A later consumer of the Status topic that calls out needs the same.

### Never make a vendor's `FeignException` the cause of an exception a consumer throws

#41, 2026-12-05. Feign puts the response body in the exception's message, and the Kafka binder writes the whole stack trace, causes included, into the dead-letter record's `x-exception-stacktrace` header and logs it at ERROR, so a vendor answer that names a person (Postmark's `Message` can quote the recipient) leaks. Build the domain exception from the status and error code only (`EmailRefusedException.of`), and assert in the consumer test that the dead-letter headers do not hold the personal data.

### `EntityManager.persist` in a `@Component` adapter throws Hibernate's exception, not Spring's

#41, 2026-12-05. Only Spring Data repositories and `@Repository` beans translate persistence exceptions, so a duplicate key from `persist` and `flush` arrives as `org.hibernate.exception.ConstraintViolationException`, a `jakarta.persistence.PersistenceException`. To answer a duplicate rather than throw, run the insert in `TransactionTemplate.executeWithoutResult`, catch `PersistenceException` and check whether the row exists (`NoticeRepositoryAdapter.record`). In the same run: a `@Validated` `@ConfigurationProperties` record's start-up failure names the camelCase field (`on field 'websiteUrl'`) in its root cause, not the property name. A duplicate-key insert that joins a caller's `@Transactional` method marks that transaction rollback-only even when the adapter catches it, so the caller's commit fails with `UnexpectedRollbackException`; keep the isolated insert, and treat only a violation of the named unique constraint as a duplicate (`OperatorActionRepositoryAdapter.recordOnce`, #38).

### A new writer of an Exchange field reopens the check-then-act of every Activity that reads it

#42, 2026-12-05. Activities such as `RefundRequester.requestRefund` read the Exchange outside a transaction, choose a path from a field (`refundAddress() == null`), then call a `@Transactional` handler method that re-reads it but trusts the choice; that was safe only while nothing else could write the field at that Stage. When a change adds a writer (an operator route, a new signal), grep the Activities and handlers for reads of the field and re-check it inside the handler's transaction, throwing the retryable `ConcurrentChangeException` when it changed; a version check does not help, because the handler's read already sees the new value. The code review of #42 found this; the spec review did not.

### Never run Gradle while a background `make check` runs

#43, 2026-12-05. Two Gradle builds in one project break each other without saying so. A test run started beside a background `make check-changed` rebuilds jars under its business tests (`ZipFile invalid LOC header`, an `ApplicationContext` that fails to load), and the stop hook's `make fast` at the end of a turn races the same `test` task for `build/test-results/test/binary` (`NoSuchFileException` or `EOFException` on `in-progress-results-generic.bin`). Start the background check and run no Gradle task until it ends; since 2026-12-06 the stop hook skips its `make fast` while a Gradle build runs in the checkout, so no `make fast` is needed before the check, which runs `fast` itself. #169, 2026-12-11: a `make fast` started as a background command just before the turn ended still raced the hook's own `make fast` (both failed with `EOFException` and "Could not pack tree"), so run `make fast` in the foreground at the end of a step.

### When the branch yours was stacked on is squash-merged, merge its last commit before `main`

#43, 2026-12-06. A branch made from another issue's branch carries that issue's commits, and once that issue's PR is squash-merged, `git merge origin/main` re-conflicts every hunk it touched (#138 stopped on 17 files). First merge the stacked-on branch's last pushed commit (`git merge <sha>`), which conflicts only where your change meets what `main` gained meanwhile; then `git diff --quiet <sha> origin/main` shows whether that commit's tree is main's, and if so `git merge origin/main` may still conflict, but its result is your tree (`git checkout HEAD -- .`, then commit). Check `git status` after every merge before starting `make check`: a merge that stopped leaves conflict markers that the check only reports minutes later.

### A Workflow decision must read what its `Async.procedure` has not yet taken

#33, 2026-12-06. State an `Async.procedure` fills is only what it read since it started, and the root thread wakes before it, so a signal in the same Workflow task as a timer is still in the queue when the root thread decides. Before a decision on that state, seed it from what the main loop already saw (`latestSeen`), and `Workflow.await(queue::isEmpty)` so the procedure takes every queued signal; both reviewers of #33 found the gap.

### Measure `make check` with `--continue`, and compare PIT runs by detected or not, not by status

#143, 2026-12-06. Without `--continue`, one failed task stops Gradle from starting the others, so a profile of a failed run covers only part of the build (#143's first baseline left out venue-service's container suites). Under load PIT moves a mutation between `TIMED_OUT` and `KILLED` from run to run on the same tree and settings (custody-service `DepositAddressService.assignOrWait`); both count as detected, so compare the mutation list and the score, not each status. Under the worker cap every task holds a slot, so "off the critical path" does not show that a shorter task saves nothing: PIT's threads saved about 2 minutes that way. Measure before you drop a candidate.

### A Stage that admits a write of a field must also be a Stage whose Workflow is told of it

#34, 2026-12-08. `refundAddressSettable` (the operator's route) and `awaitsRefundAddress` (which decides whether `RefundAddressGiven` is published) are two predicates over the same Stages; widening one without the other let an operator save an address in `HOLDING_MOVE_FAILED` with no signal, so the later claim waited for ever. Both reviewers found it. When a change adds Stages to a write's guard, list each admitted Stage beside the event or signal it emits, and test the emitted event per Stage (`ExchangeTest.shouldTellTheWorkflowOfAnOperatorsAddressInEachHoldingStageWantingOne`).

### On the time-skipping environment, an Activity's retry backoff passes only while the test sleeps

#34, 2026-12-08. A test that waits with `await()` for a fallback Activity (such as `moveUnrequested`) after a request Activity fails every attempt never sees it unless the Workflow completes (`getResult` skips time) or the test calls `environment.sleep` past the backoff (ten attempts up to a minute apart: sleep 15 minutes, under any result timeout that follows).

### A mechanical edit across the tree is checked by counting what must survive, in every spelling the standards use

#149, 2026-12-08. The comment removal kept the test markers by matching `// when / then`, and its before-and-after count used the same pattern, so it agreed with itself while 31 tests lost markers: the Testing Standard spells `// when/then`, and some markers carried text (`// then: ...`). The code review found it. Count survivors per file with a pattern looser than the edit's (any marker word that starts a comment), compare per file, and read the standards for every spelling first. `git grep -E` does not know `\s`, so a count with it is silently zero: use Python or `git grep -P`.

### Error Prone reads comments: a catch block that holds only a comment is not empty

#149, 2026-12-08. Deleting the comment from `catch (IOException closed) { // ... }` made Error Prone's `EmptyCatch` fail compilation (warnings are errors). Deleting comments can change what a compiler check sees; compile every source set (`make fast`) before trusting a comment-only diff.

### Checkstyle rules on comments read comment tokens; raw-line rules misread strings and text blocks

#149, 2026-12-08. `RegexpSingleline` sees a text-block line as code or comment alike. Use `TodoComment` (its `format` runs over each line of a comment's text, including the empty piece after a line break, so let empty text through), `TrailingComment` for comments after code, and `IllegalToken` on `BLOCK_COMMENT_BEGIN`. `SuppressWithNearbyTextFilter` matches raw lines, so anchor its pattern to the line start (`^\s*@SuppressWarnings\s*\(`).

### A Workflow that now waits for a signal hangs every test that waited for its result

#38, 2026-12-08. Making a step wait on an operator's signal with no timeout (`DEPOSIT_HELD` waits for `reviewDecided`) keeps the Workflow running, so existing tests that called `getResult` after reaching that step, in `ExchangeWorkflowImplTest` and `ExchangeWorkflowExpiryRaceTest`, wait until they time out. Grep the Workflow tests for the Stage or Activity that now waits and have them await that Activity call (`awaitTheHold`) or the Stage instead of the result. Business tests are hit too: one that asserts `WORKFLOW_EXECUTION_STATUS_COMPLETED` after reaching the stop fails only in the gate's `businessTest` (#167, `ExchangeSweepBusinessTest`), so grep `src/business-test` for that status as well and have it await the Guest's read and assert `RUNNING`.

### `QrScanner.test.tsx` can fail once under `make fast` and pass alone

#38, 2026-12-08. The website's `QrScanner.test.tsx` failed once in a full `make fast` on a branch that did not touch it, and passed 8/8 when run alone with `npx vitest run src/...`. Rerun it alone before treating it as caused by the change.

### A column generated from a JSON key reads a JSON `null` as the text `null`

#45, 2026-12-08. The JSON columns store an unset field as `"transactionHash": null`, and MySQL's `col ->> '$.key'` turns that into the four-letter string `null`, so a search column built on it matches a search for `null`. Guard the expression with `CASE WHEN JSON_TYPE(col -> '$.key') = 'STRING' THEN ... END` (`V19__45_search_transfer_hashes.sql`), and test it in the repository adapter's integration test by searching for `null` against a saved row whose field is unset.

### `KafkaTestTopic` reads a topic from its beginning, so give each test its own reference

#120, 2026-12-08. `KafkaTestTopic` seeks to the beginning of every partition. A test that awaits a Posting request by key or reference therefore also sees records that earlier tests in the same JVM published. Build each such test's aggregate from its own transfer ID (`UnassignedDepositFixtures.returnTriggered(String transferId)`), and match the record on its reference, not only on its key.

### A design note does not excuse an asynchronous step from its status triplet

#120, 2026-12-08. #120's first design posted a failed return's fee with no status of its own, so that the deposit stayed returnable. The code review cited Architecture Standards §4, and only an ADR overrides a standard. Give every asynchronous request a `{STEP}_TRIGGERED` → `_COMPLETED`/`_FAILED` triplet from the start, and make the end states eligible for whatever the step must not block.

### macOS `sed` has no `\b`; rename identifiers with `perl -pi`

#151, 2026-12-08. `sed -i '' 's/\bname\b/other/g'` on macOS matches nothing and exits 0, so a rename looks done and `make fast` passes on the old names. Use `perl -pi -e 's/\bname\b/other/g'`, then `grep` for the old name.

### MockMvc never fires a `WebAsyncTask` timeout

#160, 2026-12-08. `asyncDispatch` only waits for an async route to finish, for as long as the task's own timeout, and then throws "Async result ... was not set during the specified timeToWait". A route that retries the venue can outlast its 2 s test timeout on a loaded runner. `RestControllerAbstractTest.perform` waits 15 s first; test the timeout's own answer (503) against a running server or the controller, not through MockMvc.

### Read the Temporal test clock inside an Activity, not after `getResult`

#161, 2026-12-08. While `getResult` waits, the test server skips time, and once the Workflow completes it can skip to the Workflow's 10-year execution timeout before the clock is relocked, so `environment.currentTimeMillis()` read after `getResult` is sometimes 87600 h later on a loaded CI runner and never locally. To assert when something happened, record the clock in the Activity mock's answer (`willAnswer(invocation -> { heldAt.set(now()); return null; })` in `ExchangeWorkflowImplTest`). A duration of exactly 87600 h in a failure means this race.

### ledger-service answers a refused reference only once

#121, 2026-12-08. `PostingCommandHandler` publishes no result for a request whose reference it already refused or posted with the same fingerprint, and a refusal (`UNBALANCED`, `AMOUNT_EXCEEDS_ASSET_DECIMALS`) depends only on the entries. A retry of a refused Posting under the same reference waits forever, and under a new one fails again unless the code that builds the entries changed. Before proposing any "retry a Posting" step, read how the retry gets its answer. The settled rule (ADR-0024, #40 for an Exchange, #121 for an unassigned deposit): a retry after a refusal rebuilds the Posting and sends it under the next numbered reference, and `awaitedReference()` must name that number so a late result for the earlier reference is ignored.

### Read the gate file, not the background command's exit code

#151, 2026-12-08. The gate command ends with `cat` of the gate file, so its background task reports exit 0 even when `make check` failed. Read `<sha> <code>` from the file before commenting that the gate passed; one run said "passes" on a failed gate and had to be corrected on the pull request.

### custody-service's address validation test can fail only in the full run

#151, 2026-12-08. `InternalAddressControllerIntegrationTest.shouldAnswerAVendorRefusalWithoutItsDetail` answered 503 instead of 500 once in a full `make check`, and passed alone and on the next run, on a branch that did not touch address validation. Treat it as flaky the first time: rerun the class alone, then the gate once.

### A new `Test` task in exchange-service runs in `check` and feeds the coverage gate unless excluded

#132, 2026-12-10. `jacocoTestCoverageVerification` depends on `tasks.withType(Test)` and reads every `build/jacoco/*.exec`, so a tool registered as a `Test` task (`recordWorkflowHistories`) would run in `make check`, and a leftover run would lift the gate's coverage. Exclude the task from that `dependsOn` and set `jacoco.enabled = false` on it, as `exchange-service/exchange-service/build.gradle` does. Give it the unit-test timeout too, since only `tasks.named('test')` sets it.

### A Workflow change shows up in the replay test only where a history has recorded that step

#132, 2026-12-10. `ExchangeWorkflowReplayTest` checks the commands the code issues against the events a history holds. A command added after the last event of a running history passes, and so does one on a path no history takes. When a change touches a step, run the test with a deliberate break at that step and see a history fail. If none fails, add a recorder scenario: delete the file to record it again, because the recorder refuses to overwrite one (ADR-0030). A deliberate break that changes an Activity's signature does not compile, because the Workflow tests stub that Activity. Break the shape of its result type instead.

#202, 2026-12-12. One history per new branch is not enough: the code review asked for a history of every loop path the change adds (#202's retry that restarts the screening, and a refusal followed by an operator's address), as #201 had recorded for the refund. List the change's loop exits and re-entries in the proposal and plan a recorder scenario for each.

### A deliberate violation proves a "no further record" wait only when it fails at the read after the wait

#145, 2026-12-10. A violation that duplicates every record, or copies records onto other topics, fails most business tests at an earlier `await` or in a value matcher (a copied record with null fields throws in `postingOf`), which proves nothing about the wait. Classify each failure by the line it failed at against the line of `settledExchange.await` (the JUnit XML under `build/test-results/businessTest/` holds the stack), then narrow the violation for the rest: a same-topic duplicate, one record type, or an Activity that writes a record 2.5 s later for an `isEmpty` read. Post each run's results on the issue as they come in; a paused session's local notes do not survive.

### An order that waits on a Stage must be tied to the Stage entry it answers

#40, 2026-12-10. Some Stops repeat (`VENUE_ORDER_FAILED` once per Venue Order). An operator's order matched by Stage alone therefore lapses when a late result moves the Exchange on, then counts as open again at the next identical Stop. It blocks the operator's real order with 409 and can be carried out with nobody asking. `Exchange.openRecovery()` counts an order as open only when it was given after the current Stage was entered. A domain test should walk lapse, move on, and the same Stop again.

### An exchange-service business test stubs the checks before it creates the Exchange

#40, 2026-12-10. `ExchangeBusinessTestHelper.createdWithRunningWorkflow()` calls the quote and validation stubs at creation. When `givenEveryCheckPasses()` runs only afterwards, `POST /v1/guest/exchanges` answers 500 `CSW-EXC-0500` and no other cause is shown. Put the check and Venue stubs in `@BeforeEach`, as `RecoveryBusinessTest` does.

### Edits made by a script skip the format hook: run `make fmt` before the turn ends

#121, 2026-12-11. The hook formats only files changed through the Edit and Write tools, so test files changed with `python3` or `perl -pi` kept new static imports out of order, and the stop hook's `make fast` failed on `spotlessJavaCheck`. Run `make fmt` after a scripted edit, once no other Gradle build is running.

### A business test that acts right after a Posting result waits for the Workflow's next effect first

#135, 2026-12-11. After `helper.publishPosted(...)` the Workflow is still applying the result, so a Guest call at once can hit the same Exchange row and answer 409 `CSW-EXC-0022` (a concurrent change). Wait for the Workflow's next visible effect (here the address release on `CustodyTopics.DEPOSIT_ADDRESS_RELEASES`) before the next call.

### A check against configuration two services share must use the value fixed when the thing was first seen

#176, 2026-12-11. custody-service's first return check compared a deposit's confirmations with `DEPOSIT_CONFIRMATIONS_*` as configured now, while exchange-service fixes the count when it first sees the deposit. Raising the variable would have made custody-service refuse, for good, a return exchange-service rightly asked for: BitGo's webhooks report only up to the counts registered. When a guard in one service re-checks a value another service decided, keep the value in force at first sight on the record (nullable for older rows, which fall back to the configured value).

### Temporal names an Activity type after its method, so two Activity interfaces on one worker cannot share a method name

#39, 2026-12-11. `ExtraDepositActivities.applyPosting` and the Exchange Workflow's `PostingActivities.applyPosting` registered the same type name, and the worker failed at startup with `TypeAlreadyRegisteredException`. Unit tests with one Workflow per environment never see it; only an integration test that loads `TemporalConfiguration` does. Give a new Activity interface `@ActivityInterface(namePrefix = "...")` before recording any history, since the prefix is part of every recorded `ActivityTaskScheduled`.

### A Workflow follower that runs an Activity per queued report must keep the report queued until the Activity answers

#39, 2026-12-11. `Workflow.await(reports::isEmpty)` in `ExchangeWorkflowImpl` lets the cooldown decide once the queue is empty, so a follower that removes a report and then blocks on an Activity leaves a gap where the decision misses the answer. Peek, run the Activity, then remove. The time-skipping environment does not fire the cooldown timer while an Activity runs, so no unit test reproduces the race: the review finds it, or nobody does.

### A history recorder must signal after the Workflow reaches the step it answers

#39, 2026-12-11. A recorder that sends a Posting or transfer result before the Workflow asked for it records a history whose signal lands in an earlier Workflow task, and the replay test then passes for the wrong order. In `ExtraDepositWorkflowHistoryRecorder` each signal waits until the stubbed `next` has been called the expected number of times (`awaitNext(times)`).

### Refuse everything you can before calling another service that records the request

#169, 2026-12-11. An operator route that records a decision in compliance-service and then applies it here must run every local refusal first (the key's use by any order or review action on the Exchange, the record's state), or a request refused here leaves a decision recorded there that was never applied. Keep the handler's re-check inside the transaction too, but answer what it finds there as a `ConcurrentChangeException` (409 `CSW-EXC-0022`, retryable), since the other service has already recorded it.

### A new nullable field on a `-api` request breaks every strict WireMock body stub

#169, 2026-12-11. The `-client` serialises a null record component as `"field": null`, and the `-api` modules have no Jackson to leave it out, so a stub matched with `equalToJson` on the old body answers 404 once the field is added. Add the field with `null` to each such stub (`ComplianceServiceClientTest`, the exchange-service `ComplianceReviewStubs`) in the same commit as the field.

### A new exchange-service route must be pinned in `RouteAdmissionIntegrationTest`

#169, 2026-12-11. `RouteAdmissionIntegrationTest.shouldMapOnlyThePinnedGuestAndOpsRoutes` lists every mapped route exactly, so a new controller route fails the gate's `integrationTest` and nothing earlier. Add the route to its list, and run that class with `--tests` alongside the new controller's integration test.

### A wait on the Deposit Address cooldown's end must handle a cooldown held by an extra deposit

#170, 2026-12-11. When the cooldown ends while an extra deposit keeps the address, `releaseAddress` holds the address for that deposit (`DepositAddressCooldown.heldBy`), and a later `cooldownRestartedBy` moves `endsAt` but keeps `heldBy`. The first version of `Exchange.wakeUpOf` set a release timer only for a cooldown that was not held, so after the move to the holding wallet the address was never released. The first fix then set a timer even when another deposit kept the address. `releaseAddressAfterCooldown` changes nothing in that case, and with `endsAt` already past the Workflow woke again at once, in a loop. Wait for the cooldown's end only when no deposit keeps the address and the cooldown is not held, or is held by this deposit. A business test that asserts every outcome its scenario names (here, the release published once) is what found the first bug.

### Record a new Workflow history with `--tests`, or every existing scenario fails

#167, 2026-12-11. `ExchangeWorkflowHistoryRecorder.write` opens its file with `CREATE_NEW`, so a plain `./gradlew :exchange-service:exchange-service:recordWorkflowHistories` fails every scenario whose history is already committed. Name the new scenarios: `recordWorkflowHistories --tests '*ExchangeWorkflowHistoryRecorder.shouldRecord<Scenario>'`. Then run `ExchangeWorkflowReplayTest`, and prove the new history covers the step by adding a deliberate break there (an extra Activity call) and seeing that history fail.

### A retry that restarts a step without a Stage change leaves the stop open to a second order

#167, 2026-12-11. A `RETRY` of a sweep or refund that was never requested is carried out with no Stage change, so while the restarted step runs, the Stage still offers orders. A second order is then recorded and audited, and goes stale unseen once the step moves on. `Exchange.restartRunning()` closes the offers. A restart that fails again re-enters its Stage (`restartFailed`, a self-transition), so the next order is offered and a redelivered `recoveryOrdered` signal answers `NONE`. Any new "retry with no Stage change" needs the same pair.

### A business test that reaches a refund stubs custody-service's network fee first

#167, 2026-12-11. `RecoveryBusinessTest` stubs no network fee, so the fee read answers 404, which is a refusal, not retried. The refund then stops in `REFUND_FAILED`, the only sign is an ERROR line in the test output, and the test fails on a transfer that never comes. Call `custodyService.stubNetworkFee(...)` in the test's given, as `HoldingWalletBusinessTest` does.

### Stage with `git add -u` or named paths, never `git add -A`

#180, 2026-12-12. The checkout holds untracked local files that are not the repo's, such as `.claude/hooks/jev-gate.py` and its `__pycache__`, and `.gitignore` does not cover them. `git add -A` committed and pushed them with a feature commit. Stage tracked changes with `git add -u` and new files by path, and read `git status --porcelain` before each commit.

### `ExtraDepositBusinessTest`'s restarted-cooldown test is timing-flaky

#181, 2026-12-12. `shouldScreenRefundLessTheFeeAndReleaseAfterTheRestartedCooldownADepositToAnExpiredExchange` waits out a 15-second cooldown and fails now and then with a release on `custody.deposit-address-releases.v1` before the old end, when the class runs slowly. It failed in two of five runs of the class on #180 and #181, and again in #179's, #183's and #187's runs, every time on branches that did not touch the cooldown, and passed on the rerun. Treat a failure there as flaky the first time: rerun the class alone, then the gate once.

### MySQL's default collation ignores case, so a key that Java compares exactly must compare the same way

#186, 2026-12-12. A column with no `COLLATE` uses `utf8mb4_0900_ai_ci`, so a unique key on an Idempotency-Key or an origin treats `abc` and `ABC` as one value, while `String.equals` in the domain treats them as two. An order under `ABC` after `abc` passes the replay check and then hits the unique key on insert, and the answer is a 500. Either match keys in Java with `equalsIgnoreCase`, as `exchange_operator_action`'s key is matched, or give the column `ascii_bin`/`utf8mb4_bin` (V15, and `origin` in V27, which may embed a case-sensitive Deposit Address).

### A new Ledger account changes every test that counts accounts times Assets

#186, 2026-12-12. ledger-service's balance report lists every `Account` in every `Asset`, so tests pin the product: `PostingQueryHandlerTest`, `BalanceBusinessTest` and `InternalBalanceControllerIntegrationTest` use `hasSize(4 × accounts)`, and the last also names the last account. Before running `make fast`, grep for `hasSize(` next to `findBalances` or `Account.values()` in ledger-service and update each one.

### An order checked against a record's status must also check what its Workflow has not applied yet

#179, 2026-12-12. A deposit report raises an extra deposit's `confirmations` at once, but the record stays `CONFIRMING` until its Workflow's next `next` Activity runs, so a close admitted on "status is `CONFIRMING`" was accepted for a confirmed deposit and then carried out later against a posted, refund-due record; the code review found it. When an operator order is admitted by status, also refuse on the fields that will move the status at the Workflow's next step (`isConfirmed()`), and decide what a pending order does if that step runs first (#179 lets it lapse in `dueSteps`).

### exchange-service integration tests run on the real clock, the fixtures on fixed dates in December 2026

#179, 2026-12-12. `CooldownFixtures.finishedCoolingExchange()` ends its cooldown at a fixed `SOME_COOLDOWN_END` (2026-12-17), so a controller integration test that needs "the cooldown has ended" passes or fails with the calendar. Use `uniqueCooledExchange()`, whose cooldown started a year before its sweep, for an ended cooldown, and test "not yet ended" in the handler or domain tests with a fixed clock.

### A reference sent to compliance-service must change with every field it screens, not only with the caller's key

#183, 2026-12-12. compliance-service answers a screening reference on record for another address with 422 `CSW-CMP-0008`, which exchange-service turns into a sanitised 500, and a refused request records nothing on the Exchange, so the caller may retry its key with another address. A reference built from the idempotency key alone failed that retry; both reviewers found it. Hash the key together with the address (`ScreeningReferences.refundAddress`), so a replay repeats its reference and any other payload gets a new one.

### A nullable field added to a compliance-service request reaches WireMock as an explicit `null`

#187, 2026-12-12. The Feign client and Spring MVC write a record's null components as `"field": null`, so an `equalToJson` body in `ComplianceServiceClientTest` or a `Map` of an expected answer stops matching when a nullable component is added. A request without an Exchange also matched `stubScreeningForAnyExchange`, which now requires a UUID in `$.exchangeId`. Add the null fields to expected bodies, and give a second kind of subject its own stub (`stubScreeningForAnyUnassignedDeposit`).

### A new Kafka consumer needs its back-off override in the integration-test profile, and no test may signal a Workflow that never starts

#201, 2026-12-12. `exchange-service/src/integration-test/resources/application-test.yml` shortens the back-off of each consumer binding (500 ms, ×2, 4 s); a new binding without that entry keeps the production back-off (1 s, ×3, 30 s), so a "retries spent, then dead-lettered" test overruns its 20 s wait. The bindings read one record at a time (`max.poll.records: 1`), so a test whose record signals an Exchange with no Workflow retries through every attempt and holds the partition for the tests after it: prove the relay with the retries-spent test (`times(5)` on the signal) instead.

### In `ExchangeWorkflowImplTest`, a refund or a Venue return plays a screening proceed by default

#201, 2026-12-12. `screenEveryRefundAddressClear()` stubs `RefundScreeningActivities` so the screening Activity signals a proceed and the decision Activity calls `refunds.requestRefund`, so a refund test can keep stubbing `refunds.requestRefund`. Since #202 it stubs `requestVenueReturnScreening` the same way over `returns.requestVenueReturn`, so a return test can keep stubbing that. To stub the screening yourself, use `willReturn(...).given(refundScreening)...`: `given(refundScreening.requestRefundScreening(...))` runs the default answer, which signals a Workflow that is not started yet. Business tests play the proceed with `helper.publishRefundAddressCleared(created)`; a decision may be published before the screening is requested, since the Workflow keeps the signal until it waits on that reference. Such a test then proves nothing about the order of screening and send: to show it, await the screening request and read the send topic empty before publishing the decision.

### An extra deposit's step name may have at most 10 characters

#203, 2026-12-12. `ExtraDepositTest.shouldFitTheLongestReferenceIn64Characters` builds `{exchangeId}:X{10 hex}:{STEP}:9999` for every `ExtraDeposit.Step` and holds it to custody-service's 64 characters, which leaves 10 characters for the step name. #203's `REFUND_SCREENING` made 70 and was renamed `ADDRESS` after the proposal had been committed. Check a new step's name against that length before writing it into the specs.

### A handler test that pins the events published must count the `null`s too

#203, 2026-12-12. `ExchangeCommandHandler.save` publishes `change.event()` for every change, so a change with no event publishes `null`, and `should().publish(event)` per change fails with `TooManyActualInvocations`. Replace `any(...)` matchers with each distinct event of the expected `ExchangeStateUpdater` changes, verified `times(Collections.frequency(...))`, then `shouldHaveNoMoreInteractions()`, as `ExchangeCommandHandlerTest.ExtraDepositTests.shouldHavePublishedOnly` does.

### A handler that must also create another aggregate schedules it through the outbox

#188, 2026-12-12. Calling another aggregate's command handler (for example `WriteOffCommandHandler.record`) inside the caller's `@Transactional` writes two aggregates in one transaction, which the Architecture standard forbids and only an ADR may allow (ADR-0026 allows it for an operator action only). Publish an event such as `WriteOffDue` instead: `OutboxEventPublisher` stores an entry in the caller's transaction, and `ExchangeOutboxHandler` calls the other handler in its own transaction, idempotent by a unique origin.

### A new Stage name longer than its column fails only once the Exchange is saved in a container test

#209, 2026-12-12. The Exchange's `stage` and `exchange_stage_history.stage` columns were `VARCHAR(32)`; unit, Workflow and replay tests never touch MySQL, so `VENUE_RETURN_SURPLUS_POSTING_COMPLETED` (38) passed `make fast` and failed in `RecoveryBusinessTest` as an Activity retried forever on "Data too long for column 'stage'". The columns are `VARCHAR(64)` since `V30__209_widen_exchange_stage.sql`; when adding Stages, check their length against the column and reach at least one new Stage in an integration or business test.

### Route a new Workflow path by a new value in a recorded Activity result, not by a new Activity on the old path

#210, 2026-12-13. A new Activity call on a path old histories already took breaks their replay, while a new enum value in an existing Activity's result (here `RecoveryKind.SELL_BACK` from `RecoveryActivities.carryOut`) cannot appear in any recorded history, so old histories replay unchanged without a `getVersion` branch. Handle the new value at every place the old value ends a loop (`convert()` checked `RETURN` both at the cap wait and at the end of `untilApplied`; `requireNonNull(end.value())` throws on an unhandled kind). Prove it by forcing the new branch for the old value once and seeing exactly the old histories fail in `ExchangeWorkflowReplayTest`, then revert.

### Take website screenshots before the review: jsdom passes CSS that a browser renders wrong

#216, 2026-12-13. The unit tests resolve no CSS, so a `:root` token that read `var(--font-inter)` (which next/font sets on `<body>`, not `:root`) left every page in Times, and a borderless `fieldset` put its legend across the card's edge, with every test green; both reviewers found them. Build with `NEXT_PUBLIC_EXCHANGE_API_URL` pointing at a small stub of `/v1/guest/**` that sends `Access-Control-Allow-Origin: *`, run `next start`, and look at the pages before step 4.

### Headless Chrome will not lay out below 500px: emulate the width over DevTools

#216, 2026-12-13. `--window-size=360,…` screenshots a 360px crop of a wider layout, and `--force-dark-mode` does not set `prefers-color-scheme`. Start Chrome with `--remote-debugging-port`, then over its WebSocket send `Emulation.setDeviceMetricsOverride` (width, `mobile: true`), `Emulation.setEmulatedMedia` with `prefers-color-scheme`, and `Page.captureScreenshot`; compare `scrollWidth` with `clientWidth` to catch sideways scroll. To build `origin/main` in a worktree, copy `website/node_modules` with `cp -c -R`: Turbopack refuses a symlink to it outside the worktree.
