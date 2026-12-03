-- One row per deposit custody-service saw at a Deposit Address no Exchange held (#44), kept until an operator
-- returns it. deposit_key is derived from the vendor's transfer ID and the Deposit Address (UnassignedDeposit.keyOf);
-- its unique key settles two first notifications of one deposit at once, and every reference the deposit publishes
-- starts with it. status is the last entry of the deposit's history, kept here for the list. deposit_return is the
-- latest return, one JSON value with its amounts as decimal strings. dropped_at is when custody-service reported
-- the transfer dropped; a dropped deposit is never returned, even after its Posting.
CREATE TABLE exchange_unassigned_deposit (
  id                     CHAR(36)        NOT NULL,
  public_id              CHAR(36)        NOT NULL,
  deposit_key            CHAR(40)        NOT NULL,
  transfer_id            VARCHAR(128)    NOT NULL,
  deposit_address        VARCHAR(128)    NOT NULL,
  transaction_hash       VARCHAR(255)    NOT NULL,
  asset                  VARCHAR(16)     NOT NULL,
  amount                 DECIMAL(38, 18) NOT NULL,
  confirmations          INT             NOT NULL,
  required_confirmations INT             NOT NULL,
  first_seen_at          TIMESTAMP(6)    NOT NULL,
  dropped_at             TIMESTAMP(6)    NULL,
  status                 VARCHAR(32)     NOT NULL,
  deposit_return         JSON            NULL,
  version                BIGINT          NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uq_exchange_unassigned_deposit_public_id UNIQUE (public_id),
  CONSTRAINT uq_exchange_unassigned_deposit_key UNIQUE (deposit_key),
  CONSTRAINT uq_exchange_unassigned_deposit_transfer UNIQUE (transfer_id, deposit_address),
  INDEX idx_exchange_unassigned_deposit_first_seen (first_seen_at, id)
);

-- Every status an unassigned deposit has had, in order, with who changed it and why: the system, or the operator
-- who asked for a return; a failed return keeps custody-service's reason. Written only through the deposit's
-- repository.
CREATE TABLE exchange_unassigned_deposit_history (
  unassigned_deposit_id CHAR(36)      NOT NULL,
  position              INT           NOT NULL,
  status                VARCHAR(32)   NOT NULL,
  changed_at            TIMESTAMP(6)  NOT NULL,
  changed_by            VARCHAR(64)   NOT NULL,
  reason                VARCHAR(1024) NULL,
  PRIMARY KEY (unassigned_deposit_id, position),
  CONSTRAINT fk_exchange_unassigned_deposit_history_deposit FOREIGN KEY (unassigned_deposit_id)
    REFERENCES exchange_unassigned_deposit (id) ON DELETE CASCADE
);

-- Every return an operator asked for, in order: its Idempotency-Key names one request for good, so a retry of an
-- earlier attempt is answered as a replay (Architecture standard, Idempotency keys).
CREATE TABLE exchange_unassigned_deposit_return_order (
  unassigned_deposit_id CHAR(36)     NOT NULL,
  position              INT          NOT NULL,
  idempotency_key       VARCHAR(36)  NOT NULL,
  destination_address   VARCHAR(128) NOT NULL,
  reason                VARCHAR(255) NOT NULL,
  requested_by          VARCHAR(64)  NOT NULL,
  PRIMARY KEY (unassigned_deposit_id, position),
  CONSTRAINT uq_exchange_unassigned_deposit_return_order_key UNIQUE (unassigned_deposit_id, idempotency_key),
  CONSTRAINT fk_exchange_unassigned_deposit_return_order_deposit FOREIGN KEY (unassigned_deposit_id)
    REFERENCES exchange_unassigned_deposit (id) ON DELETE CASCADE
);

-- The unassigned deposits for the Ops Console's paged list (Architecture standard: lists read a view, never the
-- aggregate), each with when its status last changed.
CREATE VIEW exchange_unassigned_deposit_view AS
SELECT d.id,
       d.public_id,
       d.transfer_id,
       d.deposit_address,
       d.transaction_hash,
       d.asset,
       d.amount,
       d.confirmations,
       d.required_confirmations,
       d.status,
       d.first_seen_at,
       d.dropped_at,
       h.changed_at AS status_changed_at,
       d.deposit_return
FROM exchange_unassigned_deposit d
JOIN exchange_unassigned_deposit_history h
  ON h.unassigned_deposit_id = d.id
 AND h.position = (SELECT MAX(last.position) FROM exchange_unassigned_deposit_history last
                   WHERE last.unassigned_deposit_id = d.id);

-- UNASSIGNED_DEPOSIT, the subject type of a return, is 18 characters.
ALTER TABLE exchange_operator_action MODIFY subject_type VARCHAR(32) NOT NULL;
