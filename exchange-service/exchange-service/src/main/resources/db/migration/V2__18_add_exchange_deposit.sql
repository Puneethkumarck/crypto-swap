-- The deposit an Exchange recorded (#18), null until custody-service reports one: a JSON object holding the
-- vendor's transfer ID, the transaction hash, the amount received (a decimal string) in its Asset, the
-- confirmations reached, and the confirmations its Asset needed when it was first seen.
ALTER TABLE exchange
  ADD COLUMN deposit JSON NULL;
