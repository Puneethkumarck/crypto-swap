# Proposal

## Why

ADR-0019 treats another crypto-swap service as a vendor: when exchange-service cannot reach venue-service, venue-service times out or answers 5xx, a Guest should get exchange-service's retryable 503, as for an unavailable Venue. Today exchange-service answers a sanitised 500 for these cases, so a Guest (and `exchange-service-client`) cannot tell "try again later" from "a bug" (#80, decided 2026-12-02).

## What Changes

- The limits and Estimate routes answer **503 `CSW-EXC-0012`** (the Venue-unavailable code), with the reason phrase only, when venue-service cannot be reached, does not answer within `venue-service-client`'s timeouts, or answers 5xx. `exchange-service-client` already turns that answer into its retryable `VenueUnavailableException`.
- The failure's cause (venue-service's status, or that it gave no answer) is logged at ERROR; the body names no service and carries no venue-service text.
- A 4xx from venue-service still answers a sanitised 500, logged at ERROR, and an answer from venue-service that is not a usable quote still answers a sanitised 500.
- The exception for an unreachable or failing venue-service is no longer an `InternalException`.
- The committed OpenAPI document already lists 503 on every guest route; it stays unchanged, proved by `OpenApiDriftIntegrationTest`.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `guest-estimate`: "An unavailable Venue is reported as such" answers 503 for an unreachable, slow or 5xx venue-service, on both routes; "Business tests drive the public API through the client" expects the client's Venue-unavailable exception for a slow venue-service.

## Impact

- exchange-service: `VenueServiceServerException`, `VenueServiceTermsAdapter`, `GlobalExceptionHandler`, and their integration and business tests (`VenueServiceTermsAdapterIntegrationTest`, `GuestControllerIntegrationTest`, `GuestEstimateBusinessTest`).
- No change to `exchange-service-api`, `exchange-service-client`, venue-service or the website: the 503 and its code already exist in the contract.
