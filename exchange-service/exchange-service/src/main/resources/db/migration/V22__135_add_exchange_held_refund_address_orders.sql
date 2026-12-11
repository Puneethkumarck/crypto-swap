-- An operator's decisions on a Refund Address a Guest gave after the move to the holding wallet (#135): a JSON
-- array of every decision, each the Idempotency-Key it was posted with, RELEASE or REFUSE, the address decided and
-- the reason, so a retry of any of them is answered as it was (Architecture standard, Idempotency keys). It lives on
-- the Exchange's own row, so the row's version settles a race with the Workflow or the Guest. Null until an operator
-- decides one, which reads as none.
ALTER TABLE exchange
  ADD COLUMN held_refund_address_orders JSON NULL;
