-- The Ops Console's search of Exchanges (#36): by Exchange ID, Status (through the Stage), address and the deposit's
-- transaction hash, newest first.

-- The recorded deposit's transaction hash, out of its JSON so it can be indexed. STORED rewrites the table once,
-- which is cheap while it is small (before launch). Its collation is the address columns', so it matches ignoring
-- letter case as they do.
ALTER TABLE exchange
  ADD COLUMN deposit_transaction_hash VARCHAR(128) COLLATE utf8mb4_0900_ai_ci
    GENERATED ALWAYS AS (deposit ->> '$.transactionHash') STORED;

CREATE INDEX idx_exchange_deposit_address ON exchange (deposit_address);
CREATE INDEX idx_exchange_recipient_address ON exchange (recipient_address);
CREATE INDEX idx_exchange_refund_address ON exchange (refund_address);
CREATE INDEX idx_exchange_deposit_transaction_hash ON exchange (deposit_transaction_hash);
CREATE INDEX idx_exchange_stage ON exchange (stage);
CREATE INDEX idx_exchange_created_at ON exchange (created_at, id);

-- What the search reads. It never selects the action secret hash (ADR-0009), the email or the idempotency key.
CREATE VIEW exchange_search_view AS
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
       e.created_at
FROM exchange e;
