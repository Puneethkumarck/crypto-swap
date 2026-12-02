# Proposal

## Why

ADR-0019 counts a vendor answer we cannot use (an unreadable body, a missing field) as **unavailable**: 503 with the service's own code, and the caller may retry. custody-service answers such a BitGo answer with a sanitised 500 instead, because its exception for it is an internal failure, which always maps to 500. On the BitGo webhook route that also tells BitGo nothing about trying again in the way the ADR intends, and every other route and the transfer consumer treat a broken answer as a bug rather than a passing vendor fault (#102, flagged by #85).

## What Changes

- A BitGo 2xx answer custody-service cannot read (a body that cannot be read, a required field missing) or a 3xx is an **unavailable** vendor failure: every route answers it 503 with `CSW-CUS-0006`, as for a BitGo timeout or 5xx, with no vendor detail in the body.
- This covers every BitGo read a route makes: the webhook's transfer read and the read of the transfer that replaced a send, the Deposit Address issue, the address check and the network fee estimate.
- The transfer request consumer treats such an answer as transient, like BitGo being unavailable: the request is tried again within its bounded attempts, then dead-lettered, instead of being dead-lettered at once.
- A send whose own answer cannot be read keeps its meaning (ADR-0022): its outcome is unknown, never "not sent", and the look-up by `sequenceId` settles it. Unchanged.
- The webhook reconciliation job already counts every vendor failure as a failed call; unchanged.
- A 4xx from BitGo to a request built from our configuration stays a sanitised 500 with `CSW-CUS-0004`.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `custody-service`: a broken BitGo answer fails a call with 503 and `CSW-CUS-0006`, not a sanitised 500.
- `custody-transfers`: the network fee route answers a broken estimate 503; a broken read of a send's replacement answers the webhook 503; a transfer request that meets a broken answer is tried again before it is dead-lettered; a send whose answer cannot be read stays unknown.
- `deposit-notification`: a broken transfer read answers the webhook 503, and BitGo's redelivery settles it once.

## Impact

- custody-service: the domain exception for an unusable vendor answer, the REST exception handler, comments on the Wallet port and the BitGo adapter; tests at unit, integration and business level.
- Callers of custody-service: exchange-service's custody adapter already maps any custody-service 5xx to its own "unavailable"; through `custody-service-client` it now meets `CustodyServiceUnavailableException` for these answers, which it maps the same way. No change there.
- No API contract, schema or configuration change.
