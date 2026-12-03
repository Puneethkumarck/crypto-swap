-- A Posting for a deposit to an address no Exchange holds names no Exchange but the Deposit Address it arrived at
-- (#44, ADR-0014). Every Posting and refusal names one or the other, or both; the reference stays unique, so a
-- redelivered request is still recognised.
ALTER TABLE posting
  MODIFY exchange_id CHAR(36) NULL,
  ADD COLUMN deposit_address VARCHAR(128) NULL AFTER exchange_id,
  ADD CONSTRAINT ck_posting_names_exchange_or_address CHECK (exchange_id IS NOT NULL OR deposit_address IS NOT NULL);

ALTER TABLE posting_refusal
  MODIFY exchange_id CHAR(36) NULL,
  ADD COLUMN deposit_address VARCHAR(128) NULL AFTER exchange_id,
  ADD CONSTRAINT ck_posting_refusal_names_exchange_or_address
    CHECK (exchange_id IS NOT NULL OR deposit_address IS NOT NULL);
