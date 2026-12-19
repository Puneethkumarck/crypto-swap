from svgkit import Board

hdr = [("What starts it", 4), "", "", "", ("Claim, store or decide", 4), "", "", "", ("What it sends", 4)]
d = Board("P3 · Exchange lifecycle",
          "One lane per processing unit; request paths 8 to 22 run side by side. A unique reference makes a "
          "repeat change nothing.", columns=12, col_headers=hdr)
d.lane("XR", "outbox", "Exchange Outbox relay", "a", "exchange-service")
d.lane("WF", "workflow", "Exchange Workflow", "a", "exchange-service")
d.lane("AC", "service", "Workflow Activities", "a", "exchange-service")
d.lane("TX", "vault", "Transfer Executor", "b", "custody-service")
d.lane("VW", "swap", "Deposit Watch intake", "b", "venue-service")
d.lane("VO", "swap", "Venue Order Executor", "b", "venue-service")
d.lane("VD", "swap", "Withdrawal Executor", "b", "venue-service")
d.lane("SC", "check", "Screening Consumers", "c", "compliance-service")
d.lane("SR", "outbox", "Service outbox relays", "b", "custody, venue, compliance")
d.lane("RC", "inbox", "Result Consumers", "a", "exchange-service")

# exchange-service asks
d.card("XR", 0, "Polls NEW records in exchange_outbox_record every 2 s", kind="Poller", span=4)
d.card("XR", 4, "Retries a record for ever", kind="Rule", span=4, number=False, color="e")
d.card("XR", 8, "Start, signal-with-start, operator signals to Temporal, over gRPC", kind="Temporal", span=4,
       color="d")
d.card("WF", 0, "Workflow tasks from Temporal, task queue exchange-workflow", kind="Temporal", span=4, color="d")
d.card("WF", 4, "ID = Exchange ID: waits, timers, signals by reference. Extra Deposit Workflow: one per extra "
       "deposit", kind="Workflow", span=4, number=False)
d.card("WF", 8, "Schedule Activity", kind="Temporal", span=4, color="d")
d.card("AC", 0, "Activity tasks from Temporal", kind="Temporal", span=4, color="d")
d.card("AC", 4, "Stage change in exchange (optimistic version) and request in exchange_outbox_record: "
       "one transaction", kind="Tables", span=4)
d.card("XR", 8, "Requests keyed by Exchange ID to the request topics; Postings to P4, Status to P5, release to P7", kind="Kafka", span=4, color="d")

# Acting services, consumer group per service
d.card("TX", 0, "RequestTransferCommand, group custody-service", kind="Consumer", span=4)
d.card("TX", 4, "Claim 30 s, send attempt, outcome in transfer (unique reference, claimed_until)",
       kind="Claim · table", span=4)
d.card("TX", 8, "Look-up, send under sequenceId", kind="BitGo · HTTPS", span=4, color="n")
d.card("VW", 0, "WatchDepositCommand, group venue-service", kind="Consumer", span=4)
d.card("VW", 4, "Open watch in deposit_watch (unique reference)", kind="Table", span=4)
d.card("VW", 8, "Open watches to P6, which polls for the credit", kind="Next", span=4, color="d")
d.card("VO", 0, "PlaceVenueOrderCommand, group venue-service", kind="Consumer", span=4)
d.card("VO", 4, "Claim 30 s, placement, fill in venue_order (unique reference)", kind="Claim · table", span=4)
d.card("VO", 8, "Find or place by client order ID", kind="Binance · HTTPS", span=4, color="n")
d.card("VD", 0, "WithdrawCommand, group venue-service", kind="Consumer", span=4)
d.card("VD", 4, "Claim 30 s, send attempt in venue_withdrawal (unique reference); P6 polls it", kind="Claim · table",
       span=4)
d.card("VD", 8, "History look-up, withdraw", kind="Binance · HTTPS", span=4, color="n")
d.card("SC", 0, "Deposit and address screening requests, group compliance-service", kind="Consumer", span=4)
d.card("SC", 4, "Screen", kind="Didit · HTTPS", span=4, color="n")
d.card("SC", 8, "Decision in deposit_screening, address_screening (unique reference)", kind="Tables", span=4)

# Results come back
d.card("SR", 0, "Each relay reads only its own service's outbox, written with the change", kind="Poller", span=4)
d.card("SR", 4, "5 retries, then FAILED", kind="Rule", span=4, number=False, color="e")
d.card("SR", 8, "Results keyed by Exchange ID to the result topics", kind="Kafka", span=4, color="d")
d.card("RC", 0, "One record per poll: result topics, P2, P4 and P6; 9 bindings, group exchange-service",
       kind="Consumer", span=4)
d.card("RC", 8, "Signal by reference to the Workflow, over gRPC", kind="Temporal", span=4, color="d")
