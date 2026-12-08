-- The move of an unclaimed deposit to the holding wallet (#34, ADR-0004), null until it is requested: a JSON object
-- holding the request's reference, the amount moved and the amount withheld for the network fee (decimal strings) in
-- the deposit's Asset, its state (REQUESTED, COMPLETED or FAILED) and, once reported, the transaction hash and the
-- network fee (a decimal string) in its own Asset.
ALTER TABLE exchange
  ADD COLUMN holding_move JSON NULL;
