-- The screening of the Refund Address before a cooldown deposit's refund is sent (#203, ADR-0024): the number and
-- reference of the record's latest request to compliance-service, the address it screened, and its state and
-- decision. Each new screening takes the next number, so a decision applies only to the address its reference screened.
ALTER TABLE exchange_extra_deposit
  ADD COLUMN refund_screening JSON NULL;
