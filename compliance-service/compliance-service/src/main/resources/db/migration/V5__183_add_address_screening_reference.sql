-- #183: an address screening is keyed by a reference, so that a redelivered request answers its first result and
-- a new reference screens again. Rows screened before references have none, and never answer a reference lookup.
-- The reference compares byte for byte, as the address does.
ALTER TABLE address_screening
  ADD COLUMN reference VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NULL AFTER exchange_id,
  ADD INDEX idx_address_screening_reference (reference, screened_at);
