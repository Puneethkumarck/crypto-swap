-- #169: an operator's review of a cooldown deposit that screening held: each decision (refund or keep), re-screen and
-- report on a kept deposit, as written, never changed. Older rows have none.
-- held_on is the reference of the screening whose hold or refusal put the record under review, which may be earlier
-- than the latest one asked when a retried screening's late answer holds it. Null on rows never held, and on rows
-- held before #169, which read their latest asked screening instead.
ALTER TABLE exchange_extra_deposit
  ADD COLUMN review_actions JSON NOT NULL DEFAULT (JSON_ARRAY()),
  ADD COLUMN held_on VARCHAR(128) NULL;

-- open_extra_deposits now counts every extra deposit that puts the Exchange under the Verifying overlay: an open
-- irregular deposit (#39), or a cooldown deposit under review (#169). The search view reads it as before.
ALTER TABLE exchange
  MODIFY COLUMN open_extra_deposits INT NOT NULL DEFAULT 0
    COMMENT 'Extra deposits that put the Exchange under the Verifying overlay: open irregular ones and cooldown ones under review';

-- A cooldown deposit held before #169 is under review from now on, so its Exchange's count takes it in at once
-- rather than at its next save. Before #169 a held cooldown record stays SCREENING_HELD until it is dropped.
UPDATE exchange e
  SET e.open_extra_deposits = e.open_extra_deposits + (
    SELECT COUNT(*) FROM exchange_extra_deposit d
    WHERE d.exchange_id = e.id AND d.kind = 'COOLDOWN' AND d.status = 'SCREENING_HELD');
