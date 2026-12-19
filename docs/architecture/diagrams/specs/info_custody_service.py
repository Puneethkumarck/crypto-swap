from svgkit import Tables

d = Tables("custody-service · data",
           "Deposit Address pool, deposits and transfers. Each deposit and transfer keeps every status in its history.",
           ncols=2)

HIST = ("One row per status, from the first. Primary key: {fk} + position. Cascades on delete.")


def history(fk, parent):
    return [(fk, "", f"→ {parent}"), ("position", "int", "PK"), ("status", "string", ""),
            ("changed_at", "datetime", ""), ("changed_by", "string", ""), ("reason", "string", "")]


d.table("DEPOSIT_ADDRESS_POOL", "t", [
    ("asset", "BTC | ETH | USDT_ERC20 | USDC_ERC20", "PK"),
], note="One row per Asset, seeded by the migration. Has zero or more DEPOSIT_ADDRESS slots.", col=0)
d.table("DEPOSIT_ADDRESS", "t", [
    ("id", "string · internal only, ADR-0020", "PK"), ("asset", "", "→ DEPOSIT_ADDRESS_POOL"),
    ("address", "string? · null while reserved", "UK"),
    ("exchange_id", "string? · Exchange ID holding it, null when free", "UK"),
    ("claimed_until", "datetime · reservation claim", ""), ("issued_at", "datetime", ""),
    ("assigned_at", "datetime", ""), ("version", "bigint", ""),
], note="One slot of the pool. Its address is the address of zero or more DEPOSIT rows; no FK.", col=0)
d.table("DEPOSIT", "b", [
    ("id", "string", "PK"), ("public_id", "string · V6", "UK"),
    ("transfer_id", "string · BitGo transfer ID, with address", "UK"),
    ("address", "string · Deposit Address", "UK"),
    ("exchange_id", "string? · Exchange ID that held the address, null if none", ""),
    ("asset", "string", ""), ("amount", "decimal", ""), ("transaction_hash", "string", ""),
    ("confirmations", "int · last count notified", ""), ("required_confirmations", "int · V7", ""),
    ("status", "SEEN | DROPPED", ""), ("first_seen_at", "datetime", ""), ("updated_at", "datetime", ""),
    ("version", "bigint", ""),
], note="One deposit credited to a Deposit Address, matched by address to zero or one DEPOSIT_ADDRESS. "
        "Returned by zero or more TRANSFER rows through deposit_transfer_id; no FK.", col=0)
d.table("DEPOSIT_STATUS_HISTORY", "b", history("deposit_id", "DEPOSIT"),
        note=HIST.format(fk="deposit_id"), col=0)
d.table("TRANSFER", "a", [
    ("id", "string", "PK"), ("public_id", "string · BitGo sequenceId", "UK"),
    ("idempotency_reference", "string · from RequestTransferCommand", "UK"),
    ("purpose", "string · one of five, see the note", ""),
    ("exchange_id", "string? · Exchange ID, null for an unassigned deposit", ""),
    ("asset", "string", ""), ("amount", "decimal", ""), ("destination_address", "string", ""),
    ("deposit_transfer_id", "string · deposit.transfer_id it moves", ""), ("deposit_address", "string", ""),
    ("returned_deposit_transfer_id", "string · with deposit_address", "UK"), ("status", "string", ""),
    ("requested_at", "datetime", ""), ("claimed_until", "datetime · ADR-0022 claim", ""),
    ("send_attempted_at", "datetime · ADR-0022", ""), ("pending_approval_id", "string", ""),
    ("vendor_transfer_id", "string", ""), ("sent_to_address", "string", ""), ("transaction_hash", "string", ""),
    ("accepted_at", "datetime · V5", ""), ("overdue_alerted_at", "datetime · V5", ""),
    ("overdue_alert_attempts", "int · V5", ""), ("network_fee", "decimal", ""),
    ("network_fee_asset", "string", ""), ("failure_reason", "string", ""), ("settled_at", "datetime", ""),
    ("version", "bigint", ""),
], note="One send through BitGo. purpose: SWEEP_TO_VENUE, REFUND, MOVE_TO_HOLDING, REFUND_FROM_HOLDING or "
        "RETURN_DEPOSIT. A return names the DEPOSIT it moves by deposit_transfer_id and deposit_address; no FK.",
        col=1)
d.table("TRANSFER_STATUS_HISTORY", "a", history("transfer_id", "TRANSFER"),
        note="transfer_id is transfer.id here. " + HIST.format(fk="transfer_id"), col=1)
