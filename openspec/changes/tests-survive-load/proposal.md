## Why

#146: tests fail on a loaded machine for reasons that are not in the code. A WireMock vendor stub that answers normally can take longer than a test profile's 1 s vendor `read-timeout` (venue-service's `VenueOrderBusinessTest` on `main`, 2026-12-08; custody-service before it, in `learnings.md`). `venue-service-client`'s 2 s read timeout ran out in `VenueServiceClientTest` (#143). Kafka containers did not reach their start-up log line within Testcontainers' 60 s default in 8 container suites. Each such failure costs a rerun of the 25-minute gate.

## What Changes

- Every test profile that shortens a vendor `read-timeout` to 1 s gets 3 s: Binance in venue-service's `integration-test` and `business-test` profiles, BitGo in custody-service's `integration-test` profile. compliance-service's `integration-test` profile drops its 1 s Didit override and reads with its base 3 s.
- venue-service's test profiles keep the relation they state: the `venue-order` and `withdrawal` claims grow from 7 s to 11 s, so a claim still outlasts two Binance calls of 2 s connect and 3 s read; the bindings' waits (16 s) still outlast the claim. custody-service's 3 s claim is kept: its profile states only that the binding's retries (7.5 s) outlast it.
- Tests that prove a timeout with a stub slowed on purpose get a delay above the new timeout (4 s), and tests that measure a claim use the new claim.
- `VenueServiceClientTest` reads with a 4 s timeout; its slow stub (5 s) still exceeds it.
- Every service's `TestcontainersConfiguration` gives its Kafka and MySQL containers, and exchange-service its Temporal dev server, a start-up timeout of 3 minutes, named for the loaded machine it covers.
- No production configuration or code changes.

## Capabilities

### New Capabilities
<!-- none -->

### Modified Capabilities
- `build-harness`: a new requirement, "Tests survive a loaded machine".

## Impact

- Test resources and test sources of venue-service, venue-service-client, custody-service and compliance-service; the `TestcontainersConfiguration` test fixture of all five services.
- The tests that wait out a venue-service claim take about 4 s longer each.
