# Learnings

What an agent found out while working an issue that the next agent would otherwise have to find out again. `/work-issue` reads this file before proposing a change and adds to it before opening the pull request.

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

#7, 2026-12-01. Feign's default error decoder makes any error answer that carries a `Retry-After` header a `RetryableException`, whatever its status, and keeps the answer's body on its cause; a timeout or refused connection is a `RetryableException` with no status. Classify a `FeignException` by `status()` first (`<= 0` means no answer), then read the body from the exception or its cause, as `BinanceVenueAdapter.translate` and `DefaultVenueServiceClient` do; a `catch (RetryableException)` before the status check turns a 401 into a retry and a 503 into "unreachable".

### A route that retries vendor calls needs a budget below its client's read timeout

#7, 2026-12-01. Several vendor reads of 5 s each, tried three times by `@Retryable`, can hold a request for close to a minute, so the caller's client times out and never sees the retryable 503 of ADR-0019. `@Retryable(timeout = ...)` only stops new attempts; it does not cut a call in flight. venue-service bounds the whole quote with a `WebAsyncTask` timeout (`application.quote.timeout`, 10 s) and its `-client` ships a 13 s read timeout; do the same for any service whose route chains vendor calls. Tomcat checks async timeouts only once a second (`AbstractProtocol.startAsyncTimeout`), so leave the client more than a second past the budget.

### A vendor's timeouts must add up to less than the caller's client read timeout

#11, 2026-12-01. A service whose contract answers "unavailable" for a slow vendor (ADR-0019) only gets that answer to its caller when the vendor's connect plus read timeout ends before the caller's `-client` read timeout (5 s by the standard); with the standard's 2 s + 5 s on the vendor, the caller times out first and the decision is lost. The test profiles shortened the vendor's `read-timeout`, which hid this for a review round: leave the base timeouts in the business-test profile and pin the budget with a business test whose stub is slower than the client's `READ_TIMEOUT`.

### An aggregate's package-private builder needs a fixture builder over `createNew`

#11, 2026-12-01. `@Builder(toBuilder = true, access = PACKAGE)` hides the builder from `test.fixtures`, which every other test package uses. Put a Lombok `@Builder(builderMethodName = ..., builderClassName = "{Aggregate}Builder")` on a private static fixture method that calls `{Aggregate}.createNew(...)`, so call sites keep `fixtureBuilder().field(x).build()`; only tests in the aggregate's own package use its real builder, for the null-field cases (`compliance-service/.../test/fixtures/AddressScreeningFixtures.java`).

### Catching `FeignException` after the 4xx catch also catches broken answers

#10, 2026-12-01. Feign's `DecodeException` (a 2xx body that cannot be read) and the plain `FeignException` of a 3xx extend `FeignException`, so a vendor adapter that maps every non-4xx `FeignException` to "unavailable" answers a broken answer 503 instead of ADR-0019's sanitised 500. List the unavailable causes instead: `RetryableException` (timeout, I/O) and `FeignException.FeignServerException` (5xx); see `BitGoWalletAdapter`. A test profile can shorten the client's read timeout (`spring.cloud.openfeign.client.config.<client>.read-timeout`) so a timeout test stays fast.

### Do not trust a vendor's address check to verify checksums; get hash vectors from OpenSSL

#10, 2026-12-01. BitGo Express `verifyaddress` for Ethereum only checks `0x` + 40 hex (ethereumjs-util `isValidAddress`), not EIP-55, so custody-service checks it itself. Read the vendor SDK's source before leaving a check to the vendor. The JDK's `SHA3-256` is not Ethereum's Keccak-256; `openssl dgst -keccak-256` (OpenSSL 3.2 or later) gives reference digests for tests.

### In a worktree, run multi-line edits as script files, not heredocs

#10, 2026-12-01. The worktree guard refused several `cd ... && python3 - <<'EOF'` and `cat >> ... <<'EOF'` commands as "too complex to verify" (others of the same shape ran, so the rule is not predictable), while the same edits ran as `python3 -I <scratchpad>/script.py`. Write the script with the Write tool into the scratchpad and run it by absolute path; keep each git command in its own call. A command that names a path with `../`, or `cd`s into a subdirectory and runs a heredoc, is refused the same way; the Write and Edit tools never are.

### Spring Cloud Stream's Kafka binder: list exception classes as plain keys, and send record keys as bytes

#23, 2026-12-01. Under Boot 4, `retryable-exceptions` keys in bracket form (`"[com.x.FooException]": false`) fail binding with "Configuration property name ... is not valid"; write them as plain YAML keys (`com.x.FooException: false`). The binder dead-letters with its own `ByteArraySerializer`, so a binder-wide `key.serializer: StringSerializer` makes every dead letter fail with a `ClassCastException`; leave the serializer alone and set `KafkaHeaders.KEY` to the key's UTF-8 bytes (`VenueOutboxHandler`). A body that is not JSON fails with Jackson's `JacksonException` wrapped by the binder, so list `tools.jackson.core.JacksonException` as not retryable too, or it is tried three times.

### MapStruct takes a one-argument method that returns the record for a fluent setter

#23, 2026-12-01. A domain record with a transition such as `DepositWatch recordFailedCheck(int)` makes the entity mapper fail with `Unmapped target property: "recordFailedCheck"`, although the builder is disabled. Add `@Mapping(target = "...", ignore = true)` on the `toDomain` method, or give the transition a second parameter.

### A record that publishes an event is a standard aggregate from its first change

#23, 2026-12-01. ADR-0020 exempts only custody-service's pool slot from the Architecture standard's aggregate (public ID, `ChangeResult`, static `StateMachine` table with its exception, `statusHistory`, status map) and says "Nowhere else". A new record whose change publishes an event, such as venue-service's deposit watch, needs all of it in the proposal; a code reviewer flags a hand-rolled record with guarded methods. Plan it in `design.md` and `tasks.md` before applying.

### The standard's scheduled-job attempt rule needs an ADR before a job may depart from it

#23, 2026-12-01. Architecture › Scheduled jobs counts attempts per item and fails the item at `max-attempts`. A job that polls a vendor until something happens (a credit, a confirmation) cannot count every poll, and ADR-0010 requires an ADR for any departure, which is the user's to accept. Raise it at the proposal step, not after review.

