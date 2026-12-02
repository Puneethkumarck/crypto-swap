-- A transfer the custody vendor accepted (SEND_COMPLETED) waits for its send to confirm on chain
-- (CONFIRMATION_COMPLETED, CONFIRMATION_FAILED), whose names need longer status columns (#85).
-- accepted_at: when the vendor accepted the send; the overdue job alerts on sends accepted longer
-- ago than the confirmation deadline, once each, and records it in overdue_alerted_at.
-- overdue_alert_attempts counts the job's failed attempts to record that alert; at max-attempts
-- it gives the alert up. A webhook about a send finds its transfer by vendor_transfer_id or
-- transaction_hash, which a replacement of the send overwrites.
ALTER TABLE transfer
  MODIFY status VARCHAR(32) NOT NULL,
  ADD COLUMN accepted_at TIMESTAMP(6) NULL AFTER transaction_hash,
  ADD COLUMN overdue_alerted_at TIMESTAMP(6) NULL AFTER accepted_at,
  ADD COLUMN overdue_alert_attempts INT NOT NULL DEFAULT 0 AFTER overdue_alerted_at,
  ADD INDEX ix_transfer_status_accepted_at (status, accepted_at),
  ADD INDEX ix_transfer_vendor_transfer_id (vendor_transfer_id),
  ADD INDEX ix_transfer_transaction_hash (transaction_hash);

ALTER TABLE transfer_status_history
  MODIFY status VARCHAR(32) NOT NULL;
