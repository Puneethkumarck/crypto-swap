## MODIFIED Requirements

### Requirement: Other services unavailable at creation
When custody-service or compliance-service cannot be reached, times out, answers 5xx, or reports its own vendor unavailable, creation SHALL answer 503 with `CSW-EXC-0020`. The body SHALL name no service and carry no downstream text (ADR-0019, #80). When custody-service refuses the Deposit Address assignment with 409 `CSW-CUS-0002` because the send Asset's pool is empty, creation SHALL answer 409 with `CSW-EXC-0029` and the message `No Deposit Address for <Asset> is free right now; try again later`, logged at INFO, and no Exchange SHALL be left behind (#46). When either service answers any other 4xx, creation SHALL answer a sanitised 500 with `CSW-EXC-0500`, logged at ERROR. Creation SHALL answer within the configured creation budget (`application.exchange.creation-timeout`, 15 seconds by default), and with 503 `CSW-EXC-0020` past it. The budget SHALL be below `exchange-service-client`'s read timeout, so a caller gets the 503 and not its own timeout. `exchange-service-client` SHALL turn the 503 `CSW-EXC-0020` into an exception the caller may retry, and SHALL send the caller's client address as `X-Client-IP` with each creation.

#### Scenario: custody-service unreachable
- **WHEN** custody-service resets the connection on the address validation
- **THEN** the answer is 503 with `CSW-EXC-0020` and the message `Service Unavailable`, and no Exchange exists

#### Scenario: compliance-service failing
- **WHEN** compliance-service answers 500 to the screening
- **THEN** the answer is 503 with `CSW-EXC-0020`, and no Deposit Address is asked for

#### Scenario: Deposit Address pool empty
- **WHEN** custody-service answers 409 with `CSW-CUS-0002` to the BTC Deposit Address assignment
- **THEN** the answer is 409 with `CSW-EXC-0029` and the message `No Deposit Address for BTC is free right now; try again later`, and no Exchange exists

#### Scenario: Pool empty, then a retry
- **WHEN** a creation was refused with `CSW-EXC-0029`, the pool then has a free address, and the Guest retries with the same `Idempotency-Key` and payload
- **THEN** the Exchange is created

#### Scenario: Deposit Address refused
- **WHEN** custody-service answers the Deposit Address assignment with a 409 carrying another code, a 409 with no readable body, or 422 `CSW-CUS-0003`
- **THEN** the answer is a sanitised 500 with `CSW-EXC-0500`, and no Exchange exists

#### Scenario: Slow dependency through the client
- **WHEN** a dependency answers creation later than the creation budget
- **THEN** `exchange-service-client`'s caller gets the retryable unavailable exception before its own read timeout

#### Scenario: Client sends the client address
- **WHEN** a caller creates an Exchange through `exchange-service-client` with the client address `198.51.100.4`
- **THEN** the request carries `X-Client-IP: 198.51.100.4` beside its `Idempotency-Key`
