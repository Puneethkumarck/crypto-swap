## Why

A Guest who cannot give a Refund Address themselves has no way to be refunded: they lost the saved private link, their emailed link expired, or they gave no email. Support can check that the deposit is theirs, but has nothing to act with. #42 gives the Ops Console an action that sets the Refund Address for them, so ADR-0004's promise that the claim never expires holds without the Guest's credentials. It also lets an operator take the refund out of reach of a leaked link: once an address is on file, no action secret or token can redirect the refund (ADR-0009, #43's comment).

## What Changes

- `POST /ops/v1/exchanges/{exchangeId}/refund-address` takes an operator's `Idempotency-Key`, a Refund Address and a required reason. It answers 200 with the Exchange as operators view it.
- The address is checked with custody-service for the Asset sent, as a Recipient Address is. An invalid address gets 400 `CSW-EXC-0016`, and custody-service unavailable gets 503 `CSW-EXC-0020`.
- It is allowed in any Stage until the refund is requested. It is refused with 409 and a new code `CSW-EXC-0033` in four cases:
  - once a refund transfer is recorded;
  - while the refund of an address already given in Refund Pending is being requested;
  - when the Exchange is Finished or Expired;
  - when the deposit is too small to refund.
- An Exchange waiting in Refund Pending for an address is then refunded: the change tells the Workflow through the outbox, as a Guest's address does (#31). In any other Stage, the address replaces the one on file, and a later refund goes to it.
- The change and an operator action `SET_REFUND_ADDRESS`, with subject `EXCHANGE`, are written in one transaction (ADR-0026).
- A retry with the same key, address and reason answers the Exchange as it is. The same key with another address or reason gets 422 `CSW-EXC-0018`. Every key is kept.

## Capabilities

### New Capabilities

### Modified Capabilities

- `exchange-refund`: an operator sets the Refund Address.
- `operator-audit-trail`: the actions include `SET_REFUND_ADDRESS`.

## Impact

- exchange-service only:
  - a domain method on `Exchange`;
  - a service and a command handler;
  - an ops controller route;
  - `OpsRoutes`, a request record in `exchange-service-api`, and a new error code.
- Migration `V14` adds a JSON column `refund_address_orders` on `exchange`.
- No other service's contract changes.
- A refund requested this way sends funds, as the Guest's form does (#31).
