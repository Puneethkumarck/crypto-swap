# Tasks

## 1. The adapter's failure type

- [x] 1.1 Change `VenueServiceTermsAdapterIntegrationTest` first: the 5xx and no-answer cases assert `VenueServiceServerException`, `RetryableException` and not `InternalException`; see it fail
- [x] 1.2 Make `VenueServiceServerException` extend `RuntimeException` (keep `RetryableException`), fix the comments in `VenueServiceTermsAdapter` and `VenueTermsProvider`, and verify the adapter integration test passes

## 2. 503 on the guest routes

- [x] 2.1 Add a `VenueServiceFailureProvider` test fixture (500, 502 and a 503 without venue-service's code, each carrying venue-service text); in `GuestControllerIntegrationTest` replace the 500 test with parameterised tests on the Estimate and limits routes, and reset-connection tests on both, expecting 503 `CSW-EXC-0012` and "Service Unavailable", and add `LoggingTests` cases for the cause at ERROR; see them fail
- [x] 2.2 Map `VenueServiceServerException` to 503 `CSW-EXC-0012` in `GlobalExceptionHandler`'s unavailable handler, logging the code and the reason at ERROR with the exception; update the handler comments; verify `GuestControllerIntegrationTest` passes, including the unchanged not-a-quote 500 and 4xx 500 tests
- [x] 2.3 Verify `OpenApiDriftIntegrationTest` passes with `exchange-service/openapi/guest-api.json` unchanged (503 listed on the limits and Estimate routes)

## 3. Through the client

- [x] 3.1 Change `GuestEstimateBusinessTest.shouldAnswerASlowVenueServiceBeforeTheClientTimesOut` to expect the client's `VenueUnavailableException` with 503 `CSW-EXC-0012` and "Service Unavailable", add the same test for the limits route, and verify the business tests pass

## 4. Integration

- [x] 4.1 Run `make check` and verify it exits 0
