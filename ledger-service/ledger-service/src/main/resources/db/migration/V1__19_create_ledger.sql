-- The Ledger: one row per Posting, its entries, and the Posting requests it refused. Every table is append-only.
-- A reference is unique across Postings and across refusals, so a redelivered request is recognised.
CREATE TABLE posting (
  id          CHAR(36)     NOT NULL,
  public_id   CHAR(36)     NOT NULL,
  exchange_id CHAR(36)     NOT NULL,
  reference   VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
  description VARCHAR(255) NOT NULL,
  fingerprint CHAR(64)     NOT NULL,
  posted_at   DATETIME(6)  NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_posting_public_id (public_id),
  UNIQUE KEY uk_posting_reference (reference),
  INDEX idx_posting_exchange (exchange_id, posted_at)
);

-- 18 decimal places hold every supported Asset exactly (ETH has 18); 20 integer digits are far above any balance.
CREATE TABLE posting_entry (
  id         CHAR(36)       NOT NULL,
  posting_id CHAR(36)       NOT NULL,
  line       INT            NOT NULL,
  account    VARCHAR(32)    NOT NULL,
  side       VARCHAR(8)     NOT NULL,
  asset      VARCHAR(16)    NOT NULL,
  amount     DECIMAL(38, 18) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_posting_entry_line (posting_id, line),
  INDEX idx_posting_entry_account_asset (account, asset),
  CONSTRAINT fk_posting_entry_posting FOREIGN KEY (posting_id) REFERENCES posting (id),
  CONSTRAINT ck_posting_entry_amount_positive CHECK (amount > 0),
  CONSTRAINT ck_posting_entry_side CHECK (side IN ('DEBIT', 'CREDIT'))
);

CREATE TABLE posting_refusal (
  id          CHAR(36)     NOT NULL,
  exchange_id CHAR(36)     NOT NULL,
  reference   VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
  fingerprint CHAR(64)     NOT NULL,
  reason      VARCHAR(32)  NOT NULL,
  refused_at  DATETIME(6)  NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_posting_refusal_reference (reference),
  INDEX idx_posting_refusal_exchange (exchange_id, refused_at)
);

-- Every reference the Ledger has handled, posted or refused. Its primary key makes a reference unique across both,
-- so two requests with one reference cannot be posted and refused at the same time.
CREATE TABLE posting_reference (
  reference  VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
  handled_at DATETIME(6)  NOT NULL,
  PRIMARY KEY (reference)
);

-- Debits minus credits of each account in each Asset that has an entry.
CREATE VIEW account_balance_view AS
SELECT account,
       asset,
       SUM(CASE side WHEN 'DEBIT' THEN amount ELSE -amount END) AS debit_minus_credit
FROM posting_entry
GROUP BY account, asset;
