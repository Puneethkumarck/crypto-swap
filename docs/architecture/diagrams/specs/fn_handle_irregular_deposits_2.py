from svgkit import Board

d = Board("P5 · Irregular deposits · part B: Extra and Cooldown deposits",
          "Read the numbers in order. Each lane is who acts or what is held.")
d.lane("G", "person", "Guest", "x", "Swaps one coin for another, no account")
d.lane("S", "service", "System actions", "a")
d.lane("D", "database", "Data", "b")
d.lane("R", "check", "Rules", "e")
d.lane("P", "workflow", "Other processes", "d", "Connection points")
d.card("P", 0, "From part A: Extra or Cooldown deposit", kind="from", color="d", number=False)
d.card("S", 0, "Record the Extra deposit, start its own Workflow, post it as owed to the Guest", kind="system")
d.card("R", 0, "While an Extra deposit is open, or a Cooldown deposit is under review, the Exchange shows Verifying",
       kind="rule", number=False, span=2)
d.card("P", 1, "If another Asset, or the Exchange in progress: → P7 Extra deposit to return or close",
       kind="next", color="d", number=False)
d.card("S", 1, "If own Asset, Exchange done (a Cooldown deposit): screen the Cooldown deposit", kind="system")
d.card("P", 2, "If hold or refuse: → P7 Held Cooldown deposit", kind="next", color="d", number=False)
d.card("S", 2, "If proceed, none on file: wait in Refund Pending for a Refund Address", kind="system")
d.card("P", 2, "→ P6: Status change", kind="next", color="d")
d.card("R", 2, "Holding-move delay, 7 days by default; only if worth twice the network fee",
       kind="rule", number=False, span=2)
d.card("P", 3, "From P6: Action token, read here", kind="from", color="d", number=False)
d.card("G", 3, "Give a Refund Address on the status page", kind="guest")
d.card("S", 3, "If the delay passed: move the deposit to the holding wallet and release the Deposit Address",
       kind="system")
d.card("D", 3, "Claim on the holding wallet, never expires", kind="data")
d.card("P", 4, "If given after the move: → P7 Late Refund Address", kind="next", color="d", number=False)
d.card("P", 4, "From P7: Return, close, review decision, released address", kind="from", color="d", number=False)
d.card("S", 4, "If proceed with an address on file, one given before the move, or a refund or return from P7: "
       "screen the Refund Address on file again and refund the deposit", kind="system", span=2)
d.card("S", 4, "If the Operator released a late address: refund from the holding wallet", kind="system", span=2)
d.card("S", 6, "Restart the Deposit Address cooldown", kind="system")
