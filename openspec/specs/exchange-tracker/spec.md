# exchange-tracker Specification

## Purpose

The Guest's way back to an Exchange after closing the page: a tracker that opens an Exchange's status page by its Exchange ID or private link, and lists the Exchanges created in this browser.

## Requirements

### Requirement: The tracker opens an Exchange by its Exchange ID
The website SHALL serve a tracker at `/track` with a field for an Exchange ID. Submitting an Exchange ID SHALL open its status page at `/exchanges/{exchangeId}`. Spaces and line breaks around the entry SHALL be removed. An entry that is not an Exchange ID or a private link SHALL be refused beside the field, with nothing opened.

#### Scenario: Exchange ID entered
- **WHEN** a Guest enters ` 0b8f6c1e-2d4a-4f3b-9c7e-5a1d2e3f4a5b ` in the tracker and submits it
- **THEN** the website opens `/exchanges/0b8f6c1e-2d4a-4f3b-9c7e-5a1d2e3f4a5b`

#### Scenario: Not an Exchange ID
- **WHEN** a Guest submits `abc` or an empty field
- **THEN** the tracker says that this is not an Exchange ID, keeps the entry and opens nothing

### Requirement: The tracker opens a pasted private link
When the entry is a private link, of the form `<origin>/exchanges/{exchangeId}#secret=<action secret>`, the tracker SHALL open that Exchange's status page with the same `#secret=` fragment, so the page can act. The secret SHALL NOT be sent to any server by opening it.

#### Scenario: Private link pasted
- **WHEN** a Guest pastes `https://crypto-swap.example/exchanges/0b8f6c1e-2d4a-4f3b-9c7e-5a1d2e3f4a5b#secret=AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8` and submits it
- **THEN** the website opens `/exchanges/0b8f6c1e-2d4a-4f3b-9c7e-5a1d2e3f4a5b#secret=AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8`

#### Scenario: Private link submitted before the page has loaded its script
- **WHEN** a Guest pastes a private link and submits the tracker as the server rendered it, before the page's script runs
- **THEN** the browser's own submit carries no entry, so the secret is in no URL and reaches no server

#### Scenario: Status page address pasted
- **WHEN** a Guest pastes `https://crypto-swap.example/exchanges/0b8f6c1e-2d4a-4f3b-9c7e-5a1d2e3f4a5b` with no fragment
- **THEN** the website opens `/exchanges/0b8f6c1e-2d4a-4f3b-9c7e-5a1d2e3f4a5b`

### Requirement: The tracker lists the Exchanges created in this browser
The tracker SHALL list the Exchanges this browser created, as kept in its local storage at creation, newest first. Each entry SHALL show the Exchange ID, the amount and coin sent, the coin to get and when it was created, in UTC, and link to the Exchange's status page. The list SHALL be read from browser storage only: showing it SHALL call no service. It SHALL NOT show a kept Status, which is only the Status at creation.

#### Scenario: Two Exchanges kept
- **WHEN** this browser created an Exchange of 0.5 BTC for ETH on 1 December 2026 and later one of 100 USDT for BTC on 2 December 2026
- **THEN** the tracker lists the USDT Exchange first and the BTC Exchange second, each with its Exchange ID, what was sent, the coin to get and the creation date in UTC, and no Status

#### Scenario: Only browser storage is read
- **WHEN** the tracker shows the list
- **THEN** no request is made to exchange-service or to the website's server

#### Scenario: Nothing kept
- **WHEN** this browser created no Exchange
- **THEN** the tracker says no Exchange was created in this browser, and the Exchange ID field still works

#### Scenario: Storage cannot be read
- **WHEN** the browser refuses to read local storage
- **THEN** the tracker says this browser does not let it list Exchanges, and the Exchange ID field still works

#### Scenario: An unreadable entry
- **WHEN** local storage holds an entry without an Exchange ID, an action secret or the amounts, or text that is not a list of Exchanges
- **THEN** the tracker leaves that entry out and lists the others

#### Scenario: Server render reads nothing
- **WHEN** the tracker is rendered on the server
- **THEN** it lists no Exchange and reads no storage; the list is read in the browser

#### Scenario: Long Exchange IDs on a phone
- **WHEN** the tracker lists an Exchange on a 360-pixel-wide screen
- **THEN** its Exchange ID breaks across lines rather than widen the page

### Requirement: A listed Exchange opens with its stored action secret
Opening an Exchange from the tracker's list SHALL open its status page able to act, using the action secret this browser kept for it. The secret SHALL NOT be written into the list's links or sent to any server.

#### Scenario: Listed Exchange opened
- **WHEN** a Guest opens an Exchange listed in the tracker
- **THEN** its status page at `/exchanges/{exchangeId}` holds the stored action secret and says the Guest can act on the Exchange there

#### Scenario: No secret in the list
- **WHEN** the tracker lists an Exchange
- **THEN** no link or text on the tracker carries its action secret

### Requirement: Every page links the tracker
Every page's footer SHALL carry a link "Track an Exchange" to `/track`, beside the links to the information pages.

#### Scenario: Footer link
- **WHEN** any page is rendered
- **THEN** its footer holds the link "Track an Exchange" to `/track`
