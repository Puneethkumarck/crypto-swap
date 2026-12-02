-- One row per Exchange (#12). public_id is the Exchange ID, a random UUID (ADR-0012); id is
-- time-ordered. An idempotency key names one Exchange per channel. stage is the last entry of the
-- Exchange's Stage history, kept here for the Ops Console's queries. Only a hash of the action secret
-- is stored (ADR-0009).
CREATE TABLE exchange (
  id                 CHAR(36)        NOT NULL,
  public_id          CHAR(36)        NOT NULL,
  channel            VARCHAR(16)     NOT NULL,
  idempotency_key    CHAR(36)        NOT NULL,
  send_asset         VARCHAR(16)     NOT NULL,
  receive_asset      VARCHAR(16)     NOT NULL,
  side               VARCHAR(16)     NOT NULL,
  send_amount        DECIMAL(38, 18) NOT NULL,
  receive_amount     DECIMAL(38, 18) NOT NULL,
  recipient_address  VARCHAR(128)    NOT NULL,
  refund_address     VARCHAR(128)    NULL,
  email              VARCHAR(254)    NULL,
  action_secret_hash CHAR(64)        NOT NULL,
  deposit_address    VARCHAR(128)    NOT NULL,
  deposit_deadline   TIMESTAMP(6)    NOT NULL,
  created_at         TIMESTAMP(6)    NOT NULL,
  stage              VARCHAR(32)     NOT NULL,
  version            BIGINT          NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uq_exchange_public_id UNIQUE (public_id),
  CONSTRAINT uq_exchange_idempotency_key UNIQUE (channel, idempotency_key)
);

-- Every Stage an Exchange has had, in order; written only through the Exchange's repository.
CREATE TABLE exchange_stage_history (
  exchange_id CHAR(36)     NOT NULL,
  position    INT          NOT NULL,
  stage       VARCHAR(32)  NOT NULL,
  changed_at  TIMESTAMP(6) NOT NULL,
  changed_by  VARCHAR(64)  NOT NULL,
  reason      VARCHAR(255) NULL,
  PRIMARY KEY (exchange_id, position),
  CONSTRAINT fk_exchange_stage_history_exchange FOREIGN KEY (exchange_id)
    REFERENCES exchange (id) ON DELETE CASCADE
);

-- A creation's idempotency key bound to the Exchange ID it creates, with a hash of its payload,
-- before any other service is asked. A retry reuses the Exchange ID, so custody-service returns the
-- same Deposit Address; a refused creation leaves this row and no Exchange.
CREATE TABLE exchange_creation_request (
  id              CHAR(36) NOT NULL,
  channel         VARCHAR(16) NOT NULL,
  idempotency_key CHAR(36) NOT NULL,
  payload_hash    CHAR(64) NOT NULL,
  exchange_id     CHAR(36) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uq_exchange_creation_request_key UNIQUE (channel, idempotency_key)
);

-- Namastack Outbox 2.0.0's MySQL tables (schema/mysql/outbox-tables.sql in namastack-outbox-jdbc),
-- with the exchange_ prefix.
CREATE TABLE exchange_outbox_record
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
    INDEX idx_exchange_outbox_record_status_created_id (status, created_at, id, partition_no, next_retry_at, record_key),
    INDEX idx_exchange_outbox_record_key_completed_created_id (record_key, completed_at, created_at, id),
    INDEX idx_exchange_outbox_record_status_retry_partition (status, next_retry_at, partition_no),
    INDEX idx_exchange_outbox_record_status_partition (status, partition_no)
) ENGINE = InnoDB;

CREATE TABLE exchange_outbox_instance
(
    instance_id    VARCHAR(255) PRIMARY KEY,
    hostname       VARCHAR(255) NOT NULL,
    port           INT          NOT NULL,
    status         VARCHAR(50)  NOT NULL,
    started_at     TIMESTAMP    NOT NULL,
    last_heartbeat TIMESTAMP    NOT NULL,
    created_at     TIMESTAMP    NOT NULL,
    updated_at     TIMESTAMP    NOT NULL,
    INDEX idx_exchange_outbox_instance_status_heartbeat (status, last_heartbeat),
    INDEX idx_exchange_outbox_instance_last_heartbeat (last_heartbeat),
    INDEX idx_exchange_outbox_instance_status (status)
) ENGINE = InnoDB;

CREATE TABLE exchange_outbox_partition
(
    partition_number INT PRIMARY KEY,
    instance_id      VARCHAR(255),
    version          BIGINT    NOT NULL DEFAULT 0,
    updated_at       TIMESTAMP NOT NULL,
    INDEX idx_exchange_outbox_partition_instance_id (instance_id)
) ENGINE = InnoDB;

