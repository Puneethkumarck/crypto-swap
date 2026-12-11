-- Deposits sent to an Exchange's Deposit Address that it does not take (#39): another Asset, or another transfer of
-- its Asset once its own deposit is confirmed. Each is a child of the Exchange aggregate, saved only with it, so the
-- Exchange row's version settles a race between the Exchange Workflow, the deposit's own Workflow and an operator.
-- The status history, the return and every operator order with its Idempotency-Key are JSON on the row.
CREATE TABLE exchange_extra_deposit (
  exchange_id            CHAR(36)       NOT NULL,
  position               INT            NOT NULL,
  public_id              CHAR(36)       NOT NULL,
  transfer_id            VARCHAR(128)   NOT NULL,
  transaction_hash       VARCHAR(128)   NOT NULL,
  amount                 DECIMAL(38, 18) NOT NULL,
  asset                  VARCHAR(16)    NOT NULL,
  confirmations          INT            NOT NULL,
  required_confirmations INT            NOT NULL,
  below_minimum          BOOLEAN        NOT NULL,
  first_seen_at          TIMESTAMP(6)   NOT NULL,
  dropped_at             TIMESTAMP(6)   NULL,
  result_delayed         BOOLEAN        NOT NULL,
  status                 VARCHAR(40)    NOT NULL,
  deposit_return         JSON           NULL,
  orders                 JSON           NOT NULL,
  status_history         JSON           NOT NULL,
  PRIMARY KEY (exchange_id, position),
  CONSTRAINT uq_exchange_extra_deposit_transfer UNIQUE (exchange_id, transfer_id),
  CONSTRAINT uq_exchange_extra_deposit_public_id UNIQUE (public_id),
  CONSTRAINT fk_exchange_extra_deposit_exchange FOREIGN KEY (exchange_id)
    REFERENCES exchange (id) ON DELETE CASCADE
);

-- Same-Asset transfers seen while the Exchange's own deposit is unconfirmed: a JSON array of each transfer's ID,
-- hash, amount and confirmations. Each becomes an extra deposit once the deposit is confirmed, or the deposit when
-- the first one drops. Null reads as none.
ALTER TABLE exchange
  ADD COLUMN deposit_candidates JSON NULL,
  -- How many extra deposits count as open, written with the row; above 0 the Exchange reads Verifying.
  ADD COLUMN open_extra_deposits INT NOT NULL DEFAULT 0;

CREATE OR REPLACE VIEW exchange_search_view AS
SELECT e.id,
       e.public_id,
       e.stage,
       e.open_extra_deposits,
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
