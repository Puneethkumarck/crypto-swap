# The website and the Guest API share one origin

ADR-0017 says the ingress forwards only `/v1/guest/**` and `/webhooks/{vendor}/**` to the services, but not which host serves them. The website's exchange form (#9) calls `/v1/guest/**` from the browser. When `NEXT_PUBLIC_EXCHANGE_API_URL` is unset, it calls the page's own origin. If the API lived on a host of its own, every browser call would be cross-origin: exchange-service would need CORS with a list of allowed origins, and most calls would cost a preflight request first. We would rather serve both under one origin.

## What this means

- **One origin**: the deployment's ingress serves the website and the routes of ADR-0012 under the same scheme, host and port. `/v1/guest/**` and `/webhooks/{vendor}/**` go to their services, and every other path goes to the website.
- **No CORS**: no service configures CORS, so a browser on any other origin cannot read a Guest API answer. A change that adds CORS needs a decision first.
- **The website calls its own origin**: `NEXT_PUBLIC_EXCHANGE_API_URL` stays unset in a deployed build. It exists for local development, where the website and exchange-service run on different ports.
- **The action secret stays first-party**: the Guest's action secret (ADR-0009) is sent only to the origin that served the page.

## Considered Options

- **A separate API host with CORS**: lets the website and the API be deployed and scaled apart, but adds an allowed-origin list to keep in step with every environment, a preflight before most calls, and a second host to secure.
- **The website proxies the API through its own server**: one origin to the browser, but every Guest call passes through the website's server, and the website gains a dependency on exchange-service.

## Consequences

- This refines ADR-0017: the ingress forwards the public routes on the website's own origin. How the deployment does it is still not decided here.
- A deployment that cannot put both behind one origin must not run v1 until CORS is decided.
- #9's same-origin default is now this decision, not an assumption.
