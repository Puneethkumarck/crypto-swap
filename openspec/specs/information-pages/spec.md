# information-pages Specification

## Purpose

The website's pages that tell a Guest how crypto-swap works and how to reach support: the footer on every page, How it works, FAQ, Terms of Service, Privacy Policy, AML/KYC policy and Support.

## Requirements

### Requirement: The footer links the information pages
Every page of the website SHALL carry a footer with a link to each information page: How it works at `/how-it-works`, FAQ at `/faq`, Terms of Service at `/terms`, Privacy Policy at `/privacy`, AML/KYC policy at `/aml-kyc` and Support at `/support`.

#### Scenario: Footer links
- **WHEN** any page is rendered
- **THEN** its footer holds the links "How it works" to `/how-it-works`, "FAQ" to `/faq`, "Terms of Service" to `/terms`, "Privacy Policy" to `/privacy`, "AML/KYC policy" to `/aml-kyc` and "Support" to `/support`

#### Scenario: Each linked page exists
- **WHEN** each of the six footer links is followed
- **THEN** it opens a page whose top-level heading names it: "How it works", "FAQ", "Terms of Service", "Privacy Policy", "AML/KYC policy" and "Support"

### Requirement: How it works explains an Exchange and its two warnings
The How it works page SHALL describe an Exchange from the pair and the Estimate to the payout, and SHALL say that using crypto-swap without signing up does not mean there are no checks, and that a deposit must be sent on the network shown with the Deposit Address.

#### Scenario: No sign-up does not mean no checks on How it works
- **WHEN** the How it works page is rendered
- **THEN** it says that no sign-up does not mean no checks: addresses and deposits are screened, and a Guest may be asked for verification before an Exchange continues

#### Scenario: Network warning on How it works
- **WHEN** the How it works page is rendered
- **THEN** it says to send the deposit only on the network shown with the Deposit Address

### Requirement: The FAQ answers the same two warnings
The FAQ page SHALL answer common Guest questions, and among them SHALL say that no sign-up does not mean no checks, and that a deposit must be sent on the network shown with the Deposit Address.

#### Scenario: No sign-up does not mean no checks in the FAQ
- **WHEN** the FAQ page is rendered
- **THEN** it says that no sign-up does not mean no checks: addresses and deposits are screened, and a Guest may be asked for verification before an Exchange continues

#### Scenario: Network warning in the FAQ
- **WHEN** the FAQ page is rendered
- **THEN** it says to send the deposit only on the network shown with the Deposit Address

### Requirement: The legal pages carry marked placeholder text
The Terms of Service, Privacy Policy and AML/KYC policy pages SHALL each carry a notice, set apart from the text, saying that the page holds placeholder text and is not the document in force, followed by placeholder text. Their real text depends on the jurisdiction and is supplied separately.

#### Scenario: Placeholder notice on each legal page
- **WHEN** the Terms of Service, the Privacy Policy or the AML/KYC policy page is rendered
- **THEN** it shows the notice "Placeholder text. This is not the document in force; the final text will replace it." as a note, above placeholder text

### Requirement: The Support page reaches support by email
The Support page SHALL give the support email address as a mail link, and a form that takes a message and an optional Exchange ID. Sending the form SHALL open the Guest's mail client with a new message addressed to the support email address, carrying the Exchange ID in the subject and the message, followed by the Exchange ID, in the body. The page SHALL call no backend route, neither while it is rendered nor when the form is sent; the Exchange ID is not checked against exchange-service.

#### Scenario: Support email address shown
- **WHEN** the Support page is rendered
- **THEN** it shows the support email address as a link to `mailto:` that address

#### Scenario: Form opens the mail client
- **WHEN** the Guest enters the message "My deposit has not arrived" and the Exchange ID "7f0c2a4e-1b9d-4c3e-8a5f-2d6b9e0c1a7b" and sends the form
- **THEN** the browser opens `mailto:` the support address with the subject "Exchange 7f0c2a4e-1b9d-4c3e-8a5f-2d6b9e0c1a7b" and the body "My deposit has not arrived", a blank line and "Exchange ID: 7f0c2a4e-1b9d-4c3e-8a5f-2d6b9e0c1a7b", each encoded as a URI component with line breaks as CRLF

#### Scenario: Form without an Exchange ID
- **WHEN** the Guest enters only a message and sends the form
- **THEN** the browser opens `mailto:` the support address with the subject "Support request" and the message as the body

#### Scenario: Form without a message
- **WHEN** the Guest sends the form with an empty or blank message
- **THEN** the form says inline to write a message, keeps the Exchange ID entered, and opens nothing

#### Scenario: No backend call
- **WHEN** the Support page is rendered and its form is sent
- **THEN** no request is made to exchange-service or any other backend route

### Requirement: The support email address is a build input
The website SHALL read the support email address from `NEXT_PUBLIC_SUPPORT_EMAIL` when it is built, and use the placeholder `support@crypto-swap.example` when it is unset or blank. A changed value SHALL rebuild the website.

#### Scenario: Unset address
- **WHEN** the website is built with no `NEXT_PUBLIC_SUPPORT_EMAIL`
- **THEN** the Support page and its form use `support@crypto-swap.example`

#### Scenario: Configured address
- **WHEN** `NEXT_PUBLIC_SUPPORT_EMAIL` is `help@example.org`
- **THEN** the Support page and its form use `help@example.org`

#### Scenario: Changed address
- **WHEN** the website was built and is built again with a different `NEXT_PUBLIC_SUPPORT_EMAIL`
- **THEN** the production build runs again rather than being up to date
