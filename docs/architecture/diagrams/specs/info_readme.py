from svgkit import Stack

d = Stack("crypto-swap · Information · who owns which tables",
          "Each band is one service's MySQL database. A chip names a group this group refers to; only → Exchanges in Guest access is a foreign key.")


def box(col, name, tables, refs, color, db, icon="database"):
    return dict(col=col, span=4, icon=icon, name=name, tech=f"[{db} · MySQL]", desc=tables,
                chips=[f"→ {r}" for r in refs], color=color)


H = 118
d.layer(1, "exchange", [
    box(0, "Exchanges", "exchange, exchange_stage_history, exchange_extra_deposit",
        ["Deposit Address pool", "Deposits"], "a", "exchange_service"),
    box(4, "Guest access", "exchange_action_token, exchange_notice, exchange_action_link_reissue",
        ["Exchanges (FK)"], "a", "exchange_service"),
    box(8, "Creation guard", "exchange_creation_request, exchange_creation_attempt, exchange_creation_pause, exchange_creation_pause_history",
        ["Exchanges"], "a", "exchange_service"),
], height=148)
d.layer(1, "exchange", [
    box(0, "Operator trail", "exchange_operator_action", ["Exchanges"], "a", "exchange_service"),
    box(4, "Unassigned deposits", "exchange_unassigned_deposit and its history, return orders, Posting retries",
        ["Deposits"], "a", "exchange_service"),
    box(8, "Write-offs", "exchange_write_off and its history and orders", ["Exchanges", "Unassigned deposits"], "a", "exchange_service"),
], height=H)
d.layer(2, "custody", [
    box(0, "Deposit Address pool", "deposit_address_pool, deposit_address", ["Exchanges"], "b", "custody_service"),
    box(4, "Deposits", "deposit, deposit_status_history", ["Exchanges"], "b", "custody_service"),
    box(8, "Transfers", "transfer, transfer_status_history", ["Exchanges", "Deposits"], "b", "custody_service"),
], height=H)
d.layer(3, "venue", [
    box(0, "Deposit watches", "deposit_watch and its history", ["Exchanges"], "b", "venue_service"),
    box(4, "Venue Orders", "venue_order and its history", ["Exchanges"], "b", "venue_service"),
    box(8, "Withdrawals", "venue_withdrawal and its history", ["Exchanges"], "b", "venue_service"),
], height=H)
d.layer(4, "ledger, compliance", [
    box(0, "Postings", "posting, posting_entry, posting_refusal, posting_reference",
        ["Exchanges", "Deposit Address pool", "Write-offs"], "c", "ledger_service"),
    box(4, "Screenings", "address_screening, deposit_screening", ["Exchanges", "Unassigned deposits"], "c", "compliance_service"),
    box(8, "Reviews", "review_decision, kyc_document", ["Exchanges"], "c", "compliance_service"),
], groups=[("ledger_service", 0, 4), ("compliance_service", 4, 8)], height=160)
