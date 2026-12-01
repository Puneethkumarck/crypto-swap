## 1. Tests first

- [ ] 1.1 Business tests: the venue-service stub answers the quote query 400 and 422 (each with its own code and message), on the Estimate and the limits routes; the client raises `ExchangeServiceException` with 500 and `CSW-EXC-0500` "Internal Server Error", not `VenueUnavailableException`
- [ ] 1.2 Controller integration test: a 400 and a 422 from venue-service answer 500 with the internal-error code on both routes, and the ERROR log line carries venue-service's status, code and message (`OutputCaptureExtension`)
- [ ] 1.3 Adapter integration test: a refused query is a `VenueServiceClientException` that is an `InternalException`, not a `RetryableException`, with venue-service's status, code and message in its message

## 2. Implementation

- [ ] 2.1 `VenueServiceClientException` extends `InternalException`, its message built from venue-service's status and `ApiError`
- [ ] 2.2 Delete `GlobalExceptionHandler.handleQuoteRefused`; retire `ErrorCodes.QUOTE_REFUSED` with a never-reused comment; update the comments in `GlobalExceptionHandler`, `VenueServiceTermsAdapter` and the exception
- [ ] 2.3 `OpenApiDriftIntegrationTest` passes with the committed `exchange-service/openapi/guest-api.json` (regenerate if it changed)
- [ ] 2.4 `make check` exits 0
