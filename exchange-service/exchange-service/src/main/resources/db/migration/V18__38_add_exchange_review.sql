-- An operator's review of an Exchange held in Verifying (#38), null until it is decided: a JSON object holding the
-- operator's Idempotency-Key, the outcome (RELEASE or REFUND) and when it was decided. It lives on the Exchange's own
-- row, so the row's version settles two decisions taken at once. The operator is on the operator action.
ALTER TABLE exchange
  ADD COLUMN review JSON NULL;

-- The Idempotency-Key of the request that took an operator action, when it came with one: at most one action is
-- recorded per action, subject and key, so a replayed request records nothing new. Rows without a key are not
-- constrained, as NULLs are never equal.
ALTER TABLE exchange_operator_action
  ADD COLUMN idempotency_key VARCHAR(36) NULL,
  ADD CONSTRAINT uq_exchange_operator_action_key UNIQUE (action, subject_type, subject, idempotency_key);
