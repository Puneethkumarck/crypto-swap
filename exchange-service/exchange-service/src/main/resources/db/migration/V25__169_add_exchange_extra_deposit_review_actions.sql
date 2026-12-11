-- #169: an operator's review of a cooldown deposit that screening held: each decision (refund or keep), re-screen and
-- report on a kept deposit, as written, never changed. Older rows have none.
ALTER TABLE exchange_extra_deposit
  ADD COLUMN review_actions JSON NOT NULL DEFAULT (JSON_ARRAY());

-- open_extra_deposits now counts every extra deposit that puts the Exchange under the Verifying overlay: an open
-- irregular deposit (#39), or a cooldown deposit under review (#169). The search view reads it as before.
ALTER TABLE exchange
  MODIFY COLUMN open_extra_deposits INT NOT NULL DEFAULT 0
    COMMENT 'Extra deposits that put the Exchange under the Verifying overlay: open irregular ones and cooldown ones under review';
