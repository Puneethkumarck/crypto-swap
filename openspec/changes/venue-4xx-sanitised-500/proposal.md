## Why

ADR-0019 now treats another crypto-swap service like a vendor: the Guest's input is checked before exchange-service calls venue-service, so a 4xx from venue-service is our bug, never the Guest's. #8 answered it with 400 `CSW-EXC-0014`, following the Architecture standard's table, which tells a Guest their request was wrong when it was not (#75).

## What Changes

- A 4xx from venue-service on the limits or Estimate route answers a sanitised 500 (`CSW-EXC-0500`, the reason phrase as its message), not 400. The body names no service and carries none of venue-service's text.
- exchange-service logs venue-service's answer (status, error code and message) at ERROR.
- `CSW-EXC-0014` is retired: no answer carries it, and the number is never reused.
- The committed OpenAPI document keeps 400 on the guest routes only for the Guest's own mistakes; no 400 answer remains for a refused call. The generated document does not change, as springdoc lists one 400 per route.
- An unavailable Venue (venue-service's 503 with its Venue-unavailable code) still answers 503 `CSW-EXC-0012`.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `guest-estimate`: a venue-service 4xx answers a sanitised 500 logged at ERROR, not 400 with the quote-refused code; the business tests prove it for a 400 and a 422 on both guest routes.

## Impact

- `exchange-service/exchange-service`: `VenueServiceClientException`, `GlobalExceptionHandler`, `ErrorCodes`, `VenueServiceTermsAdapter` comments; the controller, adapter and business tests.
- No change to `exchange-service-api`, `exchange-service-client`, venue-service or the website. No funds move.
