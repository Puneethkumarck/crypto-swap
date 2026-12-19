from svgkit import Board

d = Board("P4 · Ledger posting",
          "Read the numbers in order. A request may arrive more than once and posts once; "
          "its result drives a Workflow wait.", columns=12)
d.lane("O", "operator", "Operator", "x")
d.lane("X", "service", "exchange-service", "a", "Processing units")
d.lane("T", "database", "Tables", "b", "MySQL, each service its own")
d.lane("K", "queue", "Kafka", "d", "Topics")
d.lane("L", "ledger", "ledger-service", "c", "Processing units")
d.lane("P", "workflow", "Temporal", "d", "Exchange Workflow")

d.card("X", 0, "Posting requesters: Workflow Activities, Write-offs, Unassigned Deposits", kind="Requesters", span=3)
d.card("T", 0, "exchange_outbox_record: PostingRequestedEvent, same transaction", kind="Table", span=3)
d.card("X", 3, "Exchange Outbox relay polls NEW records every 2 s", kind="Poller", span=2)
d.card("K", 4, "ledger-posting-requests, key Exchange ID or Deposit Address", kind="Topic", span=3)
d.card("L", 5, "Posting Consumer, group ledger-service, batch per poll", kind="Consumer", span=3)
d.card("T", 5, "posting, posting_entry, posting_refusal (unique reference) and "
       "ledger_service_outbox_record: one transaction", kind="Tables", span=4)
d.card("L", 8, "Ledger Outbox relay, every 2 s; 5 retries, then FAILED", kind="Poller", span=2)
d.card("K", 9, "ledger-posting-results, key Exchange ID or Deposit Address", kind="Topic", span=3)
d.card("X", 9, "postingResult consumer, group exchange-service, one record per poll", kind="Consumer", span=3)
d.card("P", 9, "depositPosted and other Posting signals, over gRPC", kind="Signal", span=3)
d.card("T", 9, "Write-off or unassigned result: exchange_write_off, exchange_unassigned_deposit",
       kind="Tables", span=3)
d.card("K", 4, "ledger-posting-requests-dlq after 3 attempts", kind="Dead letter", span=3)
d.card("L", 5, "Dead-letter consumer, group ledger-service-dead-letters", kind="Consumer", span=3)
# Read path, at any time
d.card("O", 10, "Ops read of Postings, HTTP via exchange-service", kind="Read only", span=2, number=False)
d.card("L", 10, "Internal Ledger API, HTTP request, read-only", kind="Read only", span=2, number=False)
d.card("T", 9, "account_balance_view: sums Postings, no balance row", kind="View", span=3, number=False)
