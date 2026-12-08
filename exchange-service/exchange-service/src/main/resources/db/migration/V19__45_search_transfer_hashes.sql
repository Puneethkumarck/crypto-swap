ALTER TABLE exchange
  ADD COLUMN sweep_transaction_hash VARCHAR(128) COLLATE utf8mb4_0900_ai_ci
    GENERATED ALWAYS AS (CASE WHEN JSON_TYPE(sweep -> '$.transactionHash') = 'STRING'
      THEN LEFT(sweep ->> '$.transactionHash', 128) END) STORED,
  ADD COLUMN payout_transaction_hash VARCHAR(128) COLLATE utf8mb4_0900_ai_ci
    GENERATED ALWAYS AS (CASE WHEN JSON_TYPE(payout -> '$.transactionHash') = 'STRING'
      THEN LEFT(payout ->> '$.transactionHash', 128) END) STORED,
  ADD COLUMN refund_transaction_hash VARCHAR(128) COLLATE utf8mb4_0900_ai_ci
    GENERATED ALWAYS AS (CASE WHEN JSON_TYPE(refund -> '$.transactionHash') = 'STRING'
      THEN LEFT(refund ->> '$.transactionHash', 128) END) STORED,
  ADD COLUMN holding_move_transaction_hash VARCHAR(128) COLLATE utf8mb4_0900_ai_ci
    GENERATED ALWAYS AS (CASE WHEN JSON_TYPE(holding_move -> '$.transactionHash') = 'STRING'
      THEN LEFT(holding_move ->> '$.transactionHash', 128) END) STORED;

CREATE INDEX idx_exchange_sweep_transaction_hash ON exchange (sweep_transaction_hash);
CREATE INDEX idx_exchange_payout_transaction_hash ON exchange (payout_transaction_hash);
CREATE INDEX idx_exchange_refund_transaction_hash ON exchange (refund_transaction_hash);
CREATE INDEX idx_exchange_holding_move_transaction_hash ON exchange (holding_move_transaction_hash);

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
       e.created_at
FROM exchange e;
