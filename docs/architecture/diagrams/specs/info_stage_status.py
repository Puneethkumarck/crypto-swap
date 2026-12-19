from svgkit import Board

TRIO = ("TRIGGERED", "COMPLETED", "FAILED")


def trio(prefix):
    return [f"{prefix}_{s}" for s in TRIO]


# Status -> (colour, icon, sub-label, [(column, [Stages top to bottom])])
LANES = [
    ("Waiting", "n", "clock", "first Stage", [(0, ["AWAITING_DEPOSIT"])]),
    ("Expired", "n", "clock", "not final: a late deposit goes on", [(0, ["EXPIRED"])]),
    ("Confirming", "a", "check", "after Waiting or Expired", [
        (0, ["DEPOSIT_CONFIRMING", "DEPOSIT_CONFIRMED"]), (1, trio("DEPOSIT_POSTING")),
        (2, trio("DEPOSIT_SCREENING"))]),
    ("Verifying", "x", "eye", "if screening holds; also an overlay", [
        (0, ["DEPOSIT_HELD"]), (1, ["DEPOSIT_RELEASED", "DEPOSIT_REFUSED"])]),
    ("Awaiting Approval", "x", "person", "after screening", [(0, ["AWAITING_APPROVAL"])]),
    ("Exchanging", "a", "swap", "after screening, release or approval", [
        (0, trio("SWEEP")), (1, trio("VENUE_CREDIT")), (2, trio("SWEEP_POSTING")),
        (3, trio("VENUE_ORDER")), (4, trio("VENUE_ORDER_POSTING"))]),
    ("Sending", "a", "outbox", "after the Venue Order or its Posting", [
        (0, ["PAYOUT_TRIGGERED", "PAYOUT_FAILED"])]),
    ("Finished", "b", "check", "final", [(0, ["PAYOUT_COMPLETED"]), (1, trio("PAYOUT_POSTING"))]),
    ("Refund Pending", "c", "clock", "also an overlay", [
        (0, ["REFUND_ADDRESS_MISSING", "VENUE_RETURN_ADDRESS_MISSING", "UNAPPROVED_REFUND_TRIGGERED"]),
        (1, trio("HOLDING_MOVE")), (2, trio("HOLDING_POSTING")), (3, trio("REFUND_SCREENING")),
        (4, ["HOLDING_REFUND_TRIGGERED"])]),
    ("Failed", "e", "gear", "not final: coins on the way back", [
        (0, trio("VENUE_SELL_BACK")), (1, trio("VENUE_SELL_BACK_POSTING")),
        (2, trio("VENUE_RETURN_SHORTFALL")), (3, trio("VENUE_RETURN_SURPLUS_POSTING")),
        (4, ["REFUND_TRIGGERED", "REFUND_FAILED", "REFUND_UNAVAILABLE"]),
        (5, ["VENUE_RETURN_TRIGGERED", "VENUE_RETURN_FAILED"])]),
    ("Refunded", "b", "check", "final", [
        (0, ["REFUND_COMPLETED"]), (1, trio("REFUND_POSTING")), (2, ["VENUE_RETURN_COMPLETED"]),
        (3, trio("VENUE_RETURN_POSTING"))]),
]

COUNTS = [1, 1, 8, 3, 1, 15, 2, 4, 13, 17, 8]
stages = [s for lane in LANES for _, col in lane[4] for s in col]
assert len(LANES) == 11 and len(stages) == 73 and len(set(stages)) == 73, len(stages)
assert [sum(len(c) for _, c in lane[4]) for lane in LANES] == COUNTS

d = Board("Exchange Stages by the Status the Guest sees",
          "A lane is a Status; its cards are the Stages that map to it, in time order: left to right, "
          "then top to bottom in a column.")
for i, (status, color, ic, sub, cols) in enumerate(LANES):
    d.lane(i, ic, status, color, sub)
    for col, names in cols:
        for name in names:
            d.card(i, col, name.lower().replace("_", " "), number=False)
