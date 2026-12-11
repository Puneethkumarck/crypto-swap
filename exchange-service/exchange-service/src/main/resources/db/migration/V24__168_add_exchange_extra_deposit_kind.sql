-- #168: an extra deposit is IRREGULAR (#39) or COOLDOWN, a same-Asset deposit after the Exchange is done with its own.
-- The kind is fixed when the record opens; #39's rows are all IRREGULAR.
ALTER TABLE exchange_extra_deposit
  ADD COLUMN kind VARCHAR(16) NOT NULL DEFAULT 'IRREGULAR' AFTER public_id;
