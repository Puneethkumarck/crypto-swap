from svgkit import Board

d = Board("P3 · Execute an Exchange · part A: deposit, screen, re-check",
          "Read the numbers in order. Each lane is who acts or what is held.")
d.lane("G", "person", "Guest", "x", "Has the Deposit Address")
d.lane("S", "service", "System actions", "a")
d.lane("D", "database", "Data", "b")
d.lane("R", "check", "Rules", "e")
d.lane("P", "workflow", "Other processes", "d", "Connection points")
d.card("P", 0, "From P2: Exchange ID, Deposit Address, deadline", kind="from", color="d", number=False)
d.card("G", 0, "Send coins from own wallet to the Deposit Address", kind="guest")
d.card("S", 1, "Learn of the transfer from the custody vendor and match it to an Exchange", kind="system")
d.card("D", 1, "Deposit notification", kind="data")
d.card("P", 1, "If another Asset, second transfer, no Exchange: → P5 Deposit not taken by the Exchange",
       kind="next", color="d", number=False)
d.card("S", 2, "Record the deposit and wait for confirmations", kind="system")
d.card("R", 2, "Confirmations per Asset; a dropped deposit returns the Exchange to Waiting", kind="rule", number=False, span=2)
d.card("P", 2, "From P5: Late deposit", kind="from", color="d", number=False)
d.card("S", 3, "Post the deposit as owed to the Guest", kind="system")
d.card("S", 4, "Screen the deposit", kind="system")
d.card("D", 4, "Screening decision: proceed, hold or refuse", kind="data")
d.card("P", 4, "If hold: → P7 Held review, stopped step", kind="next", color="d", number=False)
d.card("P", 4, "If refuse: → P4 Refund reason", kind="next", color="d", number=False)
d.card("S", 5, "If proceed: check the amount against fresh limits; compare a fresh Estimate with the original",
       kind="system", span=2)
d.card("R", 5, "Drift over the threshold, 2% by default, against the Guest: Awaiting Approval for 24 hours",
       kind="rule", number=False, span=2)
d.card("P", 5, "If outside limits: → P4 Refund reason", kind="next", color="d", number=False)
d.card("P", 5, "From P7: Release decision, retry order", kind="from", color="d", number=False)
d.card("G", 6, "If drifted: approve or decline the new Estimate with the action secret or token", kind="guest", span=2)
d.card("P", 6, "From P6: Action token, read here", kind="from", color="d", number=False)
d.card("P", 7, "If within threshold or approved: → part B Deposit cleared for the sweep", kind="next", color="d")
d.card("P", 7, "If declined or no answer: → P4 Refund reason", kind="next", color="d", number=False)
