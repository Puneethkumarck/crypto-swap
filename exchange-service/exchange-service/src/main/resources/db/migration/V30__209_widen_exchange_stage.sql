-- The Stages of a converted deposit's return (#209) run to 38 characters (VENUE_RETURN_SURPLUS_POSTING_COMPLETED), past
-- the 32 the Exchange's Stage columns allowed. The views that select e.stage follow the column.
ALTER TABLE exchange
  MODIFY COLUMN stage VARCHAR(64) NOT NULL;

ALTER TABLE exchange_stage_history
  MODIFY COLUMN stage VARCHAR(64) NOT NULL;
