-- One request to move coins out of custody (ADR-0004), recorded under its idempotent reference
-- before the custody vendor is asked. public_id is the dedupe key the vendor is given. status is
-- the last entry of the history, copied here. claimed_until: the delivery asking the vendor holds
-- it until then. The network fee is in network_fee_asset, ETH for an ERC-20 transfer.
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
  status                VARCHAR(16)     NOT NULL,
  requested_at          TIMESTAMP(6)    NOT NULL,
  claimed_until         TIMESTAMP(6)    NULL,
  vendor_transfer_id    VARCHAR(128)    NULL,
  transaction_hash      VARCHAR(128)    NULL,
  network_fee           DECIMAL(38, 18) NULL,
  network_fee_asset     VARCHAR(16)     NULL,
  failure_reason        VARCHAR(255)    NULL,
  settled_at            TIMESTAMP(6)    NULL,
  version               BIGINT          NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uq_transfer_reference UNIQUE (idempotency_reference),
  CONSTRAINT uq_transfer_public_id UNIQUE (public_id),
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
