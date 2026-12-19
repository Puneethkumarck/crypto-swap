from svgkit import Stack

# Fractional columns let the canonical component names fit on one line.
d = Stack("custody-service · Level 3 · Components",
          "Hexagonal layers, top to bottom. Layers 2 to 4 are inside custody-service; 1 and 5 are outside it. "
          "Data flows are in the table under the image.")

d.layer(1, "Callers", [
    dict(col=0, span=3.3, icon="service", name="exchange-service", tech="[Container: Spring Boot]",
         desc="Guest and Ops APIs, Exchange Workflow", color="a"),
    dict(col=3.3, span=2.35, icon="queue", name="Kafka", tech="[request topics]",
         chips=["transfer requests", "address releases"], color="d"),
    dict(col=8.4, span=3.6, icon="gateway", name="Ingress", tech="[platform · route assumed]",
         desc="Forwards BitGo's transfer webhook", color="t"),
], height=128)
d.via("calls and messages", [("HTTP /internal", "a"), ("Kafka", "d"), ("HTTP /webhooks/bitgo", "t")])
d.layer(2, "Inbound adapters, application", [
    dict(col=0, span=3.3, icon="api", name="Internal Custody API", tech="[C1 · REST controller]",
         desc="Reserve Deposit Address, pool level, address validation, network fees", color="b"),
    dict(col=3.3, span=2.3, icon="inbox", name="Consumers", tech="[in C3 and C5]",
         chips=["release → C3", "transfer → C5"], color="b"),
    dict(col=5.6, span=2.8, icon="clock", name="Custody Jobs", tech="[C7 · scheduled jobs]",
         desc="Webhook reconciliation, overdue-confirmation alert", color="b"),
    dict(col=8.4, span=3.6, icon="api", name="BitGo Webhook Receiver", tech="[C2 · REST controller]",
         desc="/webhooks/bitgo/transfers; passes the raw body and signature on to C4", color="b"),
], height=124)
d.via("in-process calls")
d.layer(3, "Domain", [
    dict(col=0, span=3.3, icon="vault", name="Deposit Address Pool", tech="[C3 · domain + consumer]",
         desc="Slots per Asset, reservation claim, cooldown, release", color="b"),
    dict(col=3.3, span=3.5, icon="swap", name="Transfer Executor", tech="[C5 · domain + consumer]",
         desc="Sends sweeps, refunds and returns under a claim", color="b"),
    dict(col=6.8, span=5.2, icon="eye", name="Deposit Tracker", tech="[C4 · domain]",
         desc="Checks the webhook signature, fetches the transfer, emits deposit and dropped "
              "notifications; passes an outgoing send to C5; keeps webhooks registered", color="b"),
], height=124)
d.via("in-process calls · C3, C4 and C5 also use the database directly")
d.layer(4, "Outbound adapters, infrastructure", [
    dict(col=0, span=3.9, icon="gear", name="BitGo Wallet Adapter", tech="[C6 · HTTP client]",
         desc="BitGo Express calls", color="b"),
    dict(col=6.8, span=5.2, icon="outbox", name="Custody Outbox", tech="[C8 · transactional outbox]",
         desc="Publishes deposit and transfer events", color="b"),
], height=92)
d.via("vendor, database and events", [("HTTPS via BitGo Express", "n"), ("MySQL", "b"), ("Kafka", "d")])
d.layer(5, "Dependencies", [
    dict(col=0, span=3.9, icon="key", name="BitGo", tech="[External: custody vendor]",
         desc="Holds keys, Deposit Addresses, sends", color="n", external=True),
    dict(col=3.9, span=2.9, icon="database", name="custody_service", tech="[MySQL]",
         desc="Pool slots, deposits, transfers, claims", color="b"),
    dict(col=6.8, span=5.2, icon="queue", name="Kafka", tech="[result topics · read by exchange-service]",
         chips=["deposit notifications", "dropped notifications", "transfer results"], color="d"),
], height=112)
