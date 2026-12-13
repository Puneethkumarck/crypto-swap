# website Specification

## Purpose

The Guest-facing crypto-swap website: a responsive, English-only Next.js site that calls only exchange-service's public API and keeps the action secret in browser code.

## Requirements

### Requirement: Placeholder home page
The website SHALL serve a home page at `/` in English that names crypto-swap and carries the exchange form (see the exchange-form capability).

#### Scenario: Home page renders
- **WHEN** the home page is rendered
- **THEN** it shows a top-level heading naming crypto-swap and the exchange form, and the document language is English

### Requirement: Pages fit mobile and desktop widths
Every page SHALL scale to the device width and SHALL show its content without horizontal scrolling from a 360-pixel-wide phone screen up to a desktop screen.

#### Scenario: Viewport scales to the device
- **WHEN** any page is served
- **THEN** its viewport is set to the device width at an initial scale of 1

#### Scenario: Phone and desktop widths
- **WHEN** the home page is opened at 360, 375 and 1280 pixels wide
- **THEN** at both widths its heading is visible and the page is no wider than the window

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

### Requirement: The website builds for production
The website SHALL compile to a production build with no type or lint error.

#### Scenario: Production build
- **WHEN** `make check` runs
- **THEN** the website's production build completes, or `make check` fails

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

### Requirement: Every visual value is a design token

Every colour, font size, spacing, radius, border width and layout width the website's stylesheet uses SHALL be a CSS custom property declared in its token blocks, and no rule outside those blocks SHALL state a raw colour or a length in `px`, `rem` or `em`. Unitless values (line height, font weight, opacity) and percentages are not tokens. The stylesheet SHALL stay one file.

#### Scenario: Raw value outside the tokens

- **WHEN** the website's unit tests read the stylesheet and a rule outside the token blocks states a hex, `rgb()` or `hsl()` colour, or a length in `px`, `rem` or `em`
- **THEN** a test fails and names the value

#### Scenario: Tokens only

- **WHEN** every colour, font size, spacing and radius outside the token blocks is a `var(--…)` reference
- **THEN** the test passes

### Requirement: Light and dark themes follow the device

The website SHALL show a light theme by default and a dark theme when the device prefers a dark colour scheme, chosen by CSS alone, with no toggle and nothing stored. Each colour token SHALL have a light value and a dark value.

#### Scenario: Device prefers dark

- **WHEN** a page is shown on a device that prefers a dark colour scheme
- **THEN** the page, its form fields and its buttons use the dark token values, and the browser is told the page supports both schemes

#### Scenario: Every colour token has both values

- **WHEN** the website's unit tests read the stylesheet
- **THEN** every colour token declared in the light set is also declared in the dark set, and the reverse

### Requirement: Text and UI colours meet WCAG 2.2 AA contrast

In both themes, every declared foreground and background token pair SHALL reach a WCAG contrast ratio of at least 4.5:1 for text and at least 3:1 for UI component boundaries and the focus ring. Every colour token SHALL appear in at least one declared pair.

#### Scenario: Pair below the threshold

- **WHEN** a declared text pair in either theme falls below 4.5:1, or a UI or focus pair below 3:1
- **THEN** the website's unit tests fail and name the pair, the theme and its ratio

#### Scenario: Token in no pair

- **WHEN** a colour token appears in no declared pair
- **THEN** the website's unit tests fail and name the token

### Requirement: Focus is always visible

Every link, button, input, select and textarea SHALL show a focus ring in the accent focus colour when focused from the keyboard, in both themes.

#### Scenario: Keyboard focus

- **WHEN** a Guest moves focus to a link, button or form field with the keyboard
- **THEN** it shows an outline in the focus token's colour that is not removed by any rule

### Requirement: The deposit QR code stays dark-on-white

The QR code of a Deposit Address SHALL be drawn with dark modules on a white background, inside its quiet zone, in both themes, so that any wallet can scan it.

#### Scenario: Dark theme

- **WHEN** the deposit instructions are shown in the dark theme
- **THEN** the QR code's background is white and its modules black, set by values the dark theme does not change

### Requirement: The site header shows the wordmark

Every page SHALL open with a site header holding the "crypto-swap" wordmark as a link to the home page. The wordmark SHALL be text, not an image and not a heading.

#### Scenario: Header on every page

- **WHEN** any page is rendered
- **THEN** a header before the page's content holds a link to `/` whose accessible name is "crypto-swap", and the page's only top-level heading is its own

### Requirement: The money path passes automated accessibility checks

The exchange form, the status page and the tracker SHALL have no axe violation of labels, roles or accessible names.

#### Scenario: axe on the money path

- **WHEN** the website's unit tests render the exchange form, the status page and the tracker and run axe on each
- **THEN** axe reports no violation

### Requirement: Fonts are served from the website's own origin

The website SHALL set its text in Inter served from its own origin, and SHALL make no request to a third-party font host.

#### Scenario: Production build

- **WHEN** the website is built for production
- **THEN** the Inter font files are part of the build output and the pages reference no external font URL
