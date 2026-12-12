## 1. Domain: Stages, offer and the order

- [x] 1.1 `ExchangeTest`: the twelve new Stages map to Failed and their listed changes are allowed; add them to `Stage`, the Status switch, `isDelayed` and the state machine
- [x] 1.2 `ExchangeRecoveryTest`: `RETURN` offered from `PAYOUT_FAILED` after a failed payout and with nothing to pay out, not after a timeout, and not in any new Stage; the order moves to `VENUE_SELL_BACK_TRIGGERED` with Sell-back 1 requested, or to `VENUE_RETURN_ADDRESS_MISSING` with no address; an address there starts the sell-back
- [ ] 1.3 Guest read and `ExchangeStage` in the ops API for the new Stages: Failed, `EXCHANGE_FAILED`, `REFUNDING` with the swept amount

## 2. Domain: sell-back, Postings, shortfall and surplus

- [ ] 2.1 Sell-back result, timeout and retries (rejected, remainder, timed out), and its Posting with the withheld forward fees (`SellBackPostingRequested`, mapper entries)
- [ ] 2.2 After the last sell-back Posting: shortfall (`WriteOffDue`, `VENUE_RETURN_SHORTFALL_TRIGGERED`), surplus (`VenueReturnSurplusPostingRequested`), or straight to the screening; their results, stops and retries
- [ ] 2.3 `WriteOff` publishes `ShortfallWriteOffSettled` for a shortfall origin when posted or rejected; outbox entry and Workflow signal

## 3. Handler and Activities

- [ ] 3.1 `ExchangeCommandHandler` and `ReturnActivities` methods for each step, each changing state once when run twice

## 4. Workflow

- [ ] 4.1 `ExchangeWorkflowImpl`: `payOut` reports a `RETURN`; the converted return behind `getVersion`; Workflow tests for a shortfall, a retried sell-back and a rejected then retried write-off
- [ ] 4.2 Record the three new histories and run `ExchangeWorkflowReplayTest`

## 5. Integration and business tests

- [ ] 5.1 Ops route integration test: `RETURN` from `PAYOUT_FAILED` answers 200 and is audited; after a timeout answers 409
- [ ] 5.2 Business tests: a fully converted deposit returned with its shortfall written off through the Ops Console, and a part-filled sell-back retried

## 6. Docs

- [ ] 6.1 `docs/agents/harness.md` exchange-service row
