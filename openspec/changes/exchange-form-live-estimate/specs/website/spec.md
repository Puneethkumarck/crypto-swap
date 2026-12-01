# Spec Delta

## ADDED Requirements

### Requirement: exchange-service is called only through the generated client
The website SHALL call exchange-service only through a TypeScript client generated from the committed OpenAPI document `exchange-service/openapi/guest-api.json`, committed in the website. A unit test SHALL fail when the committed client differs from what the document generates, naming the command that updates it. The website's lint SHALL refuse a direct `fetch` call outside the generated client.

#### Scenario: Client up to date
- **WHEN** the website's unit tests run and the committed client is what the document generates
- **THEN** the drift test passes

#### Scenario: Client out of date
- **WHEN** the OpenAPI document changes and the client is not regenerated
- **THEN** the website's unit tests fail, naming the command that regenerates the client

#### Scenario: Direct fetch
- **WHEN** a website module outside the generated client calls `fetch`
- **THEN** linting the website fails

### Requirement: The exchange-service address is a build input
The website SHALL read exchange-service's base URL from `NEXT_PUBLIC_EXCHANGE_API_URL` when it is built, and call the page's own origin when it is unset. A changed value SHALL rebuild the website.

#### Scenario: Unset address
- **WHEN** the website is built with no `NEXT_PUBLIC_EXCHANGE_API_URL`
- **THEN** the build succeeds and the form calls `/v1/guest/**` on the page's own origin

#### Scenario: Changed address
- **WHEN** the website was built and is built again with a different `NEXT_PUBLIC_EXCHANGE_API_URL`
- **THEN** the production build runs again rather than being up to date

## MODIFIED Requirements

### Requirement: Placeholder home page
The website SHALL serve a home page at `/` in English that names crypto-swap and carries the exchange form (see the exchange-form capability).

#### Scenario: Home page renders
- **WHEN** the home page is rendered
- **THEN** it shows a top-level heading naming crypto-swap and the exchange form, and the document language is English

### Requirement: The action secret stays in client code
Only a module marked as client code (its opening directives include `'use client'`) SHALL refer to the action secret, so that the secret never exists in code the server renders (ADR-0012). The website's lint SHALL fail on any other reference, in any website file other than the rule's own code and configuration, the unit tests and the generated exchange-service client.

#### Scenario: Server module refers to the action secret
- **WHEN** a module without the `'use client'` directive names the action secret, or imports a module whose name is the action secret
- **THEN** linting the website fails and names the file and line

#### Scenario: Client module refers to the action secret
- **WHEN** a module whose opening directives include `'use client'` names the action secret
- **THEN** the rule reports nothing

#### Scenario: Rule proved by a committed violation
- **WHEN** the website's unit tests run
- **THEN** a test lints the committed violating sample and asserts the rule rejects it

#### Scenario: Generated client is exempt
- **WHEN** the generated exchange-service client names the action secret in a request model
- **THEN** the rule reports nothing for it
