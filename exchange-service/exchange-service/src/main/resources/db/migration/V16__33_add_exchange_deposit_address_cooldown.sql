-- The cooldown an Exchange keeps its Deposit Address through once it is finished with it (#33), null until the
-- cooldown starts: a JSON object holding when it ends, and once settled either when the release was requested of
-- custody-service or the transfer that keeps the address for an operator and since when, times as ISO-8601 strings.
-- It lives on the Exchange's own row, so the row's version settles a race between the release and a transfer that
-- keeps the address.
ALTER TABLE exchange
  ADD COLUMN deposit_address_cooldown JSON NULL;
