from svgkit import Stack

# Diagram 1 of 2: the Guest and Ops side. Fractional columns let the names fit.
# E5, E12 and E18 appear in diagram 2 too.
d = Stack("exchange-service · Level 3 · 1 of 2 · Guest and Ops side",
          "Hexagonal layers, top to bottom; ArchUnit enforces the direction. Layers 2 to 5 are inside "
          "exchange-service. Numbered flows are in the table under the image.")

d.layer(1, "Callers", [
    dict(col=0, span=2.88, icon="queue", name="Kafka", tech="[result topics]", color="d"),
    dict(col=2.88, span=2.02, icon="person", name="Guest", tech="[via Ingress]", color="n"),
    dict(col=4.9, span=2.72, icon="operator", name="Operator", tech="[private network]", color="n"),
], height=80)
d.via("3 · 1 · 2\u00a0\u00a0", [("Kafka", "d"), ("/v1/guest", "t"), ("/ops/v1", "n")])
d.layer(2, "Inbound adapters, application", [
    dict(col=0, span=2.88, icon="inbox", name="Result Consumers", tech="[E11 · Kafka]",
         desc="Results to signals", color="a"),
    dict(col=2.88, span=2.02, icon="api", name="Guest API", tech="[E1 · REST]",
         desc="/v1/guest", color="a"),
    dict(col=4.9, span=2.72, icon="api", name="Ops Console API", tech="[E2 · REST]",
         desc="/ops/v1, behind the E3 key filter", color="a"),
    dict(col=7.62, span=2.56, icon="clock", name="Exchange Jobs", tech="[E19 · scheduled]",
         desc="Clean-up", color="a"),
    dict(col=10.18, span=1.82, icon="mail", name="Notifier", tech="[E13]",
         desc="Kafka: Status to email", color="a"),
], height=104)
d.via("4 signals · 7, 8, 18 to the domain\u00a0\u00a0")
d.layer(3, "Orchestration, run by Temporal", [
    dict(col=0, span=3.15, icon="workflow", name="Exchange Workflow", tech="[E8 + E9 · Temporal]",
         desc="With the Extra Deposit Workflow: waits, timers, steps", color="a"),
    dict(col=3.15, span=3.1, icon="gear", name="Workflow Activities", tech="[E10 · Temporal]",
         desc="Thin adapters", color="a"),
], height=104)
d.via("5 · 6 commands")
d.layer(4, "Domain", [
    dict(col=0, span=3.2, icon="service", name="Exchange Aggregate", tech="[E5 · state machine]",
         desc="Stage, Status", color="a"),
    dict(col=3.2, span=4.42, icon="gear", name="E4, E6, E7", tech="[domain]",
         chips=["Estimator", "Creation Guard", "Action Tokens"], color="a"),
    dict(col=7.62, span=4.38, icon="ledger", name="E15, E16, E17", tech="[domain]",
         chips=["Unassigned Deposits", "Write-offs", "Operator Audit Trail"], color="a"),
], height=112)
d.via("9 commit · 10 reads · 11 save · 12 notices\u00a0\u00a0")
d.layer(5, "Outbound adapters, infrastructure", [
    dict(col=0, span=3.7, icon="outbox", name="Exchange Outbox", tech="[E12 · transactional]",
         desc="Events, starts, signals", color="a"),
    dict(col=3.7, span=2.9, icon="api", name="Service Clients", tech="[E18 · OpenFeign]",
         desc="/internal/v1", color="a"),
    dict(col=6.6, span=2.4, icon="database", name="Repositories", tech="[JPA]", color="a"),
    dict(col=9.0, span=3.0, icon="mail", name="Postmark Adapter", tech="[E14 · HTTP]", color="a"),
], height=92)
d.via("13 · 14 · 15 · 17 · 16\u00a0\u00a0", [("Kafka", "d"), ("gRPC", "d"), ("HTTP /internal", "a"), ("MySQL", "b"), ("HTTPS", "n")])
d.layer(6, "Dependencies", [
    dict(col=0, span=1.68, icon="queue", name="Kafka", desc="request topics", color="d"),
    dict(col=1.68, span=2.02, icon="workflow", name="Temporal", tech="[platform]", color="d"),
    dict(col=3.7, span=2.9, icon="service", name="Services", tech="[containers]",
         chips=["custody", "venue", "compliance", "ledger"], color="n"),
    dict(col=6.6, span=2.4, icon="database", name="MySQL", tech="[database]", desc="exchange_service", color="b"),
    dict(col=9.0, span=3.0, icon="mail", name="Postmark", tech="[External: email]", color="n", external=True),
], height=104)
