# Design

## Context

`VenueServiceTermsAdapter` asks venue-service for a quote through `venue-service-client` and translates its failures:

- `com.cryptoswap.venue.client.VenueUnavailableException` (venue-service's 503 with `CSW-VEN-0003`) becomes the domain `VenueUnavailableException`, which `GlobalExceptionHandler` answers 503 `CSW-EXC-0012`.
- A `VenueServiceException` with status `<= 0` (timeout, refused or reset connection) or `>= 500` (any 5xx, including a 503 without venue-service's Venue-unavailable code) becomes `VenueServiceServerException extends InternalException implements RetryableException`, answered as a sanitised 500.
- A 4xx becomes `VenueServiceClientException` (sanitised 500, ERROR log); a 200 or 3xx that is not a quote becomes `VenueServiceResponseException` (sanitised 500).

The Architecture standard's error table names `{OtherService}ServerException extends InternalException implements RetryableException` mapped to a sanitised 500; ADR-0019 departs from it ("the exception for an unavailable vendor is not an `InternalException`"), and the standard's crypto-swap departures list already points there. The OpenAPI document already lists 503 on every guest route, as the `VenueUnavailableException` handler carries `@ResponseStatus(SERVICE_UNAVAILABLE)`.

## Goals / Non-Goals

**Goals:**
- An unreachable, slow or 5xx venue-service answers 503 `CSW-EXC-0012` on the limits and Estimate routes, with the cause on the ERROR line.

**Non-Goals:**
- A 200 whose body is not a usable quote stays a sanitised 500. ADR-0019's unavailable bullet also names "an answer we cannot use", but the issue and its decision comment name exactly three causes (unreachable, timeout, 5xx); widening it is left to a later issue.
- No change to `exchange-service-client`: it already turns 503 `CSW-EXC-0012` into its retryable `VenueUnavailableException`.
- Calls to custody-service or compliance-service: ADR-0024 keeps synchronous calls at Exchange creation (the Deposit Address assignment and the Recipient Address check), but exchange-service makes none yet; its only service client is `venue-service-client`. The spec states the rule for any synchronous callee ("Another crypto-swap service is answered as a vendor") so the creation work inherits it; no abstraction is built for calls that do not exist.

## Decisions

**Keep the name `VenueServiceServerException`, drop `InternalException`.** It becomes `extends RuntimeException implements RetryableException`. The name stays the standard's `{OtherService}ServerException`, so the only departure is the one ADR-0019 states. Alternatives: folding it into the domain `VenueUnavailableException` (loses the distinction between "the Venue is down" and "venue-service is down" in logs and adapter tests); a new `VenueServiceUnavailableException` (a rename with no gain).

**One handler for both unavailable exceptions.** `GlobalExceptionHandler`'s 503 handler takes `VenueUnavailableException` and `VenueServiceServerException`, answers `CSW-EXC-0012` with the reason phrase, and logs at ERROR with `reason=<exception message>` and the exception (so the cause chain is in the log). Its log text changes from "No Estimate, ..." to wording that fits both routes. Alternative: a second handler with its own log line; rejected as duplicate code for the same answer.

**Adapter unchanged in shape.** `translate` keeps `status <= 0 || status >= 500` → `VenueServiceServerException.of(status, cause)`; only the comments change. `venue-service-client` reports status 0 only for no answer (a 2xx it cannot decode keeps its status and is `notAQuote`), so the branch does not catch unusable answers.

**A body that breaks off is no answer, in `venue-service-client`.** Feign gives a body read that fails for an I/O error (a reset, a broken chunk, or the read timeout after the status line) the status of the headers that came, so a 200 that stalls or breaks off reached the adapter as status 200 and answered `notAQuote`'s 500. `DefaultVenueServiceClient` now reports any `FeignException` with an `IOException` in its cause chain as unreachable (status 0). Jackson 3 reports a body that is not JSON with its own unchecked exceptions, so a 200 of broken JSON keeps its status; a client test pins that. Alternative: classify in the adapter; rejected because only the client sees Feign's exception, and the funding-address call has the same gap.

**Tests.** The adapter integration test asserts the 5xx and no-answer cases are `VenueServiceServerException`, `RetryableException` and not `InternalException`. The controller integration test covers 500, 502, a 503 without venue-service's code, a reset connection and a body that breaks off after the headers on both routes through an `ArgumentsProvider` fixture, with a body that carries venue-service text the answer must not repeat, and a log test for the cause. A timeout needs `venue-service-client`'s shipped 13 s read timeout to pass, which the integration profile does not shorten (a shorter one would need its own context and containers), so the timeout is proved in the business suite on both routes. `OpenApiDriftIntegrationTest` proves the document is unchanged.

## Risks / Trade-offs

- [A 503 from a broken venue-service deployment is now retryable for the Guest, so a persistent bug looks like a transient outage] → the ERROR log line carries the cause, and ADR-0019 chose this.
- [Two 14 s business tests] → the business suite runs in parallel with the other tasks; shortening the timeouts would hide the timeout budget the tests pin (learning, #11).
