# Tasks

## 1. Domain: the close from CONFIRMING

- [x] 1.1 `ExtraDepositTest`: a `CONFIRMING` record takes a close order only when the cooldown has ended (no pending order, not dropped), refuses it otherwise with `ExtraDepositNotActionableException`, and its carry-out moves it to `CLOSED` with no event; `closedWhileConfirming()` is true after it; `restartsTheCooldown()` is false for a `COOLDOWN` record closed while confirming; `isReturnable()` is false for any closed record. Then add `CONFIRMING → CLOSED` and the predicates. Verify: the test class passes.
- [x] 1.2 `ExchangeExtraDepositTest`: `orderExtraDeposit(depositId, order, now)` admits the close after the cooldown's end (released or not) and refuses it before the end and with no cooldown; the Workflow's due steps close the record, release a held address once, publish the Status change for the last open `IRREGULAR` record, and do not move the cooldown's end; `extraDepositStep` is `SETTLED` for it. Update every caller of `orderExtraDeposit`. Verify: the test class passes.

## 2. Domain: the late confirmation and the drop

- [x] 2.1 `ExtraDepositTest`: `reportedSteps` reopens a `CLOSED` record closed while confirming when the report reaches its confirmations (`DEPOSIT_POSTING_TRIGGERED`, confirmations raised, Posting request under `…:DEPOSIT:1`), and returns nothing for fewer confirmations, a repeat, or a record closed after its Posting; `droppedSteps` moves a record closed while confirming to `DROPPED`, a reopened `DEPOSIT_POSTING_FAILED` to `DROPPED`, and records only `droppedAt` on a reopened `DEPOSIT_POSTING_TRIGGERED` or `_COMPLETED`; `postedSteps` of a refused deposit Posting on a reopened, dropped record ends in `DROPPED`; a reopened record offers a retry while awaiting and once refused (`…:DEPOSIT:2`), refuses a return and a close, and `laterDepositState` is empty for a closed record. Then add `CLOSED → DEPOSIT_POSTING_TRIGGERED` and `CLOSED → DROPPED` and the steps. Verify: the test class passes.
- [x] 2.2 `ExchangeExtraDepositTest`: a late confirmation on the Exchange publishes the Posting request and no `ExtraDepositChanged`, no Status change and no hold or release; a drop after a close while confirming publishes nothing but changes the record. Verify: the test class passes.

## 3. Handlers and logs

- [ ] 3.1 `ExchangeCommandHandlerTest`: `recordDeposit` of a late confirmation saves and publishes the Posting request once (`shouldWriteNothing…` for the report applied again); `applyExtraDepositPosting` moves a reopened record to `DEPOSIT_POSTING_COMPLETED` or `_FAILED`; `dropExtraDeposit` of a record closed while confirming saves `DROPPED` and publishes nothing. Then log the reopen at ERROR in `recordDeposit` and split the drop log by outcome. Verify: the test class passes.
- [ ] 3.2 `ExchangeOperatorCommandHandlerTest`: a close of a `CONFIRMING` record before the cooldown's end throws before anything is saved, published or audited; a retry of a reopened `DEPOSIT_POSTING_FAILED` record is carried out in the request under `…:DEPOSIT:2`. Verify: the test class passes.
- [ ] 3.3 `ExtraDepositResultsTest`: a `…:DEPOSIT:1` result for a reopened record goes to `applyExtraDepositPosting`, not to the Workflow. Verify: the test class passes.

## 4. Routes and business tests

- [ ] 4.1 `ExtraDepositControllerIntegrationTest`: the close of a `CONFIRMING` record answers 200 after the cooldown's end and 409 `CSW-EXC-0040` before it, and a return or close of a reopened record answers 409. Verify: run the class with `--tests`.
- [ ] 4.2 `ExtraDepositBusinessTest`: a close then a late confirmation (one release at the close, one `…:DEPOSIT:1` request, `DEPOSIT_POSTING_COMPLETED` after `POSTED`, no second release), and a close then a drop (`DROPPED`, no Posting request). Verify: run the class with `--tests`.

## 5. Docs

- [ ] 5.1 Add the close from `CONFIRMING`, the reopen and its drops to the exchange-service row of `docs/agents/harness.md`. Verify: `grep -n "closed while confirming" docs/agents/harness.md`.
