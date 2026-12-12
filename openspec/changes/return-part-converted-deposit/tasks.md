## 1. Domain

- [x] 1.1 `ExchangeRecoveryTest`: `RETURN` offered from `VENUE_ORDER_FAILED` after a part fill then a rejected order and after a stop at the cap with something sold; refused when nothing sold (not all failed), when a forward order has no result, and when sold but nothing to sell back; #40's every-order-failed return unchanged
- [x] 1.2 The part-converted order moves to `VENUE_SELL_BACK_TRIGGERED` with the sell-back numbered after the forward orders, or to `VENUE_RETURN_ADDRESS_MISSING` with no address (and an address there starts the sell-back); add the Stage change; `returnsConvertedDeposit()` from the forward orders; guest read `REFUNDING` with the swept amount
- [x] 1.3 `ExchangeSellBackTest`: the yield adds the unsold send Asset (less a forward leftover posted to `MARGIN`); #209's fully converted figures unchanged

## 2. Write-off

- [x] 2.1 `WriteOffTest`: a shortfall write-off refused, retried and then posted raises `ShortfallWriteOffSettled` posted under the same origin

## 3. Handler and Workflow

- [x] 3.1 `ExchangeCommandHandlerTest`: `carryOutRecovery` answers `SELL_BACK` for a `RETURN` on a part-converted Exchange in `VENUE_ORDER_FAILED` (also once carried out), `RETURN` otherwise
- [x] 3.2 `ExchangeWorkflowImplTest`: a `RETURN` after a part fill and a rejected order, and at the cap, runs the sell-back, write-off and withdrawal; the every-order-failed return unchanged; `convert()` handles the kind at the cap wait and at the end of a step
- [x] 3.3 Record the two new histories and run `ExchangeWorkflowReplayTest`; force the new branch once to confirm the old return histories fail, then revert

## 4. Integration and business tests

- [ ] 4.1 `RecoveryOrderControllerIntegrationTest`: `RETURN` on a part-converted Exchange answers 200 and is audited
- [ ] 4.2 `RecoveryBusinessTest`: a part-filled forward order, a rejected next order, the return with its shortfall written off through the Ops Console, then Refunded; `ExtraDepositBusinessTest` untouched
- [ ] 4.3 Business test: the shortfall write-off's Posting refused, retried and posted, and the return goes on

## 5. Docs

- [ ] 5.1 `docs/agents/harness.md` exchange-service row
