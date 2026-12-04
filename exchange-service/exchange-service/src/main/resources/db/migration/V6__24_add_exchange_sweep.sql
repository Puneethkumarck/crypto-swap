-- The sweep an Exchange asked custody-service for (#24), null until it is requested: a JSON object holding the
-- request's reference, the amount (a decimal string) in its Asset, the Venue's funding address it was sent to, its
-- state (REQUESTED, COMPLETED or FAILED) and, once reported, the transaction hash and the network fee (a decimal
-- string) in its own Asset.
ALTER TABLE exchange
  ADD COLUMN sweep JSON NULL;
