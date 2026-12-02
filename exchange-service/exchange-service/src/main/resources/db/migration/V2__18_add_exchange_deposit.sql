-- The deposit an Exchange recorded (#18), null until custody-service reports one: the vendor's transfer ID, the
-- transaction hash, the amount received in its Asset, the confirmations reached, and the confirmations its Asset
-- needed when it was first seen. Either every column is set or none is.
ALTER TABLE exchange
  ADD COLUMN deposit_transfer_id            VARCHAR(64)     NULL,
  ADD COLUMN deposit_transaction_hash       VARCHAR(128)    NULL,
  ADD COLUMN deposit_amount                 DECIMAL(38, 18) NULL,
  ADD COLUMN deposit_asset                  VARCHAR(16)     NULL,
  ADD COLUMN deposit_confirmations          INT             NULL,
  ADD COLUMN deposit_required_confirmations INT             NULL;
