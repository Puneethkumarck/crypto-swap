-- One request to move coins out of custody (ADR-0004), recorded under its idempotent reference
-- before the custody vendor is asked. public_id is the dedupe key the vendor is given. status is
-- the last entry of the history, copied here. claimed_until: the delivery asking the vendor holds
-- it until then. send_attempted_at: committed just before the vendor is first asked to send; from
-- then on a refused send is not proof that nothing was sent, unless the vendor names an error that
-- is not about the dedupe key; it is cleared when the vendor did not take the send at all.
-- pending_approval_id: the vendor holds the send for that approval, so it is never sent again.
-- sent_to_address: where the vendor sent the coins, the holding wallet's address for a move to it.
-- The network fee is in network_fee_asset, ETH for an ERC-20 transfer, and is NULL when the vendor
-- did not report it.
-- returned_deposit_transfer_id: the deposit transfer ID a return holds from just before it is sent,
-- cleared when it fails. Its unique index with deposit_address (a deposit's key, V2) lets one return
-- of a deposit be sent, even when two pass the in-code check at once. It is NULL on every other row,
-- and MySQL does not compare NULLs in a unique index, so those rows are not constrained.
CREATE TABLE transfer (
  id                    CHAR(36)        NOT NULL,
  public_id             CHAR(36)        NOT NULL,
  idempotency_reference VARCHAR(64)     NOT NULL,
  purpose               VARCHAR(32)     NOT NULL,
  exchange_id           CHAR(36)        NULL,
  asset                 VARCHAR(16)     NOT NULL,
  amount                DECIMAL(38, 18) NOT NULL,
  destination_address   VARCHAR(128)    NULL,
  deposit_transfer_id   VARCHAR(128)    NULL,
  deposit_address       VARCHAR(128)    NULL,
  returned_deposit_transfer_id VARCHAR(128) NULL,
  status                VARCHAR(16)     NOT NULL,
  requested_at          TIMESTAMP(6)    NOT NULL,
  claimed_until         TIMESTAMP(6)    NULL,
  send_attempted_at     TIMESTAMP(6)    NULL,
  pending_approval_id   VARCHAR(128)    NULL,
  vendor_transfer_id    VARCHAR(128)    NULL,
  sent_to_address       VARCHAR(128)    NULL,
  transaction_hash      VARCHAR(128)    NULL,
  network_fee           DECIMAL(38, 18) NULL,
  network_fee_asset     VARCHAR(16)     NULL,
  failure_reason        VARCHAR(255)    NULL,
  settled_at            TIMESTAMP(6)    NULL,
  version               BIGINT          NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uq_transfer_reference UNIQUE (idempotency_reference),
  CONSTRAINT uq_transfer_public_id UNIQUE (public_id),
  CONSTRAINT uq_transfer_returned_deposit UNIQUE (returned_deposit_transfer_id, deposit_address),
  INDEX ix_transfer_exchange_id (exchange_id),
  INDEX ix_transfer_deposit (deposit_transfer_id, deposit_address)
);

CREATE TABLE transfer_status_history (
  transfer_id CHAR(36)     NOT NULL,
  position    INT          NOT NULL,
  status      VARCHAR(16)  NOT NULL,
  changed_at  TIMESTAMP(6) NOT NULL,
  changed_by  VARCHAR(64)  NOT NULL,
  reason      VARCHAR(255) NULL,
  PRIMARY KEY (transfer_id, position),
  CONSTRAINT fk_transfer_status_history_transfer FOREIGN KEY (transfer_id)
    REFERENCES transfer (id) ON DELETE CASCADE
);
