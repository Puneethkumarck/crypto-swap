# Tasks

Test-first throughout: each task's tests are written red, then the code. Tests follow the Testing standard as `docs/agents/learnings.md` spells it out (one call under `// when`, whole objects compared, `@Nested` groups in the existing `{ClassUnderTest}Test`, fixtures in `testFixtures`, `never()` with real arguments).

## 1. Decision record

- [x] 1.1 Write `docs/adr/0029-the-deposit-address-release-asks-for-no-result.md` (context, what it means, the conditions of the exemption, considered options, consequences: `releasedAt` means requested), add a note under ADR-0024's Consequences pointing to it, and sharpen the learnings entry that says every request is a triplet (`grep -n "triplet" docs/agents/learnings.md`) to name ADR-0029; verify with `grep -rn "0029" docs/`.

## 2. Configuration

- [x] 2.1 Add the `AddressCooldown(Duration)` value object refusing a duration that is not positive, with its own `AddressCooldownTest` (positive, zero, negative); verify the test passes.
- [x] 2.2 Add `depositAddressCooldown` to `ExchangeProperties` (with its comment), `application.exchange.deposit-address-cooldown: ${EXCHANGE_DEPOSIT_ADDRESS_COOLDOWN:P7D}` to `application.yml`, the bean in the configuration that builds `LateDepositWindow`, and properties tests beside the late-deposit window's: 7 days by default, start-up refused for `PT0S`; set the property wherever a test builds `ExchangeProperties` (`grep -rln "lateDepositWindow\|late-deposit-window" exchange-service/exchange-service/src`); verify those tests pass.

## 3. Domain

- [x] 3.1 Add the `DepositAddressCooldown` value object (`endsAt`, nullable `releasedAt`, `heldBy`, `heldAt`; never both released and held) with `DepositAddressCooldownTest`, and the nullable `depositAddressCooldown` field on `Exchange`, with fixtures for a Finished, a Refunded and an Expired Exchange in its cooldown in `ExchangeFixtures` or the lifecycle fixtures (`PayoutFixtures`, `RefundFixtures`); verify the tests pass.
- [x] 3.2 Add `Exchange.startCooldown`, `releaseAddress` and `holdAddress` with their guards (design.md) and the `DepositAddressReleaseRequested` event; test each method in `ExchangeTest` (or a `@Nested` group of the class that tests the Exchange's other transitions): from `PAYOUT_POSTING_COMPLETED`, `PAYOUT_POSTING_FAILED`, `REFUND_POSTING_COMPLETED`, `REFUND_POSTING_FAILED`, `EXPIRED` past its late-deposit deadline, refused in `SWEEP_TRIGGERED` and in `EXPIRED` before that deadline; release refused before `endsAt`, when held and with no cooldown; hold refused with no cooldown and once released; whole `ExchangeChangeResult`s compared; verify the tests pass.

## 4. Persistence

- [x] 4.1 Add Flyway migration `V16__33_add_exchange_deposit_address_cooldown.sql` (a nullable JSON column, with its comment), `DepositAddressCooldownJson` with times as ISO-8601 strings, the entity field and the mapper; round-trip a cooldown with odd microseconds, a released one and a held one in `ExchangeRepositoryAdapterIntegrationTest`; verify the integration test passes.

## 5. Handler

- [x] 5.1 Add `ExchangeCommandHandler.startCooldown`, `releaseAddress` and `holdAddress` (design.md) with tests in `ExchangeCommandHandlerTest` as a `@Nested` `CooldownTests` group: each writes and publishes as specified, each has a `shouldWriteNothing...` test for a re-run (start answers the recorded end a day later; release publishes once; a hold of the same or another transfer after a hold changes nothing), the hold's ERROR line is asserted to carry the Exchange ID and transfer ID and no address; verify the tests pass.
- [x] 5.2 Map `DepositAddressReleaseRequested` in `OutboxEventPublisher` and `ExchangeEventMapper.toReleaseCommand` to `ReleaseDepositAddressCommand`, keyed by the Exchange ID, route `ReleaseDepositAddressCommand` to `custody.deposit-address-releases.v1` in `application.yml`, and add `CustodyApiFixtures.releaseDepositAddressCommand(UUID)` to custody-service-api's `testFixtures`; test the mapper in `ExchangeEventMapperTest`, the publisher in `OutboxEventPublisherTest`, and the route through the binder in the outbox's integration test (the record arrives on the topic with the Exchange ID as key); verify the tests pass.

## 6. Workflow

- [ ] 6.1 Add `CooldownActivities` and `CooldownActivitiesImpl` (delegating to the handler) with a unit test of the delegation, and register them on the worker in `TemporalConfiguration`; verify the test and the worker's integration test pass.
- [ ] 6.2 Replace the reports procedure after confirmation with one that also keeps `laterTransfers` (design.md), started after confirmation and when an Expired Exchange's window ends; add `coolDown` and call it after `postPayout`, after the refund Posting's result, and where the late-deposit window ends; test in `ExchangeWorkflowImplTest` on the time-skipping environment, as `@Nested` groups: cooldown from `POSTED` and from `REFUSED` payout Postings, from the refund Posting, from the window's end; release at the end and not at 6 days 23 hours; no cooldown after each operator stop and while waiting for a Refund Address; a new transfer during the cooldown holds at once and the Workflow completes; one seen during the payout holds as soon as the cooldown starts; a report of the Exchange's own transfer is ignored; a later transfer dropped before the cooldown does not hold; a late deposit past the window is not recorded as the Exchange's deposit; stub and signal every wait each path reaches; verify with `timeout` on the test class that every test passes and none hangs.
- [ ] 6.3 Update the Workflow's header comment and the `LateDepositWindow` comment that names #33, and remove the `TODO(#33)`; verify `grep -rn "TODO(#33)" exchange-service` prints nothing.

## 7. Business tests and docs

- [ ] 7.1 Add `DepositAddressCooldownBusinessTest` with short windows and cooldown: an Expired Exchange's release is published on `custody.deposit-address-releases.v1` keyed by its Exchange ID; a Finished Exchange's release is published after its payout Posting is recorded, with no Status change after Finished (reuse or move the payout steps into `ExchangeBusinessTestHelper`); a deposit notification of a new transfer during the cooldown leaves no release within twice the cooldown and the public API unchanged; verify with `make check-changed`.
- [ ] 7.2 Rewrite the exchange-service row of `docs/agents/harness.md`'s Layout table for the cooldown, the release topic and `EXCHANGE_DEPOSIT_ADDRESS_COOLDOWN` (`grep -n "late-deposit" docs/agents/harness.md`), and check `CONTEXT.md` needs no new term; verify by reading the row.
- [ ] 7.3 Before the review, check the diff against the learnings: `awk 'length > 120'` over the changed `.java` files, every new `testFixtures` method has a caller, each handler method has its run-twice test, each spec scenario has a test named in a task; then `make fast` in the foreground and `make check-changed`; verify both exit 0.

## Workflow follow-up

- Review with fresh agents, record learnings, archive the change, open the pull request (step 4 to 7 of `/issue-to-pr`).
- The pull request waits for a human: custody-service-api's `testFixtures` changes (step 8.3).
- In the pull request, list the one-off release of addresses held by Exchanges that ended before the deploy (design.md, Migration Plan).
