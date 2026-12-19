from svgkit import Board

d = Board("P6 · Notify the Guest", "Read the numbers in order. Each lane is who acts or what is held.")
d.lane("G", "person", "Guest", "x", "Gave an email")
d.lane("S", "service", "System actions", "a")
d.lane("D", "database", "Data", "b")
d.lane("R", "check", "Rules", "e")
d.lane("P", "workflow", "Other processes", "d", "Connection points")
d.card("P", 0, "From P3, P4 and P5: Status change", kind="from", color="d", number=False)
d.card("S", 0, "Publish the Status change", kind="system")
d.card("D", 0, "Status change", kind="data")
d.card("G", 0, "Delegate: follows Status changes by webhook (ADR-0006)", kind="planned", color="n",
       number=False, span=2)
d.card("S", 1, "Decide which notice is due from the Exchange's own Status", kind="system")
d.card("R", 1, "Only approval needed, Refund Address needed, or finished; only with an email; each at most once",
       kind="rule", number=False)
d.card("S", 2, "If a notice is due: make an action token for a notice that asks for an answer", kind="system")
d.card("D", 2, "Action token", kind="data")
d.card("R", 2, "Token works for a limited time, 7 days by default; only its hash is kept", kind="rule",
       number=False)
d.card("P", 2, "From P7: Action link reissue", kind="from", color="d", number=False)
d.card("S", 3, "Compose and send the email through the email vendor", kind="system")
d.card("D", 3, "Email notice", kind="data")
d.card("R", 3, "A recipient the vendor will not deliver to is recorded, not retried", kind="rule", number=False)
d.card("G", 4, "Open the link in the email", kind="guest")
d.card("P", 5, "If approval: → P3 Action token for the approval", kind="next", color="d", number=False)
d.card("P", 5, "If Refund Address: → P4 Action token for the Refund Address", kind="next", color="d",
       number=False)
d.card("P", 5, "If Cooldown deposit: → P5 Action token for its Refund Address", kind="next", color="d",
       number=False)
