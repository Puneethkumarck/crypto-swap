-- One Venue Order per request exchange-service sent (#25), recorded before the Venue is asked.
-- PLACE_TRIGGERED while in flight, then PLACE_COMPLETED or PLACE_FAILED. The idempotent reference is
-- unique: a redelivered request finds its order instead of placing a second one. claimed_until holds
-- the order for the delivery asking the Venue (ADR-0022); placement_attempted_at is committed just
-- before the Venue is asked to place it. Amounts are in send_asset (amount, sold) or receive_asset
-- (proceeds, venue_fee). status is the last entry of the order's status history.
CREATE TABLE venue_order (
  id                     CHAR(36)        NOT NULL,
  public_id              CHAR(36)        NOT NULL,
  exchange_id            CHAR(36)        NOT NULL,
  idempotency_reference  VARCHAR(64)     NOT NULL,
  send_asset             VARCHAR(16)     NOT NULL,
  amount                 DECIMAL(38, 18) NOT NULL,
  receive_asset          VARCHAR(16)     NOT NULL,
  status                 VARCHAR(16)     NOT NULL,
  requested_at           TIMESTAMP(6)    NOT NULL,
  claimed_until          TIMESTAMP(6)    NULL,
  placement_attempted_at TIMESTAMP(6)    NULL,
  venue_order_reference  VARCHAR(64)     NULL,
  sold                   DECIMAL(38, 18) NULL,
  proceeds               DECIMAL(38, 18) NULL,
  venue_fee              DECIMAL(38, 18) NULL,
  failure_reason         VARCHAR(255)    NULL,
  settled_at             TIMESTAMP(6)    NULL,
  version                BIGINT          NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uq_venue_order_reference UNIQUE (idempotency_reference),
  CONSTRAINT uq_venue_order_public_id UNIQUE (public_id)
);

-- Every status an order has had, in order; written only through the order's repository.
CREATE TABLE venue_order_status_history (
  venue_order_id CHAR(36)     NOT NULL,
  position       INT          NOT NULL,
  status         VARCHAR(16)  NOT NULL,
  changed_at     TIMESTAMP(6) NOT NULL,
  changed_by     VARCHAR(64)  NOT NULL,
  reason         VARCHAR(255) NULL,
  PRIMARY KEY (venue_order_id, position),
  CONSTRAINT fk_venue_order_status_history_order FOREIGN KEY (venue_order_id)
    REFERENCES venue_order (id) ON DELETE CASCADE
);
