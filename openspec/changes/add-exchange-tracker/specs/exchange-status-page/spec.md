# Spec Delta

## MODIFIED Requirements

### Requirement: Opened with the Exchange ID alone, the page is read-only
Opened with only the Exchange ID, in a browser that holds no action secret for that Exchange, the page SHALL offer no action and SHALL say that acting on the Exchange needs the private link saved when it was created or the link in our email (ADR-0009). The page SHALL NOT send an action secret, and SHALL NOT store one that it did not find in this browser's storage.

#### Scenario: Read-only notice
- **WHEN** a Guest opens `/exchanges/{exchangeId}` for an Exchange that exists, with no `#secret=` fragment, in a browser that did not create it
- **THEN** the page shows the Status, no button or form, and says the saved private link or the link in our email is needed to act on the Exchange

#### Scenario: A malformed secret in the link
- **WHEN** a Guest opens `/exchanges/{exchangeId}#secret=abc`, or with an empty `#secret=`, in a browser that did not create the Exchange
- **THEN** the page is read-only, as if opened with the Exchange ID alone

## ADDED Requirements

### Requirement: Opened with the private link, the page holds the action secret
The page SHALL hold an action secret when its URL carries one in a `#secret=` fragment (43 base64url characters), and otherwise when this browser kept one for that Exchange ID at creation, reading both only in the browser. Holding a secret, it SHALL NOT show the read-only notice; it SHALL say the Guest can act on the Exchange here when it asks for their answer, and not to share the link.

#### Scenario: Private link on another device
- **WHEN** a Guest opens `/exchanges/{exchangeId}#secret=AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8` in a browser that did not create the Exchange
- **THEN** the page shows the Status, does not say it is read-only, and says the Guest can act on the Exchange here

#### Scenario: The private link is not kept by another browser
- **WHEN** a Guest opens the private link in a browser that did not create the Exchange
- **THEN** that browser's local storage gains no Exchange and no action secret

#### Scenario: Exchange created in this browser
- **WHEN** a Guest opens `/exchanges/{exchangeId}` without a fragment in the browser that created the Exchange and kept its action secret
- **THEN** the page holds the kept secret and says the Guest can act on the Exchange here

#### Scenario: Exchange ID in capitals in the creating browser
- **WHEN** a Guest opens `/exchanges/{exchangeId}` with the Exchange ID in capitals, in the browser that created the Exchange
- **THEN** the page holds the kept secret, as the Exchange ID names the same Exchange in either letter case

#### Scenario: The link's secret comes first
- **WHEN** the URL carries a well-formed `#secret=` and this browser kept a different secret for the Exchange
- **THEN** the page holds the secret from the URL

#### Scenario: Server render holds no secret
- **WHEN** the status page is rendered on the server
- **THEN** the rendered page carries no action secret and says it is loading the Exchange

#### Scenario: Secret never sent
- **WHEN** the page holding an action secret reads the Exchange
- **THEN** no request carries the secret
