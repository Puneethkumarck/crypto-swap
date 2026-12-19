from svgkit import Stack

# Fractional columns let the canonical component names fit on one line.
d = Stack("venue-service · Level 3 · Components",
          "Hexagonal layers, top to bottom. Layers 2 to 4 are inside venue-service; 1 and 5 are outside it. "
          "Data flows are in the table under the image.")

d.layer(1, "Callers", [
    dict(col=0, span=2.95, icon="service", name="exchange-service", tech="[Container: Spring Boot]",
         desc="Estimator, Exchange Workflow", color="a"),
    dict(col=2.95, span=9.05, icon="queue", name="Kafka", tech="[command topics]",
         chips=["watch deposit", "place order", "withdraw"],
         color="d"),
], height=96)
d.via("reads and commands\u00a0\u00a0", [("HTTP /internal", "a"), ("Kafka", "d")])
d.layer(2, "Inbound adapters, application", [
    dict(col=0, span=2.95, icon="api", name="Internal Venue API", tech="[V1 · REST controller]",
         desc="Venue terms, funding addresses", color="b"),
    dict(col=2.95, span=9.05, icon="inbox", name="Consumers and poll jobs", tech="[parts of V2, V3, V4]",
         chips=["watch deposit → V2", "credit poll job → V2", "place order → V3", "withdraw → V4",
                "confirmation poll job → V4"], color="b"),
], height=120)
d.via("in-process calls")
d.layer(3, "Domain", [
    dict(col=2.95, span=2.55, icon="eye", name="Deposit Watch", tech="[V2 · domain + job]",
         desc="Watches the Venue for a swept deposit to be credited", color="b"),
    dict(col=5.5, span=3.25, icon="swap", name="Venue Order Executor", tech="[V3 · domain + consumer]",
         desc="Places and follows Venue Orders under a claim", color="b"),
    dict(col=8.75, span=3.25, icon="check", name="Withdrawal Executor", tech="[V4 · domain, consumer, job]",
         desc="Withdraws to the Recipient Address, follows to confirmation", color="b"),
], height=124)
d.via("in-process calls · V2, V3 and V4 also use the database directly")
d.layer(4, "Outbound adapters, infrastructure", [
    dict(col=0, span=4.6, icon="gear", name="Binance Adapter", tech="[V5 · HTTP client]",
         desc="Binance REST calls", color="b"),
    dict(col=7.4, span=4.6, icon="outbox", name="Venue Outbox", tech="[V6 · transactional outbox]",
         desc="Publishes settled events", color="b"),
], height=92)
d.via("vendor, database and events", [("HTTPS, signed", "n"), ("MySQL", "b"), ("Kafka", "d")])
d.layer(5, "Dependencies", [
    dict(col=0, span=4.6, icon="exchange", name="Binance", tech="[External: the Venue]",
         desc="Prices, Venue Orders, withdrawals", color="n", external=True),
    dict(col=4.6, span=2.8, icon="database", name="venue_service", tech="[MySQL]",
         desc="Deposit watches, Venue Orders, withdrawals, claims", color="b"),
    dict(col=7.4, span=4.6, icon="queue", name="Kafka", tech="[status topics · read by exchange-service]",
         chips=["deposit watch status", "Venue Order status", "withdrawal status"], color="d"),
], height=120)
