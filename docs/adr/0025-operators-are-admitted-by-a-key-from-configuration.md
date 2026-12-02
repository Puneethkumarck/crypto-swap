# Operators are admitted by a key from configuration

ADR-0015 left open what admits an operator to the Ops Console API, with no OAuth2 and no identity provider, and ADR-0017 kept operator routes closed until that was decided. #35 adds the first operator route: pausing the creation of Exchanges. The audit trail it brings must name the operator who acted, so whatever admits an operator must also identify one. v1 has a handful of operators and no operator screens. We would rather give each operator a key listed in configuration and keep the routes inside the private network than build sign-in, sessions or key management for that many people.

## What this means

- **Ops routes are named**: every Ops Console route lives under `/ops/v1/**` on exchange-service's application port. No Guest, webhook or service-to-service route lives under `/ops/`, and no operator route lives under `/v1/guest/` or `/internal/`.
- **Each operator has a key**: a key is 32 random bytes, encoded in base64url, sent as `Authorization: Bearer <key>`. exchange-service never holds a key, only its SHA-256 hash. A key that random needs no slow hash or salt.
- **Operators come from configuration**: exchange-service reads its operators from configuration, as name-and-hash pairs (`application.ops.operators`, from an environment variable as ADR-0015 says for secrets). A `make` target prints a new key and the entry to add. There is no sign-in route: "signing in" is sending the key. To add or revoke an operator, change the list and redeploy.
- **The key identifies the operator**: a filter in exchange-service's Spring Security chain admits `/ops/v1/**` only when the key's hash matches an entry, compared in constant time, and makes that entry's name the authenticated principal. A missing or unknown key gets 401, and the response does not say which. Keys are never logged.
- **All operators are equal in v1**: any listed operator may call any Ops Console route. The audit trail is the control: every operator action records the operator's name from the principal, the action, its subject and the time. Roles can later be added as a field on an entry without moving a route.
- **The network is the first layer**: the ingress does not forward `/ops/v1/**`. Operators reach it from inside the private network (a VPN or bastion), and every call also needs a key. How the deployment does this is not decided here.
- **The list is pinned**: the test that pins exchange-service's public and internal routes (ADR-0012, ADR-0017) also pins its ops routes. Tests show that an ops route refuses a missing or unknown key, and that a valid key is refused on any other route.

## Considered Options

- **The network alone**, like ADR-0017: the simplest, but the audit trail would name an operator from a header anyone inside the network could set.
- **HTTP Basic with a hashed password per operator**: built into Spring Security, but a password a person chooses needs a slow hash and rotation rules, where a random key needs neither.
- **Operators and keys in a database table, with a route that issues keys**: revoking takes effect without a redeploy, but someone must be allowed to issue keys, which is a role v1 does not have.
- **A sign-in route that exchanges a long-lived secret for a short-lived session key**: closer to "sign in", but adds session storage and expiry for a handful of operators.
- **A client certificate per operator (mutual TLS)**: strong identity, but needs a private certificate authority and certificate handling in the deployment.
- **Forwarding `/ops/v1/**` through the ingress, guarded by the key alone**: operators would not need the private network, but the API would face the internet and need rate limiting and lockout.

## Consequences

- This makes the operator half of ADR-0015's access decision, and refines ADR-0012 and ADR-0017 with a third set of admitted routes. Operator routes are no longer closed by default once they are listed under `/ops/v1/**`.
- #35's "an operator's JWT" means a key as described here. Later Ops Console issues (#36 and after) add routes under `/ops/v1/**` and record their actions in the same audit trail.
- A redeploy is needed to add or revoke an operator. If operators become many, or a key must be revoked faster than a redeploy, keys move to a table without moving a route.
- If operators need different permissions, each entry gains a role and each route declares the role it needs.
- The Architecture standard's crypto-swap departures section points here for operator access.
