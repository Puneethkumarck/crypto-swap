-- The payout an Exchange asked venue-service for (#28), null until it is requested: a JSON object holding the
-- request's reference, the amount withdrawn (a decimal string) in its Asset, the Recipient Address, its state
-- (REQUESTED, COMPLETED or FAILED) and, once reported, the Venue's withdrawal reference, and the transaction hash, the
-- network fee and the amount paid out (decimal strings in the same Asset), or the reason it failed.
ALTER TABLE exchange
  ADD COLUMN payout JSON NULL;
