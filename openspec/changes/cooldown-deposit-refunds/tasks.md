## 1. Domain

- [x] 1.1 `ExtraDeposit.Kind` (`IRREGULAR`, `COOLDOWN`) fixed at first sight; `countsAsOpen()` only for `IRREGULAR`; `keepsTheAddress()` for any unsettled record not below the minimum. `Exchange.openExtraDeposits()` keeps its meaning (overlay); the hold, `firstOpenExtraDeposit` and `canReleaseHeldAddress` use records keeping the address. Verify: `ExtraDepositTest`, `ExchangeExtraDepositTest` (overlay untouched by a cooldown record, hold at the end).
- [x] 1.2 `Exchange.fitOf` answers `COOLDOWN_DEPOSIT` for a same-Asset transfer once the own Status is Finished or Refunded, or Expired with the cooldown started; `KEEPS_THE_ADDRESS` is gone; `depositSteps` opens a `COOLDOWN` record. Verify: `ExchangeExtraDepositTest` classification cases, Expired inside the window still `FITS`.
- [x] 1.3 Cooldown states `SCREENING_TRIGGERED`, `SCREENING_COMPLETED`, `SCREENING_HELD`, `REFUND_ADDRESS_MISSING`, `REFUND_UNAVAILABLE`; screening step `SCREENING` with wait kind `SCREENING`; the screening decision on the record; the refund order to the Refund Address with the fee withheld; drop reversal from the new states; orders refused while screening or held; retry after a screening timeout. Verify: `ExtraDepositTest` per transition, references within 64 characters.
- [x] 1.4 Restart: settling a `COOLDOWN` record moves the cooldown end; `ExtraDepositStep.releaseAt`; `Exchange.releaseAddressAfterCooldown` per Decision 7's table; `Exchange.releaseAddress` before the end answers no change. Verify: `ExchangeExtraDepositTest` for each row of the table.

## 2. Persistence and API

- [x] 2.1 Migration adding `kind` (default `IRREGULAR`) and `screening_decision` to `exchange_extra_deposit`; entity and mapper. Verify: `ExchangeEntityMapperTest`, `ExchangeRepositoryAdapterIntegrationTest` round trip of a cooldown record.
- [x] 2.2 `-api`: `OpsExtraDepositResponse.kind`, `ExtraDepositKind`, new `ExtraDepositStatus` values; ops mapper. Verify: `OpsExchangeMapperTest`.

## 3. Handlers and Activities

- [x] 3.1 `DepositNotifiedHandler` records `COOLDOWN_DEPOSIT` as `EXTRA_DEPOSIT`; `recordLaterDeposit` records it. Verify: `DepositNotifiedHandlerTest`, `ExchangeCommandHandlerTest`.
- [x] 3.2 `ExchangeCommandHandler`: next step with the fee, apply screening, release after the cooldown, release before the end writes nothing; the refund requester reads the fee outside the transaction. Verify: `ExchangeCommandHandlerTest`, a requester test, each run twice.
- [x] 3.3 Screening results with an `X` reference go to the record's Workflow (`ExtraDepositResults`). Verify: the screening consumer's handler test and integration test.

## 4. Workflow

- [x] 4.1 `ExtraDepositWorkflow.screeningResult`; wait timeout by kind; sleep until `releaseAt` then `releaseAddressAfterCooldown`; Activities `applyScreening` and `releaseAddressAfterCooldown`. Verify: `ExtraDepositWorkflowImplTest`.
- [x] 4.2 Record a cooldown refund history; both replay tests pass. Verify: `ExtraDepositWorkflowReplayTest`, `ExchangeWorkflowReplayTest`.

## 5. Business test and docs

- [x] 5.1 `CooldownDepositBusinessTest`: a second BTC deposit to a Finished Exchange is posted, screened, refunded less the fee to the Refund Address, the Status stays Finished, and the address is released after the restarted cooldown. Verify: run with `--tests`.
- [x] 5.2 ADR-0011, ADR-0024 and ADR-0029 refinement lines; CONTEXT.md **Cooldown deposit**. Verify: `grep` for `#168 refunds it` and `KEEPS_THE_ADDRESS` returns no stale hits.
