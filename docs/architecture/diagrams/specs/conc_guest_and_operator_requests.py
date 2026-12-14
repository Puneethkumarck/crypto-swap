from svgkit import Board

d = Board("P1 · Guest and operator requests",
          "One lane per exchange-service processing unit, on any instance. They meet on the exchange row "
          "(optimistic version) and the outbox.", columns=12)
d.lane("CR", "api", "Creation request", "a", "WebAsyncTask 15 s")
d.lane("GA", "api", "Guest action request", "a", "Refund Address, approval, view")
d.lane("OP", "api", "Ops Console request", "a", "Operator Key Filter, Ops Console API")
d.lane("CL", "clock", "Creation attempt cleanup", "a", "E19 Exchange Jobs")
d.lane("OB", "outbox", "Outbox", "d", "exchange-service")

# Creation request
d.card("CR", 0, "Pair, amount, addresses", kind="Guest", span=2, color="x")
d.card("CR", 2, "Exchange Form submit makes the idempotency key and action secret", kind="website", span=2)
d.card("CR", 4, "Create with idempotency key: /v1/guest/** to Guest API", kind="Ingress · HTTP", span=2, color="t")
d.card("CR", 6, "Bind key to Exchange ID in exchange_creation_request (unique)", kind="Table", span=3, color="b")
d.card("CR", 9, "Attempt in exchange_creation_attempt, own transaction", kind="Table", span=3, color="b")
d.card("CR", 0, "Venue terms for the Estimate", kind="venue-service · HTTP", span=3, color="b")
d.card("CR", 3, "Validate addresses (reservation: see P7)", kind="custody-service · HTTP", span=3, color="b")
d.card("CR", 6, "Screen Recipient and Refund Address", kind="compliance · HTTP", span=3, color="c")
d.card("CR", 9, "exchange record and Workflow start entry in the outbox: one transaction", kind="Tables", span=3, color="b")

# Guest action request
d.card("GA", 0, "Opens the status page", kind="Guest", span=2, color="x")
d.card("GA", 2, "Status Page poll loop: one read in flight, answers numbered", kind="website", span=2)
d.card("GA", 4, "Read Status, act with action secret: /v1/guest/**", kind="Ingress · HTTP", span=2, color="t")
d.card("GA", 6, "Stage change in exchange and signal entry: one transaction", kind="Tables", span=6, color="b")

# Ops Console request
d.card("OP", 0, "/ops/v1/** with operator key", kind="Operator · HTTP", span=2, color="x")
d.card("OP", 2, "Decision first, over HTTP", kind="compliance", span=2, color="c")
d.card("OP", 4, "Change in exchange, audit row in exchange_operator_action, signal or request entry: "
       "one transaction", kind="Tables", span=8, color="b")

# Creation attempt cleanup
d.card("CL", 0, "Every 10 min: ShedLock creationAttemptCleanupTask in shedlock", kind="Lock", span=4, color="b")
d.card("CL", 4, "Delete attempts past the window in exchange_creation_attempt", kind="Table", span=4, color="b")

# Outbox
d.card("OB", 0, "exchange_outbox_record: start, signals and Status changes to P3 Exchange lifecycle, through the outbox relay",
       kind="Next", span=8)
