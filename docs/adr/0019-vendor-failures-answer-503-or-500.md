# An unavailable vendor answers 503; a vendor that refuses us answers 500

The Architecture standard's error table maps every downstream failure (`InternalException`) to a sanitised 500 and a downstream 4xx to 400. Our services sit in front of vendors (Binance, BitGo, Didit) whose failures mean different things to the caller. A vendor that is down or slow is worth retrying later; the caller cannot fix a vendor that refuses our credentials or configuration, and neither is the caller's request at fault. A sanitised 500 for both would leave a caller unable to tell "try again" from "a bug", except by a code it must know.

## What this means

- **Unavailable**: when a vendor times out, cannot be reached, answers 5xx, limits or bans us (429, 418), or gives an answer we cannot use (an unreadable body, missing fields, a halted market), after the retries the standard allows for reads, the service answers **503** with its own error code, for example `CSW-VEN-0003`. The body names no vendor and carries no vendor text. A caller may retry.
- **Refused by the vendor**: when a vendor answers 4xx to a request built from our own configuration (credentials, wallet IDs, coin names), the service answers a sanitised **500** and logs the vendor's answer at ERROR. It is our fault, not the caller's, so it is never a 400.
- **The caller's own mistake** is still caught before any vendor call and answered with 400 or 422 as the table says.
- **Another crypto-swap service is treated as a vendor**: when exchange-service calls venue-service (or any service calls another), an unavailable service answers 503 as above, and a 4xx from it answers a sanitised **500**, logged at ERROR, not the table's 400. The caller's input was validated before the call, so a refused call is our bug, never the Guest's.
- **A contract with an unavailable outcome**: where a service's own contract already has an answer for "the vendor could not say" (compliance-service's screening returns unavailable, and its policy decides), an unavailable vendor gives that answer, not 503. A vendor 4xx caused by our configuration still gives a sanitised 500 there, so a bad credential is never recorded as a decision.
- **Clients**: a service's `-client` turns its 503 code into a distinct exception that callers may retry, and keeps the code as its own constant.

## Considered Options

- **Follow the table: a sanitised 500 for every downstream failure**: no departure, but a caller must decode an error code to know whether to retry.
- **502/504 by cause**: more precise, but callers treat all three alike, and the distinction leaks the vendor's behaviour.

## Consequences

- This departs from the Architecture standard's error-translation table under ADR-0010; its crypto-swap departures list is to point here.
- Each service's exception for an unavailable vendor is not an `InternalException`, since that type always maps to 500.
