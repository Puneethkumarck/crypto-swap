# website Specification

## Purpose

The Guest-facing crypto-swap website: a responsive, English-only Next.js site that calls only exchange-service's public API and keeps the action secret in browser code.

## Requirements

### Requirement: Placeholder home page
The website SHALL serve a home page at `/` in English that names crypto-swap. It SHALL carry no Guest features until a later ticket adds them.

#### Scenario: Home page renders
- **WHEN** the home page is rendered
- **THEN** it shows a top-level heading naming crypto-swap, and the document language is English

### Requirement: Pages fit mobile and desktop widths
Every page SHALL scale to the device width and SHALL show its content without horizontal scrolling from a 360-pixel-wide phone screen up to a desktop screen.

#### Scenario: Viewport scales to the device
- **WHEN** any page is served
- **THEN** its viewport is set to the device width at an initial scale of 1

#### Scenario: Phone and desktop widths
- **WHEN** the home page is opened at 360, 375 and 1280 pixels wide
- **THEN** at both widths its heading is visible and the page is no wider than the window

### Requirement: The action secret stays in client code
Only a module marked as client code (its opening directives include `'use client'`) SHALL refer to the action secret, so that the secret never exists in code the server renders (ADR-0012). The website's lint SHALL fail on any other reference, in any website file other than the rule's own code and configuration and the unit tests.

#### Scenario: Server module refers to the action secret
- **WHEN** a module without the `'use client'` directive names the action secret, or imports a module whose name is the action secret
- **THEN** linting the website fails and names the file and line

#### Scenario: Client module refers to the action secret
- **WHEN** a module whose opening directives include `'use client'` names the action secret
- **THEN** the rule reports nothing

#### Scenario: Rule proved by a committed violation
- **WHEN** the website's unit tests run
- **THEN** a test lints the committed violating sample and asserts the rule rejects it

### Requirement: The website builds for production
The website SHALL compile to a production build with no type or lint error.

#### Scenario: Production build
- **WHEN** `make check` runs
- **THEN** the website's production build completes, or `make check` fails
