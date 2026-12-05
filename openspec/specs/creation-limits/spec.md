# creation-limits Specification

## Purpose

Limits how many Exchanges one IP address can create, by a rate limit and by a cap on Exchanges waiting for a deposit, so that a script cannot exhaust the Deposit Address pool. The address comes only from the header the ingress sets, and only a keyed hash of it is stored (ADR-0027).

## Requirements

### Requirement: The Guest's address comes only from the header the ingress sets
exchange-service SHALL take the address of a Guest who creates an Exchange from the `X-Client-IP` header only, which the ingress strips from the client's request and sets to the address it accepted the connection from (ADR-0027). It SHALL NOT read `X-Forwarded-For`, `Forwarded` or the connection's remote address. The header SHALL hold exactly one IPv4 or IPv6 address literal, which SHALL be read without any name lookup. An IPv4-mapped IPv6 address SHALL count as its IPv4 address. A creation with no `X-Client-IP` header, or with a value that is not one address literal, SHALL be refused with 400 `CSW-EXC-0001` before the idempotency key is bound or any other service is asked. The answer and the log line SHALL NOT repeat the header's value.

#### Scenario: Header missing
- **WHEN** a Guest creates an Exchange with a valid request and no `X-Client-IP` header
- **THEN** the answer is 400 with `CSW-EXC-0001`, no other service is called and nothing is recorded

#### Scenario: X-Forwarded-For ignored
- **WHEN** a creation carries `X-Forwarded-For: 203.0.113.7` and no `X-Client-IP`
- **THEN** the answer is 400 with `CSW-EXC-0001`

#### Scenario: X-Forwarded-For does not change the key
- **WHEN** the IP key's rate limit is reached for `X-Client-IP: 198.51.100.4`, and a further creation carries the same `X-Client-IP` and a different `X-Forwarded-For` value
- **THEN** that creation is refused for the rate limit as well

#### Scenario: Not an address
- **WHEN** a creation carries `X-Client-IP: example.com`, `198.51.100.4, 203.0.113.7`, `999.1.1.1` or an empty value
- **THEN** the answer is 400 with `CSW-EXC-0001`, no name is looked up, and neither the answer body nor the log holds the value

#### Scenario: IPv4-mapped address
- **WHEN** one creation carries `X-Client-IP: 198.51.100.4` and another `X-Client-IP: ::ffff:198.51.100.4`
- **THEN** both count against the same IP key

### Requirement: Only a keyed hash of the address is stored
The IP key SHALL be the lowercase hex HMAC-SHA256, under a secret from configuration, of the IPv4 address's 4 bytes or of the first 8 bytes (the /64 prefix) of an IPv6 address. exchange-service SHALL NOT start without a secret of at least 32 characters. The address itself SHALL NOT be stored. Neither the address nor the IP key SHALL be logged, sent in an event, message or Workflow input, returned in a guest or Ops Console answer, or selected by the Ops Console's search view.

#### Scenario: Same /64, same key
- **WHEN** creations carry `X-Client-IP: 2001:db8:1:2::1` and `2001:db8:1:2:ffff::9`
- **THEN** both count against the same IP key

#### Scenario: Another /64, another key
- **WHEN** creations carry `X-Client-IP: 2001:db8:1:2::1` and `2001:db8:1:3::1`
- **THEN** they count against different IP keys

#### Scenario: The key depends on the secret
- **WHEN** the same address is hashed under two different secrets
- **THEN** the two IP keys differ, and neither is the plain SHA-256 of the address

#### Scenario: Nothing holds the address
- **WHEN** an Exchange is created from `X-Client-IP: 198.51.100.4`
- **THEN** no database column holds `198.51.100.4`, the Exchange's creation event and the guest and Ops Console answers hold neither the address nor its IP key, and no log line of the creation holds either

#### Scenario: Secret too short
- **WHEN** exchange-service starts with an IP key secret shorter than 32 characters, or none
- **THEN** it fails to start

### Requirement: Creation attempts are limited per IP key in a window
Each creation that is not a replay and is not refused by a pause SHALL be recorded as an attempt with its IP key and the time, from the service's clock, and committed before it is counted. When the attempts recorded for the key within the configured window (`application.creation-limits.rate.window`, 1 hour by default) number more than the configured maximum (`application.creation-limits.rate.max-attempts`, 10 by default), with this one included, the creation SHALL be refused with 409 `CSW-EXC-0027` and the message `Too many Exchanges were started from your connection recently; try again later`. Refused attempts SHALL count too, of every kind. A replay answered from an Exchange already created SHALL NOT be an attempt. The limit SHALL hold across instances and under concurrent requests: concurrent attempts SHALL never let more than the maximum through within one window, although they may refuse one that a strict order would have let through. The refusal SHALL come before the Estimate is made or any other service is asked. No Exchange SHALL be created.

#### Scenario: Over the rate limit
- **WHEN** the maximum is 3 in 1 hour, and a fourth creation comes from one address within the hour
- **THEN** the fourth answer is 409 with `CSW-EXC-0027`, no Exchange is created, and venue-service, custody-service and compliance-service are not asked

#### Scenario: The window passes
- **WHEN** the maximum is 3 in 1 hour, three creations came from one address, and the clock moves past an hour after them
- **THEN** a creation from that address is admitted

#### Scenario: Another address is not limited
- **WHEN** one address is over the rate limit
- **THEN** a creation from another address is admitted

#### Scenario: Refused attempts count
- **WHEN** the maximum is 3, and three creations from one address are refused for an invalid Recipient Address
- **THEN** a fourth creation from that address is refused with `CSW-EXC-0027`

#### Scenario: A replay is not an attempt
- **WHEN** a Guest created an Exchange and repeats the request with the same `Idempotency-Key` and payload, more times than the maximum
- **THEN** each repeat answers 200 with the same Exchange

#### Scenario: Paused creation is not an attempt
- **WHEN** a pair is paused and a creation of it is refused with `CSW-EXC-0021`
- **THEN** no attempt is recorded for its IP key

#### Scenario: Concurrent attempts
- **WHEN** the maximum is 3 and ten attempts for one IP key are checked at the same time
- **THEN** at most three are admitted

### Requirement: Exchanges waiting for a deposit are capped per IP key
An Exchange SHALL carry the IP key of the creation that made it until its first deposit is recorded or it expires, whichever comes first; then the key SHALL be cleared from it for good. An Exchange that a dropped deposit returns to Waiting SHALL NOT carry the key again. A creation SHALL be refused with 409 `CSW-EXC-0028` and the message `Too many Exchanges started from your connection are waiting for a deposit; send a deposit to one of them or wait for them to expire` when the number of Exchanges carrying its IP key has reached the configured cap (`application.creation-limits.max-open-unfunded`, 3 by default). The check SHALL come after the rate limit's, and before the Estimate is made or any other service is asked. A creation still in flight is not yet an Exchange and SHALL NOT count; the rate limit bounds how many there can be.

#### Scenario: Cap reached
- **WHEN** the cap is 2 and two Exchanges created from one address are in Waiting
- **THEN** a third creation from that address is refused with 409 `CSW-EXC-0028`, no Exchange is created, and no other service is asked

#### Scenario: A funded Exchange no longer counts
- **WHEN** the cap is 2, two Exchanges created from one address are in Waiting, and a deposit is recorded for one of them
- **THEN** that Exchange no longer carries the IP key, and a creation from that address is admitted

#### Scenario: An expired Exchange no longer counts
- **WHEN** the cap is 2, two Exchanges created from one address are in Waiting, and one of them expires
- **THEN** that Exchange no longer carries the IP key, and a creation from that address is admitted

#### Scenario: Dropped deposit
- **WHEN** an Exchange's deposit is dropped and it returns to Waiting
- **THEN** it still carries no IP key

#### Scenario: Created Exchange carries the key
- **WHEN** an Exchange is created
- **THEN** its record carries the IP key of the creation's address

### Requirement: Attempt records are deleted once past the window
A scheduled job, run on one instance at a time (ShedLock), SHALL delete the attempt records older than the rate limit's window, at the configured interval (`application.schedule.creation-attempt-cleanup`). It SHALL be switched off in the test profiles.

#### Scenario: Old attempts deleted
- **WHEN** the job runs, with one attempt recorded two hours ago and one ten minutes ago, and the window is 1 hour
- **THEN** the older record is deleted and the newer one is kept
