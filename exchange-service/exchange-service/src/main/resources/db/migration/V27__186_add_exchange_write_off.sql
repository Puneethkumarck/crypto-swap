-- One row per loss written off to LOSSES (#186, ADR-0031), kept apart from the Exchange or unassigned deposit it
-- came from. origin names what caused it and is unique, so a repeated cause records one write-off. exchange_id and
-- deposit_address carry the Posting's key for ledger-service; at least one is set. The Posting always debits LOSSES
-- and credits credited_account by amount. status is the last entry of the history, kept here for the list. origin
-- compares byte for byte, since it may embed a case-sensitive value such as a Deposit Address.
CREATE TABLE exchange_write_off (
  id               CHAR(36)        NOT NULL,
  public_id        CHAR(36)        NOT NULL,
  origin           VARCHAR(128)    CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  exchange_id      CHAR(36)        NULL,
  deposit_address  VARCHAR(128)    NULL,
  asset            VARCHAR(16)     NOT NULL,
  amount           DECIMAL(38, 18) NOT NULL,
  credited_account VARCHAR(32)     NOT NULL,
  reason           VARCHAR(255)    NOT NULL,
  created_at       TIMESTAMP(6)    NOT NULL,
  status           VARCHAR(32)     NOT NULL,
  version          BIGINT          NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uq_exchange_write_off_public_id UNIQUE (public_id),
  CONSTRAINT uq_exchange_write_off_origin UNIQUE (origin),
  CONSTRAINT chk_exchange_write_off_subject CHECK (exchange_id IS NOT NULL OR deposit_address IS NOT NULL),
  INDEX idx_exchange_write_off_created (created_at, id)
);

-- Every status a write-off has had, in order, with who changed it and why: the system that recorded it or applied
-- ledger-service's result, or the operator who approved, rejected or retried it.
CREATE TABLE exchange_write_off_history (
  write_off_id CHAR(36)      NOT NULL,
  position     INT           NOT NULL,
  status       VARCHAR(32)   NOT NULL,
  changed_at   TIMESTAMP(6)  NOT NULL,
  changed_by   VARCHAR(64)   NOT NULL,
  reason       VARCHAR(1024) NULL,
  PRIMARY KEY (write_off_id, position),
  CONSTRAINT fk_exchange_write_off_history_write_off FOREIGN KEY (write_off_id)
    REFERENCES exchange_write_off (id) ON DELETE CASCADE
);

-- Every order an operator gave on a write-off (approve, reject, retry), in order: its Idempotency-Key names one
-- request for good, so a repeated request is answered as a replay (Architecture standard, Idempotency keys). Keys
-- compare ignoring case, as exchange_operator_action's do, and WriteOff.isReplayOf matches them the same way.
CREATE TABLE exchange_write_off_order (
  write_off_id    CHAR(36)     NOT NULL,
  position        INT          NOT NULL,
  idempotency_key VARCHAR(36)  NOT NULL,
  action          VARCHAR(16)  NOT NULL,
  reason          VARCHAR(255) NOT NULL,
  requested_by    VARCHAR(64)  NOT NULL,
  PRIMARY KEY (write_off_id, position),
  CONSTRAINT uq_exchange_write_off_order_key UNIQUE (write_off_id, idempotency_key),
  CONSTRAINT fk_exchange_write_off_order_write_off FOREIGN KEY (write_off_id)
    REFERENCES exchange_write_off (id) ON DELETE CASCADE
);

-- The write-offs for the Ops Console's paged list (Architecture standard: lists read a view, never the aggregate),
-- each with when its status last changed and how many Posting retries were ordered, from which its reference follows.
CREATE VIEW exchange_write_off_view AS
SELECT w.id,
       w.public_id,
       w.origin,
       w.exchange_id,
       w.deposit_address,
       w.asset,
       w.amount,
       w.credited_account,
       w.reason,
       w.status,
       w.created_at,
       h.changed_at AS status_changed_at,
       (SELECT COUNT(*) FROM exchange_write_off_order o
        WHERE o.write_off_id = w.id AND o.action = 'RETRY') AS posting_retries
FROM exchange_write_off w
JOIN exchange_write_off_history h
  ON h.write_off_id = w.id
 AND h.position = (SELECT MAX(last.position) FROM exchange_write_off_history last
                   WHERE last.write_off_id = w.id);
