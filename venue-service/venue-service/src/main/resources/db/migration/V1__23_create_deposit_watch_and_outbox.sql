-- One watch per swept deposit that exchange-service asked about (#23). WATCHING until the Venue
-- credits the transaction, then CREDITED; FAILED only after repeated failures specific to the
-- watch (ADR-0021). A watch has no deadline. The idempotent reference is unique: a redelivered
-- request finds its watch instead of starting a second one. status is the last entry of the watch's
-- status history, kept here so the poll can find open watches.
CREATE TABLE deposit_watch (
  id                    CHAR(36)        NOT NULL,
  public_id             CHAR(36)        NOT NULL,
  exchange_id           CHAR(36)        NOT NULL,
  idempotency_reference VARCHAR(64)     NOT NULL,
  asset                 VARCHAR(16)     NOT NULL,
  transaction_hash      VARCHAR(128)    NOT NULL,
  status                VARCHAR(16)     NOT NULL,
  requested_at          TIMESTAMP(6)    NOT NULL,
  credited_amount       DECIMAL(38, 18) NULL,
  credited_at           TIMESTAMP(6)    NULL,
  failed_checks         INT             NOT NULL,
  version               BIGINT          NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uq_deposit_watch_reference UNIQUE (idempotency_reference),
  CONSTRAINT uq_deposit_watch_public_id UNIQUE (public_id),
  INDEX ix_deposit_watch_status_id (status, id)
);

-- Every status a watch has had, in order; written only through the watch's repository.
CREATE TABLE deposit_watch_status_history (
  deposit_watch_id CHAR(36)     NOT NULL,
  position         INT          NOT NULL,
  status           VARCHAR(16)  NOT NULL,
  changed_at       TIMESTAMP(6) NOT NULL,
  changed_by       VARCHAR(64)  NOT NULL,
  reason           VARCHAR(255) NULL,
  PRIMARY KEY (deposit_watch_id, position),
  CONSTRAINT fk_deposit_watch_status_history_watch FOREIGN KEY (deposit_watch_id)
    REFERENCES deposit_watch (id) ON DELETE CASCADE
);

-- Namastack Outbox 2.0.0's MySQL tables (schema/mysql/outbox-tables.sql in namastack-outbox-jdbc),
-- with the venue_ prefix.
CREATE TABLE venue_outbox_record
(
    id             VARCHAR(255)                                          NOT NULL,
    status         VARCHAR(20)                                           NOT NULL,
    record_key     VARCHAR(255)                                          NOT NULL,
    record_type    VARCHAR(255)                                          NOT NULL,
    payload        LONGTEXT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL,
    context        LONGTEXT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL,
    created_at     TIMESTAMP                                             NOT NULL,
    completed_at   TIMESTAMP                                             NULL,
    failure_count  INT                                                   NOT NULL,
    failure_reason VARCHAR(1000)                                         NULL,
    next_retry_at  TIMESTAMP                                             NOT NULL,
    partition_no   INT                                                   NOT NULL,
    handler_id     VARCHAR(1000)                                         NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_venue_outbox_record_status_created_id (status, created_at, id, partition_no, next_retry_at, record_key),
    INDEX idx_venue_outbox_record_key_completed_created_id (record_key, completed_at, created_at, id),
    INDEX idx_venue_outbox_record_status_retry_partition (status, next_retry_at, partition_no),
    INDEX idx_venue_outbox_record_status_partition (status, partition_no)
) ENGINE = InnoDB;

CREATE TABLE venue_outbox_instance
(
    instance_id    VARCHAR(255) PRIMARY KEY,
    hostname       VARCHAR(255) NOT NULL,
    port           INT          NOT NULL,
    status         VARCHAR(50)  NOT NULL,
    started_at     TIMESTAMP    NOT NULL,
    last_heartbeat TIMESTAMP    NOT NULL,
    created_at     TIMESTAMP    NOT NULL,
    updated_at     TIMESTAMP    NOT NULL,
    INDEX idx_venue_outbox_instance_status_heartbeat (status, last_heartbeat),
    INDEX idx_venue_outbox_instance_last_heartbeat (last_heartbeat),
    INDEX idx_venue_outbox_instance_status (status)
) ENGINE = InnoDB;

CREATE TABLE venue_outbox_partition
(
    partition_number INT PRIMARY KEY,
    instance_id      VARCHAR(255),
    version          BIGINT    NOT NULL DEFAULT 0,
    updated_at       TIMESTAMP NOT NULL,
    INDEX idx_venue_outbox_partition_instance_id (instance_id)
) ENGINE = InnoDB;

-- ShedLock's lock table: a scheduled job runs on one replica at a time.
CREATE TABLE shedlock (
  name       VARCHAR(64)  NOT NULL,
  lock_until TIMESTAMP(3) NOT NULL,
  locked_at  TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  locked_by  VARCHAR(255) NOT NULL,
  PRIMARY KEY (name)
);
