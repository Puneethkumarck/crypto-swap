# Tasks

## 1. Settled check and read to the end

- [x] 1.1 Add `KafkaTestTopic.readToEnd(matching)`, which reads every partition up to its end offset. Verify by converting `ExchangeRefundBusinessTest.shouldAskForTheRefundPostingOnceWhenTheResultIsRedelivered` and running it alone with `--tests`.
- [x] 1.2 Add `SettledExchange` (consumer lag of `exchange-service` and `exchange-service-notifier`, Workflow state with open timers due within 5 s, outbox rows still to relay, two equal idle snapshots at least 200 ms apart, a failure naming the condition after `PATIENCE`) owned by each test class beside its topics and closed after each test. Verify with the converted test from 1.1, and with a run where the Exchange cannot settle, which fails with the named condition.

## 2. Convert every quiet wait

- [x] 2.1 Convert `ExchangeRefundBusinessTest`, including the Postmark wait, and run the class alone with `--tests`.
- [x] 2.2 Convert `ExchangeDepositScreeningBusinessTest`, `ExchangeSweepBusinessTest` and `ExchangeConversionBusinessTest`, and run the three in one call with `--tests`.
- [x] 2.3 Convert `ExchangePayoutBusinessTest`, `ExchangeApprovalBusinessTest`, `ExchangeDepositBusinessTest` and `ExchangeDepositDropBusinessTest`, and run the four in one call with `--tests`.
- [x] 2.4 Convert `HoldingWalletBusinessTest` and `DepositAddressCooldownBusinessTest`, whose short timers the settled check must wait out, and run them in one call with `--tests`.
- [x] 2.5 Remove every `QUIET` constant. `readFor(…, Duration)` stays for `DepositAddressCooldownBusinessTest`'s `TWICE_THE_COOLDOWN`, which proves a restarted cooldown and is not a quiet wait. Verify by `grep -rn "QUIET" exchange-service/exchange-service/src/business-test` finding none, and with `make fast`.

## 3. Prove it with late violations

- [x] 3.1 Apply each temporary violation from design decision 6 in turn (Activity, timer, redelivery, slow relay) and run the tests whose topic it reaches. Each run must fail. Record violation to tests and the failing assertion for the pull request. Revert each before the next, and verify with `git status` that `src/main` is unchanged.

## 4. Documentation

- [x] 4.1 Add to `docs/agents/harness.md`, under what the checks expect of tests or the business-test notes, that an exchange-service business test proves "no further record" with `SettledExchange.await` and `KafkaTestTopic.readToEnd`, not a fixed wait. Verify that the line names both.
