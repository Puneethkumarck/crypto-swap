# Tasks

## 1. Domain: the Expired Stage

- [x] 1.1 Add Stage `EXPIRED` (Status `EXPIRED`) and the transitions `AWAITING_DEPOSIT → EXPIRED` and `EXPIRED → DEPOSIT_CONFIRMING`, both publishing the Status, test-first: extend the Stage-to-Status and transition tests in `ExchangeTest` and see them fail, then pass
- [x] 1.2 Add `LateDepositWindow` (refuses a non-positive duration) and `Exchange.expire(clock)` and `Exchange.lateDepositDeadline(window)`, with `fitOf` and `depositProgress` arms for `EXPIRED` and a late deposit moving `EXPIRED` to `DEPOSIT_CONFIRMING`; verify with new `ExchangeTest` cases (`WhenExpired`, `LateDepositWindowTests`)
- [x] 1.3 Add `ExchangeCommandHandler.expire(exchangeId)`: one transaction, saves and publishes once when Waiting, changes nothing otherwise, returns the window end; verify with `ExchangeCommandHandlerTest` cases (expire, run twice, not Waiting, unknown Exchange)

## 2. Configuration

- [x] 2.1 Add `application.exchange.late-deposit-window` (`EXCHANGE_LATE_DEPOSIT_WINDOW`, default `P7D`) to `ExchangeProperties`, `application.yml` and a `LateDepositWindow` bean; verify the default and a refused `PT0S` with an integration test beside `DepositConfirmationsPropertiesIntegrationTest`

## 3. Workflow

- [x] 3.1 Add `Instant expire(UUID)` to `DepositActivities` and `DepositActivitiesImpl`; verify with `DepositActivitiesImplTest`
- [x] 3.2 Rework `ExchangeWorkflowImpl`'s loop: expire at the deadline, then wait to the window end, complete when it ends (`TODO(#33)`), apply a queued deposit before expiring; update `ExchangeWorkflowImplTest` (expiry at the deadline, lagging start, passed deadline, window open and ended, deposit in the window) and see the new cases fail first
- [x] 3.3 Add the race test on the time-skipping environment with an Activities fake over the real `ExchangeCommandHandler` and an in-memory repository: a deposit a second before the deadline, one while the expiry runs, and one a second after the deadline each end in Confirming with the deposit recorded once

## 4. Business test

- [ ] 4.1 Add `ExchangeExpiryBusinessTest` with a deposit window of a few seconds: the API answers Expired and the Status topic carries Expired; a deposit then gives Confirming and a Confirming record after the Expired one

## 5. Website

- [x] 5.1 Show Expired with the notice and the "Start a new Exchange" link to `/?send=<send>&receive=<receive>` in `ExchangeStatus`, test-first in `ExchangeStatus.test.tsx` (Expired, not Expired, Expired then Confirming)

## 6. Docs and gate

- [ ] 6.1 Update the exchange-service and website rows of `docs/agents/harness.md`, and remove the `#29` to-dos and "#29 adds" comments in code; verify with `grep -rn "#29" exchange-service website/src`
- [ ] 6.2 Run `make check` and verify it exits 0

## Workflow follow-up

- Review, learnings, archive and pull request are later steps of `/issue-to-pr`.
