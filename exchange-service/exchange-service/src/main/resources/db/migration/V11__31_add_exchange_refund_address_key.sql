-- The Idempotency-Key a Guest gave the Refund Address with in Refund Pending (#31), so a retry of that request is
-- answered with the Exchange as it is and the same key with another address is refused (Architecture standard,
-- Idempotency keys). The key lives on the Exchange's own row, one per Exchange, so the row settles a race. Null until a
-- Refund Address is given there, and for one given at creation.
ALTER TABLE exchange
  ADD COLUMN refund_address_idempotency_key CHAR(36) NULL;
