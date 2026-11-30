-- The compliance record of address screenings: one row per screening, never updated.
-- The address compares byte for byte: Bitcoin's Base58 addresses are case-sensitive.
CREATE TABLE address_screening (
  id          CHAR(36)     NOT NULL,
  exchange_id CHAR(36)     NOT NULL,
  asset       VARCHAR(16)  NOT NULL,
  address     VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  result      VARCHAR(16)  NOT NULL,
  decision    VARCHAR(16)  NOT NULL,
  screened_at DATETIME(6)  NOT NULL,
  PRIMARY KEY (id),
  INDEX idx_address_screening_exchange (exchange_id, asset, address, screened_at)
);
