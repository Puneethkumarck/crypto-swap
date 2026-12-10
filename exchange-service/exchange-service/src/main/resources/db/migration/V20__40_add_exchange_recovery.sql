-- An operator's recovery orders (#40), null until one is given: a JSON array of objects holding the order's
-- Idempotency-Key, its action (RETRY or RETURN), the operator's reason, the Stage it was given in, when it was given
-- and when the Workflow carried it out.
-- The references of Postings ledger-service refused, null until one is: a JSON array of strings. A refused Posting's
-- retry is published under the next numbered reference.
-- The return from the Venue to the Guest (#40), null until it is requested: a JSON object like the payout's, sent to
-- the Refund Address.
-- A Refund Address the Guest gave while the return waits for an operator, null unless one is held.
ALTER TABLE exchange
  ADD COLUMN recovery_orders JSON NULL,
  ADD COLUMN refused_postings JSON NULL,
  ADD COLUMN venue_return JSON NULL,
  ADD COLUMN held_refund_address VARCHAR(128) NULL,
  ADD COLUMN venue_return_transaction_hash VARCHAR(128) COLLATE utf8mb4_0900_ai_ci
    GENERATED ALWAYS AS (CASE WHEN JSON_TYPE(venue_return -> '$.transactionHash') = 'STRING'
      THEN LEFT(venue_return ->> '$.transactionHash', 128) END) STORED;

CREATE INDEX idx_exchange_venue_return_transaction_hash ON exchange (venue_return_transaction_hash);

CREATE OR REPLACE VIEW exchange_search_view AS
SELECT e.id,
       e.public_id,
       e.stage,
       e.send_asset,
       e.receive_asset,
       e.send_amount,
       e.receive_amount,
       e.deposit_address,
       e.recipient_address,
       e.refund_address,
       e.deposit_transaction_hash,
       e.sweep_transaction_hash,
       e.payout_transaction_hash,
       e.refund_transaction_hash,
       e.holding_move_transaction_hash,
       e.venue_return_transaction_hash,
       e.created_at
FROM exchange e;
