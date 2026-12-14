from svgkit import Tables

d = Tables("venue-service · data",
           "Three aggregates, each with its status history. They meet only through the Exchange ID.", ncols=3)

HIST = "One row per status, from the first. Primary key: parent ID + position. Cascades on delete."


def history(fk, parent):
    return [(fk, "", f"→ {parent}"), ("position", "int", "PK"), ("status", "string", ""),
            ("changed_at", "datetime", ""), ("changed_by", "string", ""), ("reason", "string", "")]


d.table("DEPOSIT_WATCH", "t", [
    ("id", "string", "PK"), ("public_id", "string", "UK"),
    ("exchange_id", "string · Exchange ID, no FK", ""),
    ("idempotency_reference", "string", "UK"),
    ("asset", "string", ""), ("transaction_hash", "string · the sweep's", ""),
    ("status", "WATCHING | CREDITED | FAILED", ""), ("requested_at", "datetime", ""),
    ("credited_amount", "decimal", ""), ("credited_at", "datetime", ""),
    ("failed_checks", "int", ""), ("version", "bigint", ""),
], note="A swept deposit, watched until the Venue credits it. idempotency_reference from WatchDepositCommand. One or more history rows.", col=0)
d.table("DEPOSIT_WATCH_STATUS_HISTORY", "t", history("deposit_watch_id", "DEPOSIT_WATCH"), note=HIST, col=0)

d.table("VENUE_ORDER", "b", [
    ("id", "string", "PK"), ("public_id", "string", "UK"),
    ("exchange_id", "string · Exchange ID, no FK", ""),
    ("idempotency_reference", "string", "UK"),
    ("send_asset", "string", ""), ("amount", "decimal · send_asset", ""), ("receive_asset", "string", ""),
    ("status", "PLACE_TRIGGERED | _COMPLETED | _FAILED", ""),
    ("requested_at", "datetime", ""), ("claimed_until", "datetime · ADR-0022 claim", ""),
    ("placement_attempted_at", "datetime", ""), ("venue_order_reference", "string · Binance order ID", ""),
    ("sold", "decimal · send_asset", ""), ("proceeds", "decimal · receive_asset", ""),
    ("venue_fee", "decimal · receive_asset", ""), ("tradable_remainder", "decimal · send_asset, V4", ""),
    ("failure_reason", "string", ""), ("settled_at", "datetime", ""), ("version", "bigint", ""),
], note="One Venue Order placed on the Venue for an Exchange. idempotency_reference from PlaceVenueOrderCommand. One or more history rows.", col=1)
d.table("VENUE_ORDER_STATUS_HISTORY", "b", history("venue_order_id", "VENUE_ORDER"), note=HIST, col=1)

d.table("VENUE_WITHDRAWAL", "a", [
    ("id", "string", "PK"), ("public_id", "string", "UK"),
    ("exchange_id", "string · Exchange ID, no FK", ""),
    ("idempotency_reference", "string", "UK"),
    ("asset", "string", ""), ("amount", "decimal", ""), ("address", "string · Recipient or Refund", ""),
    ("status", "string", ""), ("requested_at", "datetime", ""),
    ("claimed_until", "datetime · ADR-0022 claim", ""), ("send_attempted_at", "datetime", ""),
    ("venue_withdrawal_reference", "string", ""), ("transaction_hash", "string", ""), ("fee", "decimal", ""),
    ("failure_reason", "string", ""), ("failed_checks", "int", ""), ("settled_at", "datetime", ""),
    ("version", "bigint", ""),
], note="A payout to the Recipient Address or a return to the Refund Address. public_id is Binance's withdrawOrderId; idempotency_reference from WithdrawCommand. One or more history rows.", col=2)
d.table("VENUE_WITHDRAWAL_STATUS_HISTORY", "a", history("venue_withdrawal_id", "VENUE_WITHDRAWAL"), note=HIST, col=2)
