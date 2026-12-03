# Tasks

## 1. Shared classification of a failed compliance-service call

- [x] 1.1 Move `ComplianceServiceRecordAdapter.translate` and `SERVICE` into a package-private `ComplianceServiceFailures` in `infrastructure.client.compliance`, used by `ComplianceServiceRecordAdapter`; verify `ComplianceServiceRecordAdapterIntegrationTest` still passes unchanged

## 2. Screening answers that cannot be used are unavailable, and retried

- [x] 2.1 Add to `RecipientScreeningStubDefinition` / `ComplianceServiceStubs` what the tests need: a raw body for one request (`stubScreeningBody`), a 503-once-then-decision scenario (`stubScreeningFailingOnceThen`), and an answer without a decision for any Exchange (`stubScreeningWithoutADecisionForAnyExchange`); add a screening answer without a decision as a JSON string fixture in `ComplianceServiceFixtures`
- [x] 2.2 Write failing tests in `ComplianceServiceScreeningAdapterIntegrationTest`: a 200 without a decision, and a 200 or a 300 that is not JSON, are `DependencyUnavailableException` tried three times; a 500 is tried three times; a 503 then proceed answers proceed after two calls; a decision about another Exchange is `DependencyRefusedException` ("a decision about another Exchange") tried once; a 400 is tried once
- [x] 2.3 Make `ComplianceServiceScreeningAdapter.screen` use `ComplianceServiceFailures.translate`, check the answer as design.md says, and carry the read `@Retryable`; verify the tests of 2.2 pass
- [x] 2.4 Write a test in `GuestExchangeControllerIntegrationTest` that a screening answer without a decision answers 503 `CSW-EXC-0020` `Service Unavailable` with no Deposit Address asked for, and that a decision about another Exchange answers a sanitised 500 `CSW-EXC-0500`; verify both pass
- [x] 2.5 Update the comments on `DependencyRefusedException`, `DependencyUnavailableException` (if needed) and `ExchangeConfiguration` to say creation's screening now answers an unusable answer 503 and is retried; correct the learnings.md entry (#102/#36) that says the creation adapter still answers 500; verify with `grep -rn "only creation's screening\|still answers an unusable answer 500" exchange-service docs` finding nothing

## 3. Checks

- [x] 3.1 Run `make check-changed` and verify it exits 0
