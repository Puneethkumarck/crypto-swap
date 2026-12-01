-- The compliance record of deposit screenings: one row per idempotent reference, never updated.
-- The reference, address and hash compare byte for byte, as address_screening's address does.
CREATE TABLE deposit_screening (
  id               CHAR(36)       NOT NULL,
  public_id        CHAR(36)       NOT NULL,
  exchange_id      CHAR(36)       NOT NULL,
  reference        VARCHAR(128)   CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
  asset            VARCHAR(16)    NOT NULL,
  deposit_address  VARCHAR(128)   CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
  transaction_hash VARCHAR(128)   CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
  amount           DECIMAL(38, 18) NOT NULL,
  result           VARCHAR(16)    NOT NULL,
  decision         VARCHAR(16)    NOT NULL,
  screened_at      DATETIME(6)    NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_deposit_screening_public_id (public_id),
  UNIQUE KEY uk_deposit_screening_reference (reference),
  INDEX idx_deposit_screening_exchange (exchange_id, screened_at)
);

-- Namastack Outbox 2.0.0, from schema/mysql/outbox-tables.sql in namastack-outbox-jdbc, with the service's table
-- prefix (namastack.outbox.jdbc.table-prefix). Namastack does not create them itself.
CREATE TABLE compliance_service_outbox_record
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
    INDEX idx_outbox_record_status_created_id (status, created_at, id, partition_no, next_retry_at, record_key),
    INDEX idx_outbox_record_key_completed_created_id (record_key, completed_at, created_at, id),
    INDEX idx_outbox_record_status_retry_partition (status, next_retry_at, partition_no),
    INDEX idx_outbox_record_status_partition (status, partition_no)
) ENGINE = InnoDB;

CREATE TABLE compliance_service_outbox_instance
(
    instance_id    VARCHAR(255) PRIMARY KEY,
    hostname       VARCHAR(255) NOT NULL,
    port           INT          NOT NULL,
    status         VARCHAR(50)  NOT NULL,
    started_at     TIMESTAMP    NOT NULL,
    last_heartbeat TIMESTAMP    NOT NULL,
    created_at     TIMESTAMP    NOT NULL,
    updated_at     TIMESTAMP    NOT NULL,
    INDEX idx_outbox_instance_status_heartbeat (status, last_heartbeat),
    INDEX idx_outbox_instance_last_heartbeat (last_heartbeat),
    INDEX idx_outbox_instance_status (status)
) ENGINE = InnoDB;

CREATE TABLE compliance_service_outbox_partition
(
    partition_number INT PRIMARY KEY,
    instance_id      VARCHAR(255),
    version          BIGINT    NOT NULL DEFAULT 0,
    updated_at       TIMESTAMP NOT NULL,
    INDEX idx_outbox_partition_instance_id (instance_id)
) ENGINE = InnoDB;
