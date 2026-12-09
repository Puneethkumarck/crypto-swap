# Proposal

## Why

exchange-service's `businessTest` is the critical path of `make check` (#143). Ten of its classes show that no further record follows an action by reading a topic for a fixed `QUIET` of 5 s: 43 topic reads and one Postmark wait, in 35 tests (the issue counted 37 in eight classes). That is 220 s of waiting. Most of it proves nothing a shorter, observed wait could not prove. A shorter fixed wait would fail silently: the test would pass and miss a late record.

## What Changes

- A business test proves silence from a **settled** Exchange instead of a fixed wait. An Exchange is settled when all of these hold, twice in a row with nothing moved between the two passes:
  - exchange-service's consumer groups have read every record on the topics they consume;
  - the Exchange's Workflow is closed, or it has no pending Workflow task, no pending Activity and no timer due within the old 5 s;
  - the outbox holds no record still to relay.
- After the Exchange is settled, a topic is read up to its end offsets, so every record already published is seen.
- A test that read two topics waits once, not twice.
- Every class's `QUIET` constant goes. `KafkaTestTopic.readFor(…, Duration)` stays for the one wait that is not a quiet wait (`DepositAddressCooldownBusinessTest`'s `TWICE_THE_COOLDOWN`). The Postmark wait in `ExchangeRefundBusinessTest` checks Postmark once the Exchange is settled.
- Each changed wait is shown to fail with a late extra record: a temporary, uncommitted change to the service that publishes the record 2 to 3 s after the end state. One violation is run for each way a record reaches a topic: a redelivered inbound record, an Activity, a timer, and a slow outbox relay. The pull request lists which violation covers which tests.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `build-harness`: adds the requirement that a business test proves "no further record" from a settled Exchange, read to the topic's end, not from a fixed quiet period.

## Impact

- exchange-service `src/business-test` (the ten classes, `ExchangeBusinessTestHelper`) and `src/testFixtures` (`KafkaTestTopic`). No production code, contract or dependency changes.
- The settled check reads exchange-service's own state: its outbox table through `JdbcTemplate` (as `CreationPauseBusinessTest` and other services' business tests already do), its consumer offsets through a Kafka `AdminClient`, and its Workflow through the `WorkflowClient` the helper already uses.
- Expected gain: up to about 4.5 s per changed wait, and about 2 s where a Workflow timer of 3 s (`deposit-address-cooldown`) is still running. The issue's `make check GRADLE_ARGS="--rerun-tasks --profile"` before (run on `origin/main` at the start of this issue) and after (the gate) give the measured `businessTest` time.
