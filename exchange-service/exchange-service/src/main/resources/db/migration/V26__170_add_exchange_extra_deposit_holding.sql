-- #170: a cooldown deposit with no Refund Address waits in Refund Pending and moves to the holding wallet.
-- awaiting_address_since: when it started to wait for a Refund Address; its holding move is due that long after.
-- holding_move: the copy of its move to the holding wallet, holding_refund: of its refund from there. Null until asked.
ALTER TABLE exchange_extra_deposit
  ADD COLUMN awaiting_address_since TIMESTAMP(6) NULL,
  ADD COLUMN holding_move JSON NULL,
  ADD COLUMN holding_refund JSON NULL;

-- Cooldown deposits that stopped without a Refund Address before #170 wait from now on, so none is moved at deploy.
UPDATE exchange_extra_deposit
  SET awaiting_address_since = CURRENT_TIMESTAMP(6)
  WHERE kind = 'COOLDOWN' AND status = 'REFUND_ADDRESS_MISSING';

-- Cooldown deposits that put the Exchange under the Refund Pending overlay; the search reads it below Verifying.
ALTER TABLE exchange
  ADD COLUMN refund_pending_extra_deposits INT NOT NULL DEFAULT 0
    COMMENT 'Cooldown deposits waiting for a Refund Address or refunded from one, not yet settled';

-- As ExtraDeposit.refundPending(): once a cooldown deposit has waited for a Refund Address, until it settles.
UPDATE exchange e
  SET e.refund_pending_extra_deposits = (
    SELECT COUNT(*) FROM exchange_extra_deposit d
    WHERE d.exchange_id = e.id AND d.kind = 'COOLDOWN' AND NOT d.below_minimum
      AND JSON_CONTAINS(d.status_history, JSON_OBJECT('status', 'REFUND_ADDRESS_MISSING'))
      AND d.status NOT IN ('DROPPED', 'DROP_POSTING_COMPLETED', 'RETURN_POSTING_COMPLETED', 'CLOSED'));

CREATE OR REPLACE VIEW exchange_search_view AS
SELECT e.id,
       e.public_id,
       e.stage,
       e.open_extra_deposits,
       e.refund_pending_extra_deposits,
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
