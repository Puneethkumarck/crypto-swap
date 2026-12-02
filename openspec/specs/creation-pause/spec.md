# creation-pause Specification

## Purpose

Lets an operator pause and resume the creation of new Exchanges, for all pairs or for one ordered pair, to react to a Venue outage, a custody incident or high volatility, while Exchanges already created carry on (#3, story 81).

## Requirements

### Requirement: An operator can pause creation for all pairs or one pair
`POST /ops/v1/creation-pauses/pause` SHALL pause creation for the scope its body names: all pairs when it names neither `send` nor `receive`, or the ordered pair `send` to `receive` when it names both. The body SHALL carry a `reason` of 1 to 255 characters. The answer SHALL be 204. Pausing a scope that is already paused SHALL change nothing: the first pause's operator, reason and time stay.

#### Scenario: Pause one pair
- **WHEN** operator `ops-alice` posts `{"send": "BTC", "receive": "ETH", "reason": "Venue outage"}`
- **THEN** the answer is 204, and BTC to ETH is listed as paused by `ops-alice` with that reason and the time of the pause

#### Scenario: Pause all pairs
- **WHEN** an operator posts `{"reason": "Custody incident"}`
- **THEN** the answer is 204, and all pairs are listed as paused

#### Scenario: A pair is ordered
- **WHEN** BTC to ETH is paused
- **THEN** ETH to BTC is not paused

#### Scenario: Pause again
- **WHEN** BTC to ETH is paused by `ops-alice` and `ops-bob` pauses it again with another reason
- **THEN** the answer is 204, and the pause listed is still `ops-alice`'s, with her reason and time

#### Scenario: Only one side named
- **WHEN** an operator posts a pause naming `send` but not `receive`, or `receive` but not `send`
- **THEN** the answer is 400 with error code `CSW-EXC-0001`, and nothing is paused

#### Scenario: Same Asset on both sides
- **WHEN** an operator posts a pause of BTC to BTC
- **THEN** the answer is 400 with error code `CSW-EXC-0007`, and nothing is paused

#### Scenario: Unknown Asset
- **WHEN** an operator posts a pause naming an Asset the service does not have
- **THEN** the answer is 400 with error code `CSW-EXC-0006`, and nothing is paused

#### Scenario: Reason missing or invalid
- **WHEN** an operator posts a pause with no reason, a blank reason, a reason over 255 characters, or a reason holding a lone UTF-16 surrogate
- **THEN** the answer is 400 with error code `CSW-EXC-0001` naming the field `reason`, and nothing is paused

### Requirement: An operator can resume creation for all pairs or one pair
`POST /ops/v1/creation-pauses/resume` SHALL resume creation for the scope its body names, as for a pause, with a `reason` of 1 to 255 characters, and SHALL answer 204. Resuming all pairs SHALL not resume a pair paused on its own, and resuming a pair SHALL not resume all pairs. Resuming a scope that is not paused SHALL change nothing.

#### Scenario: Resume one pair
- **WHEN** BTC to ETH is paused and an operator resumes it
- **THEN** the answer is 204, and BTC to ETH is no longer listed as paused

#### Scenario: All and one pair are separate
- **WHEN** all pairs and BTC to ETH are both paused, and an operator resumes all pairs
- **THEN** BTC to ETH is still paused, and creation of ETH to BTC is allowed again

#### Scenario: Resume a pair while all pairs are paused
- **WHEN** all pairs are paused and an operator resumes BTC to ETH
- **THEN** all pairs are still paused, and creation of BTC to ETH is still refused

#### Scenario: Pause after resume
- **WHEN** BTC to ETH was paused, resumed and is paused again by `ops-bob`
- **THEN** it is listed as paused by `ops-bob` with his reason and the time of the second pause

#### Scenario: Resume what is not paused
- **WHEN** an operator resumes a pair that was never paused
- **THEN** the answer is 204, and nothing is listed or recorded

### Requirement: Operators can list what is paused
`GET /ops/v1/creation-pauses` SHALL answer 200 with a page of the scopes paused now, each with its `send` and `receive` (both absent for all pairs), the operator who paused it, the reason and the time, all pairs first and then the pairs by reference (`BTC-ETH` before `ETH-BTC`). `page` counts from 0 and `size` is 1 to 100, 20 by default (Architecture standard); a page or size out of bounds SHALL be refused with 400.

#### Scenario: Nothing paused
- **WHEN** nothing is paused
- **THEN** the answer is 200 with an empty page of size 20 and a total of 0

#### Scenario: Several paused
- **WHEN** all pairs, ETH to BTC and BTC to ETH are paused
- **THEN** the list holds all pairs first, then BTC to ETH, then ETH to BTC

#### Scenario: One page at a time
- **WHEN** all pairs, ETH to BTC and BTC to ETH are paused and an operator reads page 1 of size 2
- **THEN** the page holds ETH to BTC, with a total of 3 in 2 pages

#### Scenario: Page out of bounds
- **WHEN** an operator reads the list with a size of 0 or 101, a negative page, or a page past 21474836
- **THEN** the answer is 400 with error code `CSW-EXC-0001`

### Requirement: Creation is refused while its pair is paused
Creating an Exchange SHALL be refused with 409 and error code `CSW-EXC-0021` when all pairs or its own pair are paused, with a message that creation is paused for that pair. The refusal SHALL come before the Estimate is made or any other service is asked, and SHALL take no Deposit Address. A replay of a creation that already made its Exchange SHALL still answer that Exchange.

#### Scenario: Pair paused
- **WHEN** BTC to ETH is paused and a Guest creates an Exchange of BTC to ETH
- **THEN** the answer is 409 with error code `CSW-EXC-0021` and the message `Creation of new Exchanges is paused for BTC to ETH; try again later`, no Exchange is created, and venue-service, custody-service and compliance-service are not asked

#### Scenario: All pairs paused
- **WHEN** all pairs are paused and a Guest creates an Exchange of any pair
- **THEN** the answer is 409 with error code `CSW-EXC-0021`

#### Scenario: Another pair still open
- **WHEN** BTC to ETH is paused and a Guest creates an Exchange of ETH to BTC
- **THEN** the Exchange is created

#### Scenario: Resumed
- **WHEN** BTC to ETH was paused and is resumed, and a Guest creates an Exchange of BTC to ETH
- **THEN** the Exchange is created

#### Scenario: Replay while paused
- **WHEN** a Guest created an Exchange of BTC to ETH, the pair is then paused, and the Guest retries the creation with the same `Idempotency-Key` and payload
- **THEN** the answer is 200 with the same Exchange

#### Scenario: Retry after a paused creation
- **WHEN** a creation was refused because its pair was paused, the pair is resumed, and the Guest retries with the same `Idempotency-Key` and payload
- **THEN** the Exchange is created

### Requirement: Open Exchanges carry on while creation is paused
A pause SHALL only refuse new creations: Exchanges already created SHALL be read, and SHALL move through their lifecycle, as if nothing were paused.

#### Scenario: Read while paused
- **WHEN** an Exchange of BTC to ETH exists and BTC to ETH is then paused
- **THEN** reading the Exchange by its Exchange ID answers 200 with the Exchange, unchanged

### Requirement: Concurrent changes to one scope are refused, not lost
When two operators change the same scope at the same moment, one change SHALL be kept with its operator action, and the other SHALL be refused with 409 and error code `CSW-EXC-0022`, recording nothing; the operator may send it again.

#### Scenario: Two first pauses at once
- **WHEN** two operators pause a pair that was never paused at the same moment
- **THEN** one answer is 204 and the other is 204 or 409 with error code `CSW-EXC-0022`, the pair is paused once, and one operator action is recorded
