-- The part of a completed Venue Order's remainder that a further order can still sell, in send_asset (#26);
-- empty for an order in flight, a failed one, and one completed before it was recorded.
ALTER TABLE venue_order ADD COLUMN tradable_remainder DECIMAL(38, 18) NULL AFTER venue_fee;
