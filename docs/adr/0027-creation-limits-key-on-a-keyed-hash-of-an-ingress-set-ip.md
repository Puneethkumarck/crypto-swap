# Creation limits key on a keyed hash of an IP the ingress sets

#46 limits the creation of Exchanges per IP address, by a rate limit and by a cap on open Exchanges with no deposit, so that a script cannot exhaust the Deposit Address pool. exchange-service sits behind the ingress (ADR-0017, ADR-0023), so the connection's own address is the ingress's: keyed on it, every Guest would share one limit and one script could lock everyone out. A header any client can send, such as `X-Forwarded-For` trusted without a fixed proxy, lets a script claim a new address on every request. The service may also run as more than one instance, so a limit counted in memory would be multiplied by their number. And an IP address is personal data, which the standards keep out of logs but say nothing about storing. We would rather take the address from one header the deployment promises, count in the database we already have, and store only a keyed hash.

## What this means

- **One header, set by the ingress**: the ingress strips any `X-Client-IP` a client sent and writes the address it accepted the connection from. exchange-service reads that header and nothing else: not the remote address, not `X-Forwarded-For` or `Forwarded`. A creation request without it is refused, never put in a shared bucket. Tests show that a missing header is refused and that `X-Forwarded-For` is ignored.
- **Counted in exchange-service's MySQL**: each creation attempt is a row (the IP key and the time), and the rate limit counts the rows in its window. The cap on open Exchanges with no deposit counts the Exchanges that carry the same IP key. A scheduled job under ShedLock deletes attempt rows older than the window. Both limits are configuration and hold across instances.
- **A keyed hash, never the address**: the IP key is an HMAC-SHA256 of the address under a key from configuration. A plain hash is not used, because every IPv4 address can be tried in minutes. An IPv6 address is reduced to its /64 prefix before hashing, since one host can rotate addresses within its /64. The key is cleared from an Exchange once it is funded or expired, and leaves with its attempt row. It is never logged, put in an event or shown in the Ops Console.
- **Checked where the pause is checked**: after a replayed request is answered, and before the Estimate or any call to another service.

## Considered Options

- **Spring's forwarded-header support** (`server.forward-headers-strategy: native`, Tomcat's `RemoteIpValve`) with the ingress's addresses as trusted proxies: standard, but it pins the ingress's address range in configuration while the deployment is not yet decided, and relies on the ingress overwriting rather than appending to the client's header.
- **Rate limiting at the ingress**: takes the rate limit out of the service, but the cap on open Exchanges with no deposit still needs the address inside exchange-service.
- **Redis with a token-bucket library**: built for rate limits, but adds infrastructure to run and test for a check made only at creation.
- **The raw address, cleared on the same schedule**: simpler, and an operator could read it, but stores personal data in the database and its backups.

## Consequences

- This refines ADR-0017 and ADR-0023: the deployment now also promises to strip and set `X-Client-IP`. A deployment that cannot promise this must not run v1.
- The HMAC key is a new secret in exchange-service's configuration. Changing it starts every limit afresh, which is harmless.
- To investigate abuse, an operator hashes a suspect address under the same key and looks it up; the database alone does not say where a request came from.
- #46's first acceptance criterion follows this decision.
