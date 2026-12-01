-- The compliance record of operators' reviews: one row per Exchange and idempotency key, never updated.
-- The key, the operator and the document reference compare byte for byte, as the screening references do.
CREATE TABLE review_decision (
  id              CHAR(36)     NOT NULL,
  public_id       CHAR(36)     NOT NULL,
  exchange_id     CHAR(36)     NOT NULL,
  idempotency_key VARCHAR(36)  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
  outcome         VARCHAR(16)  NOT NULL,
  operator        VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
  decided_at      DATETIME(6)  NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_review_decision_public_id (public_id),
  UNIQUE KEY uk_review_decision_exchange_key (exchange_id, idempotency_key),
  INDEX idx_review_decision_exchange (exchange_id, decided_at)
);

CREATE TABLE kyc_document (
  id                 CHAR(36)     NOT NULL,
  public_id          CHAR(36)     NOT NULL,
  exchange_id        CHAR(36)     NOT NULL,
  idempotency_key    VARCHAR(36)  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
  document_reference VARCHAR(256) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
  operator           VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
  linked_at          DATETIME(6)  NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_kyc_document_public_id (public_id),
  UNIQUE KEY uk_kyc_document_exchange_key (exchange_id, idempotency_key),
  INDEX idx_kyc_document_exchange (exchange_id, linked_at)
);
