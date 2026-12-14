from svgkit import Stack

d = Stack("ledger-service · Level 3 · Components",
          "Hexagonal layers, top to bottom. Layers 2 to 4 are inside ledger-service; 1 and 5 are outside it. "
          "Data flows are in the table under the image.")

d.layer(1, "Callers", [
    dict(col=0, span=6, icon="service", name="exchange-service", tech="[Container: Spring Boot]",
         desc="Exchange Workflow, Ops Console API", color="a"),
    dict(col=6, span=6, icon="queue", name="Kafka", tech="[topic, from the Exchange Workflow]",
         chips=["ledger-posting-requests: PostingRequestedEvent"], color="d"),
])
d.via("reads and requests\u00a0\u00a0", [("HTTP /internal", "a"), ("Kafka", "d")])
d.layer(2, "Inbound adapters, application", [
    dict(col=0, span=6, icon="api", name="Internal Ledger API", tech="[L3 · REST controller]",
         desc="Read an Exchange's Postings and balances", color="c"),
    dict(col=6, span=6, icon="inbox", name="Posting Consumer", tech="[L1 · Kafka consumer]",
         desc="Applies posting requests once per reference", color="c"),
])
d.via("in-process calls")
d.layer(3, "Domain", [
    dict(col=0, span=12, icon="ledger", name="Ledger", tech="[L2 · domain]",
         desc="Balanced double-entry Postings and account balances. Records each Posting once per reference, "
              "or refuses it and keeps the refusal.", color="c"),
], height=96)
d.via("in-process calls · the Ledger also uses the database directly")
d.layer(4, "Outbound adapters, infrastructure", [
    dict(col=6, span=6, icon="outbox", name="Ledger Outbox", tech="[L4 · transactional outbox]",
         desc="Publishes posting results", color="c"),
])
d.via("database and events", [("MySQL", "c"), ("Kafka", "d")])
d.layer(5, "Dependencies", [
    dict(col=0, span=6, icon="database", name="ledger_service", tech="[MySQL]",
         desc="Postings, refusals, balances", color="c"),
    dict(col=6, span=6, icon="queue", name="Kafka", tech="[topic, read by exchange-service]",
         chips=["ledger-posting-results: PostingProcessedEvent"], color="d"),
])
