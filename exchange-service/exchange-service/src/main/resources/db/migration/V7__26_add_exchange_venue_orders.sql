-- The Venue Orders an Exchange asked venue-service for (#26), in the order requested: a JSON array, empty before the
-- first and null in rows written before this column, of objects each holding the order's number, the request's
-- reference, the amount (a decimal string) in the Asset sent, the Asset to receive, its state (REQUESTED, COMPLETED or
-- FAILED) and, once reported, the Venue's order reference, the amounts sold, left unfilled and still tradable, in the
-- Asset sent, the proceeds and the Venue's fee, in the Asset received (all decimal strings), or the reason it failed.
ALTER TABLE exchange
  ADD COLUMN venue_orders JSON NULL;
