# Proposal

## Why

Operators have no way to stop new Exchanges when a Venue is down, custody has an incident or prices swing hard (#3, story 81), and exchange-service has no operator route at all. ADR-0025 decided how an operator is admitted (a per-operator key from configuration), so #35 can add the first Ops Console route, the operator access it needs, and the audit trail every later operator action records into (#3, story 74).

## What Changes

- exchange-service admits `/ops/v1/**` only with `Authorization: Bearer <key>` whose SHA-256 hash matches an operator listed in `application.ops.operators` (ADR-0025). A missing or unknown key gets the same 401 as any path outside the admitted lists. The operator's name becomes the principal and the "changed by" of everything the operator does.
- The configured operators are checked at start-up (hash form, unique names and hashes, a name that fits the audit columns); an empty list admits no one.
- `make operator-key NAME=<name>` prints a new key and the configuration entry to add.
- New Ops Console routes on exchange-service:
  - `POST /ops/v1/creation-pauses/pause` and `POST /ops/v1/creation-pauses/resume`, for all pairs or one ordered pair, with a reason;
  - `GET /ops/v1/creation-pauses` lists what is paused now;
  - `GET /ops/v1/operator-actions?subjectType=…&subject=…` reads the audit trail of a subject, newest first, paged.
- Creating an Exchange for a paused pair (or while all pairs are paused) is refused with 409 and the new error code `CSW-EXC-0021`. Exchanges already created, and replays of their creation, carry on.
- Every operator action that changes something is recorded with the operator, the action, its subject, the reason and the time, in the same transaction as the change.
- The route-pinning test pins the public, internal and ops lists, and the ops routes the controllers map.
- `guest-api.json` gains the 409 answer the new refusal brings, and the website's generated client is regenerated from it.

## Capabilities

### New Capabilities

- `ops-console-access`: how an operator is admitted to exchange-service's Ops Console routes, and how operators are configured and issued keys.
- `operator-audit-trail`: the record of every operator action against its subject, and reading it back.
- `creation-pause`: pausing and resuming the creation of new Exchanges for all pairs or one, and creation being refused while paused.

### Modified Capabilities

- `exchange-creation`: the "Public routes" requirement now pins the ops routes beside the guest and internal ones.

## Impact

- exchange-service: Spring Security chain (a key filter on `/ops/v1/**`, method security with one operator role), new ops controllers, a `CreationPause` aggregate and an operator action record with their repositories, a Flyway migration (`V2`), two error codes, and a pause check in `ExchangeCreationService`.
- exchange-service-api: ops request and response models and `OpsRoutes`, with fixtures. Additions only, so japicmp stays compatible.
- `exchange-service/openapi/guest-api.json` and `website/src/api/generated/`: a 409 response on the guest routes.
- `Makefile`: the `operator-key` target. `docs/agents/harness.md`: exchange-service row and the public routes check.
- Deployment: `OPS_OPERATORS` environment variable; the ingress must not forward `/ops/v1/**` (ADR-0025, not built here).
