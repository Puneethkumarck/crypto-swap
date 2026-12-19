from svgkit import Tables

d = Tables("exchange-service · data",
           "18 tables in five groups. The Exchange keeps most child values on its own row as JSON.", ncols=2)


def history(fk, parent, by="string"):
    return [(fk, "", f"→ {parent}"), ("position", "int", "PK"), ("status", "string", ""),
            ("changed_at", "datetime", ""), ("changed_by", by, ""), ("reason", "string", "")]


# ---- column 0: the Exchange, Guest access, Creation guard ----
d.table("EXCHANGE", "a", [
    ("id", "string · time-ordered, internal", "PK"), ("public_id", "string · the Exchange ID", "UK"),
    ("channel", "string · with idempotency_key", "UK"), ("idempotency_key", "string · with channel", "UK"),
    ("send_asset", "string", ""), ("receive_asset", "string", ""), ("side", "string", ""),
    ("send_amount", "decimal", ""), ("receive_amount", "decimal · Estimate at creation", ""),
    ("recipient_address", "string", ""), ("refund_address", "string?", ""), ("email", "string?", ""),
    ("action_secret_hash", "string · ADR-0009", ""), ("deposit_address", "string", ""),
    ("deposit_deadline", "datetime", ""), ("created_at", "datetime", ""),
    ("stage", "string · copy of last history entry", ""), ("version", "bigint · optimistic lock", ""),
    ("deposit", "json · V2, the Exchange's own deposit", ""),
    ("deposit_candidates", "json · V23, unconfirmed same-Asset transfers", ""),
    ("sweep", "json · V6", ""), ("venue_orders", "json · V7, array, one per Venue Order", ""),
    ("payout", "json · V8", ""), ("refund_reason", "string · V9", ""), ("refund", "json · V9", ""),
    ("approval", "json · V12", ""), ("review", "json · V18", ""), ("holding_move", "json · V17", ""),
    ("venue_return", "json · V20", ""), ("recovery_orders", "json · V20", ""),
    ("refused_postings", "json · V20, refused references", ""),
    ("refund_address_orders", "json · V14", ""), ("held_refund_address_orders", "json · V22", ""),
    ("held_refund_address", "string · V20", ""), ("refund_address_idempotency_key", "string · V11", ""),
    ("refund_screening", "json · V28", ""), ("deposit_address_cooldown", "json · V16", ""),
    ("creation_ip_key", "string · V10, HMAC of IP", ""),
    ("open_extra_deposits", "int · V23, Verifying overlay count", ""),
    ("refund_pending_extra_deposits", "int · V26, Refund Pending overlay count", ""),
    ("deposit_transaction_hash", "string · generated from deposit", ""),
    ("sweep_transaction_hash", "string · generated", ""), ("payout_transaction_hash", "string · generated", ""),
    ("refund_transaction_hash", "string · generated", ""),
    ("holding_move_transaction_hash", "string · generated", ""),
    ("venue_return_transaction_hash", "string · generated", ""),
], note="One Exchange: the aggregate root. Child tables point at id; other services store public_id, "
        "the Exchange ID.", col=0)
d.table("EXCHANGE_STAGE_HISTORY", "a", history("exchange_id", "EXCHANGE")[:2] + [("stage", "string", "")]
        + history("exchange_id", "EXCHANGE")[3:],
        note="Every Stage the Exchange has had, from the first: one or more per Exchange. "
             "Primary key: exchange_id + position.", col=0)
d.table("EXCHANGE_ACTION_TOKEN", "t", [
    ("id", "string", "PK"), ("exchange_id", "", "→ EXCHANGE"), ("token_hash", "string", "UK"),
    ("purpose", "string", ""), ("issued_at", "datetime", ""),
], note="Guest access: the hash of an action token an Exchange issued. Zero or more per Exchange.", col=0)
d.table("EXCHANGE_NOTICE", "t", [
    ("exchange_id", "", "→ EXCHANGE"), ("kind", "string", "PK"),
    ("outcome", "SENT | UNDELIVERABLE", ""), ("message_id", "string · Postmark message ID", ""),
    ("recorded_at", "datetime", ""),
], note="Guest access: a notice the Exchange was sent. Zero or more per Exchange. "
        "Primary key: exchange_id + kind.", col=0)
d.table("EXCHANGE_ACTION_LINK_REISSUE", "t", [
    ("exchange_id", "", "→ EXCHANGE"), ("idempotency_key", "string", "PK"),
    ("email", "string · address the operator typed", ""), ("reason", "string", ""),
    ("requested_at", "datetime", ""), ("outcome", "string", ""), ("message_id", "string", ""),
    ("settled_at", "datetime", ""),
], note="Guest access: an operator reissued the action link. Zero or more per Exchange. "
        "Primary key: exchange_id + idempotency_key.", col=0)
d.table("EXCHANGE_CREATION_REQUEST", "n", [
    ("id", "string", "PK"), ("channel", "string · with idempotency_key", "UK"),
    ("idempotency_key", "string", "UK"), ("payload_hash", "string", ""),
    ("exchange_id", "string · Exchange ID, set before the Exchange exists", ""),
], note="Creation guard: binds a channel and key to a new Exchange ID. Names zero or one EXCHANGE by "
        "public_id; no FK.", col=0)
d.table("EXCHANGE_CREATION_ATTEMPT", "n", [
    ("id", "string", "PK"), ("ip_key", "string · HMAC-SHA256 of client IP", ""),
    ("attempted_at", "datetime", ""),
], note="Creation guard: one creation request counted under its keyed IP hash.", col=0)
d.table("EXCHANGE_CREATION_PAUSE", "n", [
    ("id", "string", "PK"), ("public_id", "string", "UK"),
    ("scope", "string · ALL or a pair such as BTC-ETH", "UK"), ("status", "PAUSED | RESUMED", ""),
    ("version", "bigint", ""),
], note="Creation guard: a pause of all creation or of one pair. One or more history rows.", col=0)
d.table("EXCHANGE_CREATION_PAUSE_HISTORY", "n",
        history("creation_pause_id", "EXCHANGE_CREATION_PAUSE", "string · operator"),
        note="Every status of a pause, from the first. Primary key: creation_pause_id + position.", col=0)

# ---- column 1: Extra deposits, operator records, Unassigned deposits, Write-offs ----
d.table("EXCHANGE_EXTRA_DEPOSIT", "a", [
    ("exchange_id", "", "→ EXCHANGE"), ("position", "int", "PK"), ("public_id", "string", "UK"),
    ("kind", "IRREGULAR | COOLDOWN", ""),
    ("transfer_id", "string · vendor transfer, unique per Exchange", "UK"),
    ("transaction_hash", "string", ""), ("amount", "decimal", ""), ("asset", "string", ""),
    ("confirmations", "int", ""), ("required_confirmations", "int", ""), ("below_minimum", "boolean", ""),
    ("result_delayed", "boolean", ""), ("first_seen_at", "datetime", ""), ("dropped_at", "datetime", ""),
    ("awaiting_address_since", "datetime", ""), ("status", "string", ""),
    ("held_on", "string · screening reference", ""), ("status_history", "json", ""), ("orders", "json", ""),
    ("review_actions", "json", ""), ("deposit_return", "json", ""), ("holding_move", "json", ""),
    ("holding_refund", "json", ""), ("refund_screening", "json", ""),
], note="An Extra deposit the Exchange holds: zero or more per Exchange. "
        "Primary key: exchange_id + position.", col=1)
d.table("EXCHANGE_OPERATOR_ACTION", "x", [
    ("id", "string", "PK"), ("public_id", "string", "UK"), ("operator", "string", ""),
    ("action", "string · with subject_type, subject, idempotency_key", "UK"),
    ("subject_type", "string", "UK"),
    ("subject", "string · Exchange ID, pair, deposit or write-off ID", "UK"),
    ("idempotency_key", "string? · V18", "UK"), ("reason", "string", ""), ("acted_at", "datetime", ""),
], note="One operator action. Its subject names zero or one EXCHANGE by Exchange ID; no FK.", col=1)
d.table("EXCHANGE_UNASSIGNED_DEPOSIT", "b", [
    ("id", "string", "PK"), ("public_id", "string", "UK"),
    ("deposit_key", "string · hash of transfer_id and deposit_address", "UK"),
    ("transfer_id", "string · with deposit_address", "UK"), ("deposit_address", "string", "UK"),
    ("transaction_hash", "string", ""), ("asset", "string", ""), ("amount", "decimal", ""),
    ("confirmations", "int", ""), ("required_confirmations", "int", ""), ("first_seen_at", "datetime", ""),
    ("dropped_at", "datetime", ""), ("status", "string", ""),
    ("deposit_return", "json · latest return", ""), ("version", "bigint", ""),
], note="A deposit to an address no Exchange holds. Shares deposit_address with zero or more "
        "EXCHANGE_WRITE_OFF rows; no FK.", col=1)
d.table("EXCHANGE_UNASSIGNED_DEPOSIT_HISTORY", "b",
        history("unassigned_deposit_id", "EXCHANGE_UNASSIGNED_DEPOSIT"),
        note="Every status, from the first. Primary key: unassigned_deposit_id + position.", col=1)
d.table("EXCHANGE_UNASSIGNED_DEPOSIT_RETURN_ORDER", "b", [
    ("unassigned_deposit_id", "", "→ EXCHANGE_UNASSIGNED_DEPOSIT"), ("position", "int", "PK"),
    ("idempotency_key", "string · unique per deposit", "UK"), ("destination_address", "string", ""),
    ("reason", "string", ""), ("requested_by", "string", ""),
], note="An operator asks for a return: zero or more per deposit. "
        "Primary key: unassigned_deposit_id + position.", col=1)
d.table("EXCHANGE_UNASSIGNED_DEPOSIT_POSTING_RETRY", "b", [
    ("unassigned_deposit_id", "", "→ EXCHANGE_UNASSIGNED_DEPOSIT"), ("position", "int", "PK"),
    ("idempotency_key", "string · unique per deposit", "UK"), ("posting", "DEPOSIT | RETURN", ""),
    ("return_attempt", "int", ""), ("reason", "string", ""), ("requested_by", "string", ""),
], note="An operator retries a Posting: zero or more per deposit. "
        "Primary key: unassigned_deposit_id + position.", col=1)
d.table("EXCHANGE_WRITE_OFF", "e", [
    ("id", "string", "PK"), ("public_id", "string", "UK"),
    ("origin", "string · what caused the loss", "UK"), ("exchange_id", "string? · Exchange ID", ""),
    ("deposit_address", "string?", ""), ("asset", "string", ""), ("amount", "decimal", ""),
    ("credited_account", "string · Ledger account the coins left", ""), ("reason", "string", ""),
    ("created_at", "datetime", ""), ("status", "string", ""), ("version", "bigint", ""),
], note="A loss to write off. One of exchange_id and deposit_address is set: it names zero or one EXCHANGE "
        "by public_id, or shares deposit_address with an EXCHANGE_UNASSIGNED_DEPOSIT; no FK.", col=1)
d.table("EXCHANGE_WRITE_OFF_HISTORY", "e", history("write_off_id", "EXCHANGE_WRITE_OFF"),
        note="Every status, from the first. Primary key: write_off_id + position.", col=1)
d.table("EXCHANGE_WRITE_OFF_ORDER", "e", [
    ("write_off_id", "", "→ EXCHANGE_WRITE_OFF"), ("position", "int", "PK"),
    ("idempotency_key", "string · unique per write-off", "UK"), ("action", "APPROVE | REJECT | RETRY", ""),
    ("reason", "string", ""), ("requested_by", "string", ""),
], note="An operator approves, rejects or retries: zero or more per write-off. "
        "Primary key: write_off_id + position.", col=1)
