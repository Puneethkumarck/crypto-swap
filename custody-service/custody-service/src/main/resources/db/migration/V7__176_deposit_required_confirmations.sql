-- The confirmations a deposit's Asset required when custody-service first saw it (#176), so a
-- return is judged by the count it was confirmed under, as exchange-service judges it, even after
-- DEPOSIT_CONFIRMATIONS_* changes. Deposits recorded before carry NULL and are judged by the
-- count configured now.
ALTER TABLE deposit
  ADD COLUMN required_confirmations INT NULL AFTER confirmations;
