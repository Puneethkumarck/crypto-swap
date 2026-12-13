# Spec Delta

## ADDED Requirements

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
