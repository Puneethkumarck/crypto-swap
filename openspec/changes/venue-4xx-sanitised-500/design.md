## Context

`VenueServiceTermsAdapter` turns venue-service-client's `VenueServiceException` with a 4xx status into `VenueServiceClientException`, which `GlobalExceptionHandler.handleQuoteRefused` answers with 400 `CSW-EXC-0014` and logs at INFO. ADR-0019 (amended by #78) says a 4xx from another crypto-swap service is a sanitised 500 logged at ERROR. Every other failure of venue-service is already an `InternalException` subclass (`VenueServiceServerException`, `VenueServiceResponseException`) answered by `handleInternal`.

## Goals / Non-Goals

**Goals:**
- A venue-service 4xx answers the same sanitised 500 as every other `InternalException`, with venue-service's status, error code and message in the ERROR log.
- `CSW-EXC-0014` retired, never reused.

**Non-Goals:**
- venue-service that cannot be reached, answers 5xx or times out keeps its sanitised 500. ADR-0019's amended bullet says "an unavailable service answers 503", but the issue scopes the change to 4xx and says an unavailable venue-service "still answers 503 `CSW-EXC-0012`", which today means venue-service's own Venue-unavailable 503. Changing the no-answer and 5xx paths would also change the slow-venue business test and the client timeout scenarios. The mismatch is raised on the issue and in the pull request for a human to decide.
- No change to `exchange-service-client`: a 500 already raises its exception for other failures.

## Decisions

- **`VenueServiceClientException` extends `InternalException`** and stays outside `RetryableException`. `handleInternal` already answers the sanitised 500 and logs at ERROR with the exception, so no new handler is needed; `handleQuoteRefused` is deleted. Alternative: a dedicated handler that logs and answers 500. It would duplicate `unexpected` for no gain.
- **The exception's message carries venue-service's answer**: `venue-service refused the quote query with <status> <code>: <message>` when venue-service sent an `ApiError`, `... with <status>` otherwise. The ERROR line of `unexpected` logs the exception with its message, so the answer reaches the log without reaching the body (the body is always the reason phrase). venue-service's message is our own service's text, not a vendor's or the Guest's, so it is safe to log.
- **`ErrorCodes.QUOTE_REFUSED` is removed**, with a comment at its place saying 14 is retired by ADR-0019 and never reused, as the file's header requires codes never to be reused.
- **OpenAPI document**: springdoc lists one 400, 500 and 503 per route from the advice's `@ResponseStatus` handlers. Removing the 400 handler for the refused call leaves the 400 from the Guest's own mistakes, so the generated document is unchanged; `OpenApiDriftIntegrationTest` proves it.

## Risks / Trade-offs

- [venue-service's message in our log could someday carry a vendor's text] → venue-service's own contract sanitises its errors (ADR-0019), so its message names no vendor detail.
