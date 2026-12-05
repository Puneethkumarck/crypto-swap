-- What an Exchange in Awaiting Approval waits on (#32), null until a fresh Estimate before the sweep drifted beyond
-- the threshold: a JSON object holding the fresh Estimate's receive amount (a decimal string) in the receive Asset,
-- the deadline for the Guest's answer, and once there is one, the answer (APPROVED, DECLINED or TIMED_OUT), the
-- Idempotency-Key a Guest's answer came with, and when it was given. It lives on the Exchange's own row, so the row's
-- version settles a race between two answers, or an answer and the timeout.
ALTER TABLE exchange
  ADD COLUMN approval JSON NULL;
