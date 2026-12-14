from svgkit import Board

d = Board("P4 · Refund a deposit", "Read the numbers in order. Each lane is who acts or what is held.")
d.lane("G", "person", "Guest", "x", "Swaps one coin for another, no account")
d.lane("S", "service", "System actions", "a")
d.lane("D", "database", "Data", "b")
d.lane("R", "check", "Rules", "e")
d.lane("P", "workflow", "Other processes", "d", "Connection points")
d.card("P", 0, "From P3: Refund reason", kind="from", color="d", number=False)
d.card("P", 0, "From P7: Refund decision, Refund Address", kind="from", color="d", number=False)
d.card("S", 0, "Move the Exchange to its refund Stage", kind="system")
d.card("R", 0, "Outside limits or refused: shows Failed while sent. Declined or unanswered: shows Refund Pending",
       kind="rule", number=False, span=2)
d.card("S", 1, "If none on file: wait in Refund Pending for a Refund Address", kind="system")
d.card("P", 1, "→ P6: Status change", kind="next", color="d")
d.card("G", 2, "Before the move: give a Refund Address with the action secret or token", kind="guest", span=2)
d.card("D", 2, "Refund Address", kind="data")
d.card("P", 2, "From P6: Action token, read here", kind="from", color="d", number=False)
d.card("S", 2, "Delay passed: move the deposit to the holding wallet and release the Deposit Address",
       kind="system")
d.card("R", 2, "Holding-move delay, 7 days by default; only if worth twice the network fee; the claim never expires",
       kind="rule", number=False, span=2)
d.card("P", 2, "If an address is given after the move: → P7, held for an operator", kind="next", color="d",
       number=False)
d.card("S", 3, "If on file or given: screen the Refund Address again", kind="system")
d.card("D", 3, "Address screening decision", kind="data")
d.card("P", 3, "From P7: Another Refund Address, retry", kind="from", color="d", number=False)
d.card("P", 3, "If hold or refuse: → P7 Stopped refund", kind="next", color="d", number=False)
d.card("S", 4, "If proceed: read the network-fee estimate and work out the refund amount", kind="system")
d.card("R", 4, "BTC and ETH less the network fee, USDT and USDC whole, no Margin; no larger than the fee: nothing sent",
       kind="rule", number=False, span=2)
d.card("S", 5, "Send the refund from custody, or from the holding wallet", kind="system")
d.card("D", 5, "Refund transfer", kind="data")
d.card("P", 5, "If failed or late: → P7 Stopped refund", kind="next", color="d", number=False)
d.card("S", 6, "Post the refund and its network fee; Status Refunded", kind="system")
d.card("G", 6, "Receive the refund in own wallet", kind="guest")
d.card("S", 7, "Hold the Deposit Address through its cooldown, then release it", kind="system")
d.card("P", 7, "→ P6: Status change", kind="next", color="d")
