from svgkit import Stack

d = Stack("compliance-service · Level 3 · Components",
          "Hexagonal layers, top to bottom. Layers 2 to 4 are inside compliance-service; 1 and 5 are outside it. "
          "Data flows are in the table under the image.")

d.layer(1, "Callers", [
    dict(col=0, span=6, icon="service", name="exchange-service", tech="[Container: Spring Boot]",
         desc="Guest and Ops APIs, Exchange Workflow", color="a"),
    dict(col=6, span=6, icon="queue", name="Kafka", tech="[request topics, from the Exchange Workflow]",
         chips=["compliance-deposit-screening-requests", "compliance-address-screening-requests"], color="d"),
], height=110)
d.via("calls and requests\u00a0\u00a0", [("HTTP /internal", "a"), ("Kafka", "d")])
d.layer(2, "Inbound adapters, application", [
    dict(col=0, span=6, icon="api", name="Internal Compliance API", tech="[O4 · REST controller]",
         desc="Recipient Address screening, compliance record", color="c"),
    dict(col=6, span=6, icon="inbox", name="Screening Consumers", tech="[O1 · Kafka consumers]",
         desc="Deposit and address screening requests", color="c"),
])
d.via("in-process calls")
d.layer(3, "Domain", [
    dict(col=0, span=3.8, icon="operator", name="Compliance Review", tech="[O3 · domain]",
         desc="Operator review decisions, KYC document references", color="c"),
    dict(col=3.8, span=8.2, icon="check", name="Compliance Policy", tech="[O2 · domain]",
         desc="Proceed, hold or refuse from the screening result; checks whether the reference is already "
              "on record", color="c"),
], height=104)
d.via("in-process calls · O2 and O3 also use the database directly")
d.layer(4, "Outbound adapters, infrastructure", [
    dict(col=3.8, span=4.1, icon="gear", name="Didit Adapter", tech="[O5 · HTTP client]",
         desc="Didit screening calls", color="c"),
    dict(col=7.9, span=4.1, icon="outbox", name="Compliance Outbox", tech="[O6 · transactional outbox]",
         desc="Publishes screening decisions", color="c"),
])
d.via("database, vendor and events\u00a0\u00a0", [("MySQL", "c"), ("HTTPS", "n"), ("Kafka", "d")])
d.layer(5, "Dependencies", [
    dict(col=0, span=3.8, icon="database", name="compliance_service", tech="[MySQL]",
         desc="Screenings, review decisions, KYC references", color="c"),
    dict(col=3.8, span=4.1, icon="eye", name="Didit", tech="[External: screening vendor]",
         desc="Address and transfer risk", color="n", external=True),
    dict(col=7.9, span=4.1, icon="queue", name="Kafka", tech="[results, read by exchange-service]",
         chips=["deposit screening results", "address screening results"], color="d"),
], height=118)
