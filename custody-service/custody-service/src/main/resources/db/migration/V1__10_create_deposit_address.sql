-- One row per Asset: assignments of an Asset lock its row so they run one at a time.
CREATE TABLE deposit_address_pool (
  asset VARCHAR(16) NOT NULL,
  PRIMARY KEY (asset)
);

INSERT INTO deposit_address_pool (asset) VALUES ('BTC'), ('ETH'), ('USDT_ERC20'), ('USDC_ERC20');

-- Every address the custody vendor issued for us, and the Exchange that holds it, if any.
-- An address is unique on its own: the ERC-20 Assets share Ethereum's address space.
CREATE TABLE deposit_address (
  id          CHAR(36)     NOT NULL,
  asset       VARCHAR(16)  NOT NULL,
  address     VARCHAR(128) NOT NULL,
  exchange_id CHAR(36)     NULL,
  issued_at   TIMESTAMP(6) NOT NULL,
  assigned_at TIMESTAMP(6) NULL,
  version     BIGINT       NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uq_deposit_address_address UNIQUE (address),
  CONSTRAINT uq_deposit_address_exchange_id UNIQUE (exchange_id),
  CONSTRAINT fk_deposit_address_pool FOREIGN KEY (asset) REFERENCES deposit_address_pool (asset),
  INDEX ix_deposit_address_asset_exchange (asset, exchange_id)
);
