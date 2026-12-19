from svgkit import Board

d = Board("P5 · Irregular deposits · part A: sort, late and Unassigned deposits",
          "Read the numbers in order. Each lane is who acts or what is held.")
d.lane("X", "person", "Sender", "x", "External, unknown: whoever sent the coins")
d.lane("S", "service", "System actions", "a")
d.lane("D", "database", "Data", "b")
d.lane("R", "check", "Rules", "e")
d.lane("P", "workflow", "Other processes", "d", "Connection points")
d.card("P", 0, "From P3: Deposit not taken by the Exchange", kind="from", color="d", number=False)
d.card("S", 0, "Sort the deposit by address, Asset and the Exchange's Stage", kind="system")
d.card("R", 0, "Late-deposit window: 7 days after the deadline by default", kind="rule", number=False)
d.card("P", 1, "If Expired, inside the window, first deposit: → P3 Late deposit", kind="next", color="d",
       number=False)
d.card("P", 1, "If the address is held by an Exchange: → part B Extra or Cooldown deposit", kind="next",
       color="d", number=False)
d.card("S", 1, "If no Exchange holds the address: record an Unassigned deposit", kind="system")
d.card("S", 2, "Post it as owed to unknown senders once confirmed", kind="system")
d.card("D", 2, "Unassigned deposit", kind="data")
d.card("P", 3, "→ P7: Deposit to return", kind="next", color="d")
d.card("P", 4, "From P7: Return order with destination", kind="from", color="d", number=False)
d.card("S", 4, "Screen the destination, send the deposit less its fee, post the return", kind="system")
d.card("R", 4, "Dropped after the return went out: a pending Write-off", kind="rule", number=False)
d.card("X", 5, "Receive the returned coins", kind="sender")
d.card("P", 5, "If dropped after the return: → P7 Pending Write-off", kind="next", color="d", number=False)
