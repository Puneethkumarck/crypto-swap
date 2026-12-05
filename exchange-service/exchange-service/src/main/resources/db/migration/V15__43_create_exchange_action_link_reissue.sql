-- Each reissue of an Exchange's action link by an operator (#43), one per Exchange and operator's Idempotency-Key, so
-- a retry is answered as it was. email is the address the operator entered, kept so a disputed refund can be traced
-- to where the link went; it is not the Exchange's email. outcome, message_id and settled_at are written once the
-- email vendor answered: SENT with its message ID, or UNDELIVERABLE. The token itself is in exchange_action_token, as
-- a hash only. The key compares case and all, as the operator's client sent it.
CREATE TABLE exchange_action_link_reissue (
  exchange_id     CHAR(36)     NOT NULL,
  idempotency_key VARCHAR(36)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  email           VARCHAR(254) NOT NULL,
  reason          VARCHAR(255) NOT NULL,
  requested_at    TIMESTAMP(6) NOT NULL,
  outcome         VARCHAR(16)  NULL,
  message_id      VARCHAR(64)  NULL,
  settled_at      TIMESTAMP(6) NULL,
  PRIMARY KEY (exchange_id, idempotency_key),
  CONSTRAINT fk_exchange_action_link_reissue_exchange FOREIGN KEY (exchange_id)
    REFERENCES exchange (id) ON DELETE CASCADE
);
