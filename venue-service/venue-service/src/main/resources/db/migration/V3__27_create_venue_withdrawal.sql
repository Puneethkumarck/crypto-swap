-- One withdrawal per request exchange-service sent (#27), recorded before the Venue is asked.
-- SEND_TRIGGERED until the Venue accepts it (CONFIRMATION_TRIGGERED) or refuses it (SEND_FAILED);
-- then CONFIRMATION_COMPLETED, CONFIRMATION_FAILED, or CONFIRMATION_PARKED for an operator. The
-- idempotent reference is unique: a redelivered request finds its withdrawal instead of sending a
-- second one. claimed_until holds the withdrawal for the delivery asking the Venue (ADR-0022);
-- send_attempted_at is the first send's time, committed just before the Venue is asked. amount and fee
-- are in asset. status is the last entry of the withdrawal's status history.
CREATE TABLE venue_withdrawal (
  id                         CHAR(36)        NOT NULL,
  public_id                  CHAR(36)        NOT NULL,
  exchange_id                CHAR(36)        NOT NULL,
  idempotency_reference      VARCHAR(64)     NOT NULL,
  asset                      VARCHAR(16)     NOT NULL,
  amount                     DECIMAL(38, 18) NOT NULL,
  address                    VARCHAR(128)    NOT NULL,
  status                     VARCHAR(32)     NOT NULL,
  requested_at               TIMESTAMP(6)    NOT NULL,
  claimed_until              TIMESTAMP(6)    NULL,
  send_attempted_at          TIMESTAMP(6)    NULL,
  venue_withdrawal_reference VARCHAR(64)     NULL,
  transaction_hash           VARCHAR(128)    NULL,
  fee                        DECIMAL(38, 18) NULL,
  failure_reason             VARCHAR(255)    NULL,
  failed_checks              INT             NOT NULL,
  settled_at                 TIMESTAMP(6)    NULL,
  version                    BIGINT          NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uq_venue_withdrawal_reference UNIQUE (idempotency_reference),
  CONSTRAINT uq_venue_withdrawal_public_id UNIQUE (public_id),
  INDEX ix_venue_withdrawal_status_id (status, id)
);

-- Every status a withdrawal has had, in order; written only through the withdrawal's repository.
CREATE TABLE venue_withdrawal_status_history (
  venue_withdrawal_id CHAR(36)     NOT NULL,
  position            INT          NOT NULL,
  status              VARCHAR(32)  NOT NULL,
  changed_at          TIMESTAMP(6) NOT NULL,
  changed_by          VARCHAR(64)  NOT NULL,
  reason              VARCHAR(255) NULL,
  PRIMARY KEY (venue_withdrawal_id, position),
  CONSTRAINT fk_venue_withdrawal_status_history_withdrawal FOREIGN KEY (venue_withdrawal_id)
    REFERENCES venue_withdrawal (id) ON DELETE CASCADE
);
