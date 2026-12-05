-- The hash of every action token made for an Exchange (ADR-0009, #41): a Guest presents a token in place of the
-- action secret. The token itself is never stored. purpose says what it was made for, such as the email notice
-- that carries it. Tokens do not expire and are never deleted while their Exchange is kept.
CREATE TABLE exchange_action_token (
  id          CHAR(36)     NOT NULL,
  exchange_id CHAR(36)     NOT NULL,
  token_hash  CHAR(64)     NOT NULL,
  purpose     VARCHAR(32)  NOT NULL,
  issued_at   TIMESTAMP(6) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uq_exchange_action_token_hash UNIQUE (token_hash),
  INDEX idx_exchange_action_token_exchange (exchange_id),
  CONSTRAINT fk_exchange_action_token_exchange FOREIGN KEY (exchange_id)
    REFERENCES exchange (id) ON DELETE CASCADE
);

-- Each email notice an Exchange was sent, or the vendor would not deliver to its recipient (#41): at most one of each
-- kind per Exchange, so a redelivered Status change sends nothing. message_id is the vendor's ID of a sent message.
CREATE TABLE exchange_notice (
  exchange_id CHAR(36)     NOT NULL,
  kind        VARCHAR(32)  NOT NULL,
  outcome     VARCHAR(16)  NOT NULL,
  message_id  VARCHAR(64)  NULL,
  recorded_at TIMESTAMP(6) NOT NULL,
  PRIMARY KEY (exchange_id, kind),
  CONSTRAINT fk_exchange_notice_exchange FOREIGN KEY (exchange_id)
    REFERENCES exchange (id) ON DELETE CASCADE
);
