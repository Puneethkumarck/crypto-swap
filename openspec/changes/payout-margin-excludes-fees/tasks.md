# Tasks

## 1. The payout Posting's figures in the aggregate

- [ ] 1.1 Test first in `ExchangePayoutTest`: `venueFees()` gives the sum of the Venue fees of every completed Venue Order in the receive Asset (one order: 0.0081234 ETH; two orders: 0.00784 ETH); verify the tests fail, then add `Exchange.venueFees()` and verify they pass
- [ ] 1.2 Test first: `requestPayoutPosting` publishes `PayoutPostingRequested` with the Venue fees and a Margin of the gross proceeds less the amount paid out, the network fee and the Venue fees (fixtures: 0.0081234 ETH of Venue fees, Margin 0.04057639 ETH; two orders paid out 7.7925992 ETH with a 0.0004 ETH fee: Venue fees 0.00784 ETH, Margin 0.0391608 ETH); add the `venueFees` field to `PayoutPostingRequested`, update `PayoutFixtures` (`SOME_PAYOUT_VENUE_FEES`, `SOME_PAYOUT_MARGIN`, header comment) and `ExchangeTest`'s transition-action expectation, and verify `ExchangePayoutTest` and `ExchangeTest` pass

## 2. The payout Posting's entries

- [ ] 2.1 Test first in `ExchangeEventMapperTest`: the payout Posting holds, in order, paid out, network fee paid, network fee withheld (`OWED_TO_GUESTS` debit, `NETWORK_FEES` credit), Venue fees withheld (`OWED_TO_GUESTS` debit, `VENUE_FEES` credit) and Margin; a zero network fee leaves out both `NETWORK_FEES` pairs; a zero Venue fee leaves out the `VENUE_FEES` pair. Update `PayoutFixtures.payoutPosting` with the new legs, then `ExchangeEventMapper.toPostingRequest(PayoutPostingRequested)` and its comment, and verify the mapper tests pass
- [ ] 2.2 Test in `ExchangeEventMapperTest`: across the fixtures' fill Posting and payout Posting, mapped from the events the aggregate publishes, `OWED_TO_GUESTS`, `VENUE_FEES` and `NETWORK_FEES` in ETH each net to zero; verify it passes
- [ ] 2.3 Update `OutboxEventPublisherTest` and `ExchangeOutboxHandlerIntegrationTest` to the new event and Posting, and verify `./gradlew :exchange-service:fast` passes

## 3. End to end

- [ ] 3.1 `ExchangePayoutBusinessTest` asserts the payout Posting with the new legs (Venue fee 0.0081234 ETH withheld, network fee 0.0004 ETH paid and withheld, Margin 0.04057639 ETH) and its header comment says so; verify with `make check-changed`
