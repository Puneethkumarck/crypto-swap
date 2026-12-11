-- Every retry an operator ordered of an unassigned deposit's refused Posting (#121), in order. posting is DEPOSIT
-- or RETURN, and return_attempt names the return whose Posting was retried (null for DEPOSIT). The count of earlier
-- retries of the same Posting numbers the reference of the next request. The Idempotency-Key names one retry for
-- good, so a repeat of any earlier retry is answered as a replay (Architecture standard, Idempotency keys).
CREATE TABLE exchange_unassigned_deposit_posting_retry (
  unassigned_deposit_id CHAR(36)     NOT NULL,
  position              INT          NOT NULL,
  idempotency_key       VARCHAR(36)  NOT NULL,
  posting               VARCHAR(16)  NOT NULL,
  return_attempt        INT          NULL,
  reason                VARCHAR(255) NOT NULL,
  requested_by          VARCHAR(64)  NOT NULL,
  PRIMARY KEY (unassigned_deposit_id, position),
  CONSTRAINT uq_exchange_unassigned_deposit_posting_retry_key UNIQUE (unassigned_deposit_id, idempotency_key),
  CONSTRAINT fk_exchange_unassigned_deposit_posting_retry_deposit FOREIGN KEY (unassigned_deposit_id)
    REFERENCES exchange_unassigned_deposit (id) ON DELETE CASCADE
);
