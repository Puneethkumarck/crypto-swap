-- A deposit is a standard aggregate from #76, when its drop is published: a public ID that stays in
-- custody-service, its status (SEEN, or DROPPED once the vendor reports its transfer removed,
-- failed or replaced) copied from the last history entry, and the history itself. Every deposit
-- recorded before is SEEN since it was first seen.
ALTER TABLE deposit
  ADD COLUMN public_id CHAR(36)    NULL AFTER id,
  ADD COLUMN status    VARCHAR(16) NOT NULL DEFAULT 'SEEN' AFTER confirmations;

UPDATE deposit SET public_id = UUID() WHERE public_id IS NULL;

ALTER TABLE deposit
  MODIFY COLUMN public_id CHAR(36) NOT NULL,
  ALTER COLUMN status DROP DEFAULT,
  ADD CONSTRAINT uq_deposit_public_id UNIQUE (public_id);

CREATE TABLE deposit_status_history (
  deposit_id CHAR(36)     NOT NULL,
  position   INT          NOT NULL,
  status     VARCHAR(16)  NOT NULL,
  changed_at TIMESTAMP(6) NOT NULL,
  changed_by VARCHAR(64)  NOT NULL,
  reason     VARCHAR(255) NULL,
  PRIMARY KEY (deposit_id, position),
  CONSTRAINT fk_deposit_status_history_deposit FOREIGN KEY (deposit_id)
    REFERENCES deposit (id) ON DELETE CASCADE
);

INSERT INTO deposit_status_history (deposit_id, position, status, changed_at, changed_by)
SELECT id, 0, 'SEEN', first_seen_at, 'system' FROM deposit;
