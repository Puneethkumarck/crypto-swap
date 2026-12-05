-- The Refund Addresses operators put on file for an Exchange (#42): a JSON array of every order, each the
-- Idempotency-Key it was posted with, the address and the reason, so a retry of any of them is answered as it was
-- (Architecture standard, Idempotency keys). It lives on the Exchange's own row, so the row's version settles a race
-- with the Workflow or a Guest. Null until an operator gives one, which reads as none.
ALTER TABLE exchange
  ADD COLUMN refund_address_orders JSON NULL;
