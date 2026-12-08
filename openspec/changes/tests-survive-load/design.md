## Context

The test profiles shorten vendor timeouts so that a test proving a timeout runs quickly. On a machine running several container suites at once (the gate runs up to 4), a WireMock answer that is not slowed on purpose has taken more than 1 s. Testcontainers waits 60 s for Kafka's "Transitioning from RECOVERY to RUNNING" line, and 120 s for MySQL to accept a connection.

## Decisions

1. **3 s vendor read timeout in tests.** It is three times the old value and well above any answer a stub gives without a delay, while a test that proves a timeout still runs in seconds. The production values (Binance and BitGo: connect 2 s, read 5 s; Didit: connect 1 s, read 3 s) are untouched; compliance-service's test profile drops its Didit override, since its base read timeout is already 3 s.
2. **Slowed stubs answer after 4 s.** One second above the new timeout, as the old 1.5 s and 2 s delays were above 1 s. A stub's delay is exact, so the margin does not depend on load.
3. **Claims follow only the relations a profile states.** venue-service's profiles state that a 7 s claim outlasts two Binance calls of 2 s connect and 1 s read; with a 3 s read, two calls take 10 s, so the claim is 11 s and the stated waits of 0.4, 1.2, 3.6 and 10.8 s (16 s) still outlast it. custody-service's profiles keep a 3 s claim on purpose ("so a test of an abandoned delivery does not wait long") and state only that the retries (7.5 s) outlast it; that holds unchanged. The production budgets are pinned by `VenueOrderRetryBudgetTest`, `WithdrawalRetryBudgetTest` and `TransferRetryBudgetTest` and are not touched.
4. **One start-up timeout per configuration, named for its reason.** Java sources carry no comments, so the reason reads from a constant: `STARTUP_TIMEOUT_ON_A_LOADED_MACHINE = Duration.ofMinutes(3)`. Kafka takes it through `withStartupTimeout(Duration)`, which applies to its log-message wait; MySQL through `withStartupTimeoutSeconds(int)`, its connection wait; exchange-service's Temporal dev server, which waits for a log line like Kafka, through `withStartupTimeout(Duration)`. A container that starts in time is not slowed.
5. **`VenueServiceClientTest` reads with 4 s.** It took 5.5 s under load with 2 s; the test that proves a timeout stubs a 5 s answer, still above 4 s.
6. **The venue-service route budgets stay.** The test profiles' 2 s `quote.timeout` and `funding-address.timeout` bound the routes, not the vendor call; `VenueQuoteBusinessTest`'s capital-config stub answers after 4 s like the other slowed stubs, above the 3 s read timeout; the 2 s quote budget answers first, as it did before, since `withdrawalFee` retries a timed-out read (1 s, 0.2 s, 1 s) past 2 s.

## Risks / Trade-offs

- [A test that proved a timeout now passes without one.] → Each such test's stub delay is raised above the new timeout in the same change, and each is run.
- [Longer tests.] → Only the tests that slow a stub on purpose or wait out a venue-service claim, by a few seconds each; a gate rerun costs 25 minutes.
