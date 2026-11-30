-- The compliance record of address screenings: one row per screening, never updated.
CREATE TABLE address_screening (
  id          BINARY(16)   NOT NULL,
  exchange_id BINARY(16)   NOT NULL,
  asset       VARCHAR(16)  NOT NULL,
  address     VARCHAR(128) NOT NULL,
  result      VARCHAR(16)  NOT NULL,
  decision    VARCHAR(16)  NOT NULL,
  screened_at DATETIME(6)  NOT NULL,
  PRIMARY KEY (id),
  INDEX idx_address_screening_exchange (exchange_id, asset, address, screened_at)
);
