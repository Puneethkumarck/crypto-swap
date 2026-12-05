# action-tokens Specification

## Purpose

Action tokens: credentials made after creation, such as for an email notice, that let a Guest act on their Exchange without the action secret their browser made (ADR-0009). Only their hashes are kept.

## Requirements

### Requirement: An action token is random and stored only as a hash
An action token SHALL be 32 bytes from a cryptographically secure random source, written as unpadded base64url (43 characters), the shape of the action secret the website makes. exchange-service SHALL store only its SHA-256, with the Exchange it belongs to, what it was made for and when. It SHALL never store, return or log the token itself, or put it in an event. Its hash SHALL never be logged, returned or shown to an operator.

#### Scenario: Token made for a notice
- **WHEN** a notice that asks for an answer is sent
- **THEN** one new token row holds the SHA-256 of the token in the email, the Exchange, the notice kind and the time, and no column holds the token

#### Scenario: Tokens differ
- **WHEN** two tokens are made for one Exchange
- **THEN** they differ, and both are on file

### Requirement: An action token stands in for the action secret
Wherever exchange-service checks a Guest's action secret (approving or declining a new Estimate, giving a Refund Address), it SHALL accept in its place an action token of the same Exchange issued less than the token lifetime ago (`ACTION_TOKEN_LIFETIME`, seven days by default). Use SHALL not spend a token, and the action secret SHALL not expire. A token of one Exchange SHALL not admit a request about another. Comparisons SHALL be in constant time and SHALL not stop at the first match.

#### Scenario: Approve with a token
- **WHEN** a Guest posts `APPROVE` for an Exchange in Awaiting Approval with one of its action tokens in place of the action secret
- **THEN** the answer is 200, as with the secret

#### Scenario: Refund Address with a token
- **WHEN** a Guest gives a Refund Address to an Exchange in Refund Pending with one of its action tokens
- **THEN** the answer is 200, as with the secret

#### Scenario: Token of another Exchange
- **WHEN** a request carries an action token made for another Exchange
- **THEN** the answer is 403 with `CSW-EXC-0030` and the Exchange is unchanged

#### Scenario: Token past its lifetime
- **WHEN** a request to approve or to give a Refund Address carries an action token of the Exchange issued seven days ago or more
- **THEN** the answer is 403 with `CSW-EXC-0030` and the Exchange is unchanged

#### Scenario: The secret still works
- **WHEN** an Exchange has action tokens on file, expired or not, and a request carries its action secret
- **THEN** the request is admitted

#### Scenario: Lifetime out of bounds
- **WHEN** exchange-service starts with a token lifetime under one minute (such as a bare `7`, bound as milliseconds) or over one year
- **THEN** it does not start, and says the lifetime is from one minute to one year
