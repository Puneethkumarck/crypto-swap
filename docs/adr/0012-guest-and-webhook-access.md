# Guests and the custody vendor reach us through named public routes

The Architecture Standard puts a JWT on every endpoint and takes the owner from it. Guests have no account (ADR-0007) and the custody vendor cannot hold our token, so two route sets are public and everything else stays deny-by-default: `/v1/guest/**` for Estimates, creating an Exchange, its status page and the actions in ADR-0009, and `/webhooks/{vendor}/**` for the custody vendor (ADR-0004). A test pins the exact list of public routes, so widening it is a visible change.

## Guests

- **The browser makes the action secret.** The website generates it, keeps it, and sends it once when creating the Exchange; we store only its hash. This refines ADR-0009: a retried creation never has to return a secret, so none can leak through a replay and none is lost with a dropped response.
- **Creation is idempotent.** It requires an idempotency key that is a random UUID, scoped to the web channel because no owner exists yet. A replay returns the same Exchange ID; the same key with a different payload is refused. Delegates (ADR-0006) will be scoped to their API key.
- **The Exchange ID is random.** The standard makes public IDs time-based, which can be guessed; the Exchange ID opens a status page (ADR-0009), so it is a random UUID. Internal IDs stay time-based.
- On the website the action secret exists only in browser code, never in code the server renders.

## The custody vendor's webhook

A webhook is accepted only with a valid vendor signature, and even then it is only a hint: custody-service fetches the transfer from the vendor's API and acts on that, never on the webhook's body, and handles each vendor event once. A forged or replayed webhook therefore cannot record a deposit.

## Considered Options

- **Anonymous JWTs minted per Exchange**: satisfies the standard's letter, but tokens expire while a claim in Refund Pending does not, and it duplicates the action secret.
- **Polling the custody vendor instead of a webhook**: no public endpoint, but deposits are seen minutes later.

ADR-0015 refines this: v1 uses no OAuth2, so the routes that are not public stay deny-by-default but not by JWT. What admits operators and other services is decided by the first ticket that adds such a route.

ADR-0017 makes the service-to-service half of that decision: internal routes live under `/internal/v1/**` and are admitted by the private network, not by a credential.
