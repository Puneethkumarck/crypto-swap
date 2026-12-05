-- The refund of an Exchange that cannot complete (#30). refund_reason says why it is refunded (AMOUNT_OUTSIDE_LIMITS),
-- null until a refund is due. refund is the refund transfer, null until it is requested: a JSON object holding the
-- request's reference, the amount sent and the amount withheld for the network fee (decimal strings) in the deposit's
-- Asset, the Refund Address, its state (REQUESTED, COMPLETED or FAILED) and, once reported, the transaction hash and
-- the network fee (a decimal string) in its own Asset.
ALTER TABLE exchange
  ADD COLUMN refund_reason VARCHAR(32) NULL,
  ADD COLUMN refund        JSON        NULL;
