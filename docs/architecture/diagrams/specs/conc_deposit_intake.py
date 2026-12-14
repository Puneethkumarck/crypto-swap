from svgkit import Board

hdr = [("One webhook request", 5), "", "", "", "", ("Outbox relay", 4), "", "", "",
       ("exchange-service consumes", 3)]
d = Board("P2 · Deposit intake",
          "Read the numbers in order. BitGo may send a hint again, to any instance; "
          "the pool lock and unique keys make each delivery see the last one's commit.",
          columns=12, col_headers=hdr)
d.lane("V", "key", "BitGo", "n", "Custody vendor")
d.lane("I", "gateway", "Ingress", "t", "Platform")
d.lane("C", "vault", "custody-service", "b", "Processing units")
d.lane("T", "database", "Tables", "b", "MySQL, each service its own")
d.lane("K", "queue", "Kafka", "d", "Topics")
d.lane("X", "service", "exchange-service", "a", "Processing units")
d.lane("P", "workflow", "Temporal and P3", "d")

d.card("V", 0, "Transfer hint, signed; may come again", kind="Webhook", span=2)
d.card("I", 1, "/webhooks/bitgo/transfers to any instance", kind="HTTP", span=3)
d.card("C", 2, "Webhook delivery: BitGo Webhook Receiver, Deposit Tracker", kind="HTTP request", span=3)
d.card("V", 2, "Fetch transfer, outside the transaction", kind="HTTPS", span=2)
d.card("T", 2, "Lock deposit_address_pool rows sorted by Asset; read the holder", kind="Row lock", span=3)
d.card("T", 2, "deposit, transfer and custody_outbox_record in one transaction",
       kind="Tables", span=3)
d.card("C", 5, "Custody Outbox relay polls NEW records every 2 s", kind="Poller", span=4)
d.card("K", 5, "custody.deposit-notifications.v1, custody.deposit-dropped-notifications.v1, "
       "custody.transfer-results.v1", kind="Topics", span=4)
d.card("X", 9, "Deposit consumers, group exchange-service, one record per poll", kind="Consumer", span=3)
d.card("T", 9, "exchange_extra_deposit or exchange_unassigned_deposit", kind="Tables", span=3)
d.card("P", 9, "depositSeen, depositDropped signals; Workflow ID = Exchange ID", kind="Signal", span=3)
d.card("P", 9, "Transfer results to P3 Exchange lifecycle", kind="Next", span=3)
d.card("K", 9, "-dlq of each deposit topic, after 5 attempts", kind="Dead letter", span=3)
d.card("X", 9, "Dead-letter consumer, group exchange-service-dead-letters", kind="Consumer", span=3)
