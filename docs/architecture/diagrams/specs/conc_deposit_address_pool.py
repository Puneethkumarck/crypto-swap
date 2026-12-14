from svgkit import Board

d = Board("P7 · Deposit Address pool",
          "Read the numbers in order: 1–5 reserve at creation, 6–11 release at cooldown. "
          "Every change takes the Asset's pool row lock.", columns=12)
d.lane("X", "service", "exchange-service", "a", "Processing units")
d.lane("C", "vault", "custody-service", "b", "Processing units")
d.lane("T", "database", "Tables", "b", "MySQL, each service its own")
d.lane("K", "queue", "Kafka", "d", "Topics")
d.lane("V", "key", "BitGo", "n", "Custody vendor")

# Reserve, from P1
d.card("X", 0, "Creation request from P1; custody read timeout 5 s", kind="HTTP request", span=2)
d.card("C", 1, "Reservation: PUT deposit-address for Exchange ID", kind="HTTP request", span=2)
d.card("T", 2, "Lock Asset row; assign or reserve a slot, claim 15 s", kind="Tables", span=2)
d.card("V", 3, "Issue new address, outside the transaction", kind="HTTPS", span=2)
d.card("T", 4, "Fill in the address in deposit_address", kind="Table", span=2)
# Release, at cooldown
d.card("X", 6, "Cooldown Activity: records releasedAt, publishes release", kind="Activity", span=2)
d.card("T", 6, "exchange_outbox_record, same transaction", kind="Table", span=3)
d.card("K", 7, "custody.deposit-address-releases.v1, key Exchange ID", kind="Topic", span=4)
d.card("C", 8, "Release consumer, group custody-service", kind="Consumer", span=3)
d.card("T", 9, "Lock Asset row; free the slot only if that Exchange holds it", kind="Tables", span=3)
d.card("K", 7, "custody.deposit-address-releases.v1-dlq after 3 attempts", kind="Dead letter", span=5)
# Other units on the same rows, at any time
d.card("C", 3, "Webhook delivery (P2): locks Asset rows, reads the holder", kind="Same lock", span=3, number=False)
d.card("C", 6, "Pool gauges and low-level alert: count slots", kind="Read only", span=2, number=False)
