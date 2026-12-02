-- One row per scope an operator ever paused (#35): ALL, or one ordered pair such as BTC-ETH. status is
-- the last entry of the pause's history, kept here for listing what is paused. The unique scope settles
-- two first pauses of the same scope at once.
CREATE TABLE exchange_creation_pause (
  id        CHAR(36)    NOT NULL,
  public_id CHAR(36)    NOT NULL,
  scope     VARCHAR(16) NOT NULL,
  status    VARCHAR(16) NOT NULL,
  version   BIGINT      NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uq_exchange_creation_pause_public_id UNIQUE (public_id),
  CONSTRAINT uq_exchange_creation_pause_scope UNIQUE (scope)
);

-- Every status a creation pause has had, in order, with the operator who changed it and why; written only
-- through the pause's repository.
CREATE TABLE exchange_creation_pause_history (
  creation_pause_id CHAR(36)     NOT NULL,
  position          INT          NOT NULL,
  status            VARCHAR(16)  NOT NULL,
  changed_at        TIMESTAMP(6) NOT NULL,
  changed_by        VARCHAR(64)  NOT NULL,
  reason            VARCHAR(255) NOT NULL,
  PRIMARY KEY (creation_pause_id, position),
  CONSTRAINT fk_exchange_creation_pause_history_pause FOREIGN KEY (creation_pause_id)
    REFERENCES exchange_creation_pause (id) ON DELETE CASCADE
);

-- The scopes paused now, each with the entry of its history that paused it, for the paged list of what is
-- paused (Architecture standard: lists read a view, never the aggregate). scope_order puts all pairs
-- first; the pairs follow by reference.
CREATE VIEW exchange_creation_pause_view AS
SELECT p.id,
       p.scope,
       CASE WHEN p.scope = 'ALL' THEN 0 ELSE 1 END AS scope_order,
       h.changed_by AS paused_by,
       h.reason,
       h.changed_at AS paused_at
FROM exchange_creation_pause p
JOIN exchange_creation_pause_history h
  ON h.creation_pause_id = p.id
 AND h.position = (SELECT MAX(last.position) FROM exchange_creation_pause_history last
                   WHERE last.creation_pause_id = p.id)
WHERE p.status = 'PAUSED';

-- The audit trail of operator actions (#3, story 74), each against its subject: a type such as CREATION
-- and a reference within it such as BTC-ETH. Rows are written once and never changed; they are read per
-- subject, newest first.
CREATE TABLE exchange_operator_action (
  id           CHAR(36)     NOT NULL,
  public_id    CHAR(36)     NOT NULL,
  operator     VARCHAR(64)  NOT NULL,
  action       VARCHAR(32)  NOT NULL,
  subject_type VARCHAR(16)  NOT NULL,
  subject      VARCHAR(64)  NOT NULL,
  reason       VARCHAR(255) NOT NULL,
  acted_at     TIMESTAMP(6) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uq_exchange_operator_action_public_id UNIQUE (public_id),
  INDEX idx_exchange_operator_action_subject (subject_type, subject, acted_at, id)
);
