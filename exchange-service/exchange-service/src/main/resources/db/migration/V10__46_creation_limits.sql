-- The limits on creating Exchanges per IP address (#46, ADR-0027). ip_key is the HMAC-SHA256 of the address the
-- ingress set in X-Client-IP, as lower-case hex; the address itself is never stored.

-- One row per creation attempt, for the rate limit: counted per key within the window, and deleted by the clean-up
-- job once older than it.
CREATE TABLE exchange_creation_attempt (
  id           CHAR(36)     NOT NULL,
  ip_key       CHAR(64)     NOT NULL,
  attempted_at TIMESTAMP(6) NOT NULL,
  PRIMARY KEY (id),
  INDEX idx_exchange_creation_attempt_key_time (ip_key, attempted_at),
  INDEX idx_exchange_creation_attempt_time (attempted_at)
);

-- The key of the address that created the Exchange, held until it is funded or expired, for the cap on Exchanges
-- waiting for a deposit. No view selects it.
ALTER TABLE exchange
  ADD COLUMN creation_ip_key CHAR(64) NULL AFTER refund,
  ADD INDEX idx_exchange_creation_ip_key (creation_ip_key);

-- ShedLock's lock table: a scheduled job runs on one replica at a time.
CREATE TABLE shedlock (
  name       VARCHAR(64)  NOT NULL,
  lock_until TIMESTAMP(3) NOT NULL,
  locked_at  TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  locked_by  VARCHAR(255) NOT NULL,
  PRIMARY KEY (name)
);
