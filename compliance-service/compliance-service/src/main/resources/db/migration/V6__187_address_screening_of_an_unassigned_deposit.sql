-- A return of an unassigned deposit screens the destination an operator types (#187). Such a deposit has no
-- Exchange, so a screening names exactly one of an Exchange and an unassigned deposit.
ALTER TABLE address_screening
  MODIFY COLUMN exchange_id CHAR(36) NULL,
  ADD COLUMN unassigned_deposit_id CHAR(36) NULL AFTER exchange_id,
  ADD CONSTRAINT chk_address_screening_one_subject CHECK ((exchange_id IS NULL) <> (unassigned_deposit_id IS NULL));
