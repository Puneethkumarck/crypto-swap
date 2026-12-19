from svgkit import Board

d = Board("P7 · Operate · part B: deposits, losses and creation",
          "Read the numbers in order. Each lane is who acts or what is held. Stacked Operator cards are alternatives.")
d.lane("O", "operator", "Operator", "x", "Internal; admitted by key")
d.lane("S", "service", "System actions", "a")
d.lane("D", "database", "Data", "b")
d.lane("R", "check", "Rules", "e")
d.lane("P", "workflow", "Other processes", "d", "Connection points")
d.card("P", 0, "From P5: Deposit to return or close, held Cooldown deposit, late Refund Address, pending Write-off",
       kind="from", color="d", number=False)
d.card("P", 0, "From P3: Shortfall Write-off", kind="from", color="d", number=False)
d.card("O", 0, "List Unassigned deposits, Write-offs and pauses", kind="operator")
d.card("D", 0, "Write-off", kind="data")
d.card("O", 1, "Return or close an Extra deposit; return an Unassigned deposit", kind="operator")
d.card("O", 1, "Decide a held Cooldown deposit: refund, keep or screen again; record the report", kind="operator")
d.card("O", 1, "Release or refuse a late Refund Address", kind="operator")
d.card("O", 1, "Approve or reject a pending Write-off", kind="operator")
d.card("O", 1, "Pause or resume creation for all pairs or one pair", kind="operator")
d.card("S", 2, "If approved: post the approved loss to LOSSES", kind="system")
d.card("R", 2, "Only an operator's approval posts a loss (ADR-0031)", kind="rule", number=False)
d.card("D", 2, "Creation pause", kind="data")
d.card("S", 3, "Record the operator action with the change", kind="system")
d.card("D", 3, "Operator action record", kind="data")
d.card("P", 3, "After a return, close, decision or release: → P5 Return, close, review decision, released address",
       kind="next", color="d", number=False)
d.card("P", 3, "After a pause: → P2 Creation pause", kind="next", color="d", number=False)
