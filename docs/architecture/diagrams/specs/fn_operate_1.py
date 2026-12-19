from svgkit import Board

d = Board("P7 · Operate · part A: decisions on an Exchange",
          "Read the numbers in order. Each lane is who acts or what is held. Stacked Operator cards are alternatives.")
d.lane("O", "operator", "Operator", "x", "Internal; holds an operator key")
d.lane("S", "service", "System actions", "a")
d.lane("D", "database", "Data", "b")
d.lane("R", "check", "Rules", "e")
d.lane("P", "workflow", "Other processes", "d", "Connection points")
d.card("S", 0, "Admit the operator by key hash and name them", kind="system")
d.card("R", 0, "Key from configuration, only its SHA-256 kept (ADR-0025)", kind="rule", number=False)
d.card("P", 1, "From P3: Held review, stopped step", kind="from", color="d", number=False)
d.card("P", 1, "From P4: Stopped refund", kind="from", color="d", number=False)
d.card("O", 1, "Find the Exchange; read its Postings and compliance record", kind="operator")
d.card("O", 2, "Decide the review: release or refund; link a KYC document", kind="operator")
d.card("O", 2, "Order a retry, or a return of the deposit from the Venue", kind="operator")
d.card("O", 2, "Give a Refund Address or release one the Guest gave", kind="operator")
d.card("O", 2, "Have a new action link emailed to the Guest", kind="operator")
d.card("D", 3, "Review decision", kind="data")
d.card("S", 3, "After a review decision: record the decision in the compliance record", kind="system")
d.card("S", 4, "Record the operator action with the change", kind="system")
d.card("D", 4, "Operator action record", kind="data")
d.card("R", 4, "Same transaction as the change, except a KYC link, recorded once compliance-service answers (ADR-0026)",
       kind="rule", number=False)
d.card("P", 4, "After a release, retry or return: → P3 Release decision, retry or return order", kind="next",
       color="d", number=False)
d.card("P", 4, "After a refund or a Refund Address: → P4 Refund decision, Refund Address", kind="next",
       color="d", number=False)
d.card("P", 4, "After a reissue: → P6 Action link reissue", kind="next", color="d", number=False)
