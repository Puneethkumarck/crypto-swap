# Proposal

## Why

The payout Posting (#28) credits `MARGIN` with the gross proceeds less the amount paid out. That figure also holds the Venue fees and the network fee, which the Guest bears at cost under the payout formula, so `MARGIN` holds more than our Margin as `CONTEXT.md` defines it (#126). With 1500.25 USDT of proceeds, a 1.500125 USDT Venue fee, a 1 USDT network fee and a 0.5% Margin, it credits 9.993875 USDT instead of 7.49375.

## What Changes

- The payout Posting gains two legs, following the unassigned-deposit return (#119): the Venue fees of every completed Venue Order are withheld from the Guest (`OWED_TO_GUESTS` debit, `VENUE_FEES` credit), and so is the payout's network fee (`OWED_TO_GUESTS` debit, `NETWORK_FEES` credit).
- The fee actually paid is still debited to its fee account: `NETWORK_FEES` debit and `VENUE` credit in the payout Posting, `VENUE_FEES` debit and `VENUE` credit in each fill Posting (#26, unchanged).
- The Margin leg becomes what is left owed to the Guest: the gross proceeds less the amount paid out, the network fee and the Venue fees. It keeps the rounding of the payout amount.
- Across an Exchange's fill Postings and its payout Posting, `OWED_TO_GUESTS`, `VENUE_FEES` and `NETWORK_FEES` in the receive Asset each net to zero; each fee account then nets to the fees we bear ourselves.
- A pair with a zero figure is still left out.

No ledger-service change, no new account, no contract change and no Flyway migration: the Posting request already carries any list of entries, and the payout Posting's figures are computed when it is requested.

**Human gate:** the change is to the payout's Posting, a change that sends funds out, so its pull request waits for a human at step 8.3 of `/issue-to-pr` instead of being merged by the agent.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `exchange-payout`: the requirement that records the payout in the Ledger gains the fee-withheld legs and a Margin leg net of the fees; the business test requirement asserts the new legs.

## Impact

- exchange-service only: the `Exchange` aggregate (the payout Posting's figures), the `PayoutPostingRequested` event, `ExchangeEventMapper` (the entries), their tests, `PayoutFixtures` and `ExchangePayoutBusinessTest`.
- The `MARGIN`, `VENUE_FEES` and `NETWORK_FEES` balances ledger-service reports change meaning for Exchanges paid out from now on: `MARGIN` is our Margin, and the fee accounts hold only the fees we bear. Postings already recorded are not restated.
