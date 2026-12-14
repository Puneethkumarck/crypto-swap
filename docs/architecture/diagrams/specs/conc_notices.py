from svgkit import Board

d = Board("P5 · Notices", "Read the numbers in order. One email per notice kind per Exchange; "
          "the email is sent before the notice is recorded.", columns=12)
d.lane("X", "service", "exchange-service", "a", "Processing units")
d.lane("T", "database", "Tables", "b", "exchange_service database")
d.lane("K", "queue", "Kafka", "d", "Topics")
d.lane("V", "mail", "Postmark", "n", "Email vendor")
d.lane("G", "person", "Guest", "x")

d.card("X", 0, "Status writers (Activities, HTTP requests) write Stage, Status and event in one transaction",
       kind="Activity · HTTP", span=3)
d.card("T", 0, "exchange, exchange_outbox_record: one transaction", kind="Tables", span=3, number=False)
d.card("X", 3, "Exchange Outbox relay polls NEW records every 2 s", kind="Poller", span=3)
d.card("K", 4, "exchange-exchange-status-notifications, key Exchange ID", kind="Topic", span=4)
d.card("X", 6, "Notifier, group exchange-service-notifier, one record per poll", kind="Consumer", span=3)
d.card("T", 6, "Read exchange, check exchange_notice; new exchange_action_token", kind="Tables", span=4)
d.card("V", 8, "Email over HTTPS, outside any transaction", kind="Vendor call", span=2)
d.card("T", 10, "Record exchange_notice after the send", kind="Table", span=2)
d.card("G", 10, "Email with action link", kind="Guest", span=2)
d.card("K", 8, "exchange-exchange-status-notifications-dlq after 5 attempts", kind="Dead letter", span=4)
d.card("X", 9, "Dead-letter consumer, group exchange-service-dead-letters", kind="Consumer", span=3)
