# v1 uses no AWS service and no OAuth2

The engineering standards build every service on Spring Cloud AWS (SQS, SNS, Secrets Manager, with LocalStack in tests) and put an OAuth2 JWT on every endpoint, and ADR-0010 adopted that platform. crypto-swap v1 uses none of it: no service depends on Spring Cloud AWS, an AWS SDK or LocalStack, and none is an OAuth2 resource server or client. ADR-0014 had already moved messaging off SQS and SNS; with that gone, Secrets Manager was the only AWS service left, and the only callers a JWT could identify in v1 are operators, since Guests have no account (ADR-0007) and the custody vendor signs its webhooks (ADR-0012). We would rather run v1 without a cloud account and an identity provider than carry both for those two uses.

## What this means

- **Dependencies**: no `io.awspring`, AWS SDK, LocalStack or Spring Security OAuth2 artifact is on any module's classpath.
- **Secrets**: a service reads its secrets (database password, vendor credentials) from environment variables. How the deployment supplies them is not decided here.
- **Access**: routes other than `/v1/guest/**` and `/webhooks/{vendor}/**` stay deny-by-default (ADR-0012), but not by JWT. What admits an operator to the Ops Console API, and one service to another's internal API, is decided by the first ticket that adds such a route, and recorded in its own ADR.
- **Names**: there are no AWS resources, so the `{env}-cswap-` resource prefix in ADR-0010 names nothing in v1.

## Considered Options

- **Keep Secrets Manager only**: secrets out of the environment, but an AWS account, credentials and LocalStack in every test run for one feature.
- **Keep the OAuth2 resource server for operator routes**: follows the standard, but v1 would have to run or buy an identity provider for a handful of operators.

## Consequences

- This refines ADR-0010 (no Spring Cloud AWS, "the platform is AWS" no longer holds for v1) and ADR-0012 (deny-by-default without a JWT).
- The standards' build files, `TestcontainersConfiguration` and base `application.yml` list AWS and OAuth2 entries that crypto-swap omits; their crypto-swap departures sections are to be edited to point here.
- ADR-0017 decides service-to-service access: routes under `/internal/v1/**`, admitted by the private network.
- ADR-0025 decides operator access: routes under `/ops/v1/**`, admitted by a per-operator key listed in configuration and reached only from the private network.
- Integration and business tests need only MySQL and Kafka containers.
