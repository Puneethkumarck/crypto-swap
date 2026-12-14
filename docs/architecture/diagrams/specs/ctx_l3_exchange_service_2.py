from svgkit import Stack

# Diagram 2 of 2: the Workflow side. Fractional columns let the names fit.
# E5, E12 and E18 appear in diagram 1 too.
d = Stack("exchange-service · Level 3 · 2 of 2 · Workflow side",
          "Hexagonal layers, top to bottom. Layers 2 to 5 are inside exchange-service. "
          "Numbered flows are in the table under the image.")

d.layer(1, "Callers", [
    dict(col=0, span=2.9, icon="queue", name="Kafka", tech="[Status topic]",
         desc="Own consumer group", color="d"),
    dict(col=2.9, span=6.0, icon="queue", name="Kafka", tech="[result topics]",
         chips=["custody", "venue", "ledger", "compliance"], color="d"),
    dict(col=8.9, span=3.1, icon="workflow", name="Temporal", tech="[workflow engine]",
         desc="Workflow tasks", color="d"),
], height=92)
d.via("15–18, 24 · 2, 3\u00a0\u00a0", [("Kafka", "d"), ("Temporal gRPC", "d")])
d.layer(2, "Inbound adapters, application", [
    dict(col=0, span=2.9, icon="mail", name="Notifier", tech="[E13 · Kafka]",
         desc="Consumer + domain: turns Status changes into email notices", color="a"),
    dict(col=2.9, span=6.0, icon="inbox", name="Result Consumers", tech="[E11 · Kafka consumers]",
         desc="Turn result events into Workflow signals; apply results with no Workflow; dead-letter consumers",
         color="a"),
], height=104)
d.via("19 signal through Temporal · 20, 21 results with no Workflow\u00a0\u00a0")
d.layer(3, "Orchestration, run by Temporal", [
    dict(col=5.8, span=3.1, icon="gear", name="Workflow Activities", tech="[E10 · Temporal Activities]",
         desc="Thin adapters over the command handler: Stage and request event in one transaction",
         color="a"),
    dict(col=8.9, span=3.1, icon="workflow", name="Workflows", tech="[E8, E9 · Temporal]",
         chips=["E8 Exchange Workflow", "E9 Extra Deposit Workflow"], color="a"),
], height=124)
d.via("4, 5 Activity calls · 6 Stage change · 8 reads\u00a0\u00a0")
d.layer(4, "Domain", [
    dict(col=0, span=3.3, icon="inbox", name="Unassigned Deposits", tech="[E15 · domain]",
         desc="Deposits no Exchange holds; return to sender", color="a"),
    dict(col=3.3, span=2.5, icon="ledger", name="Write-offs", tech="[E16 · domain]",
         desc="Pending losses an operator approves or rejects", color="a"),
    dict(col=5.8, span=6.2, icon="service", name="Exchange Aggregate", tech="[E5 · domain model + state machine]",
         desc="Exchange record, Stage, Status, allowed transitions", color="a"),
], height=104)
d.via("7 in the Stage's transaction · 22 Write-off due · 25 notice\u00a0\u00a0")
d.layer(5, "Outbound adapters, infrastructure", [
    dict(col=0, span=2.9, icon="mail", name="Postmark Adapter", tech="[E14 · HTTP client]",
         desc="Sends notices through Postmark", color="a"),
    dict(col=2.9, span=2.9, icon="api", name="Service Clients", tech="[E18 · OpenFeign]",
         desc="custody, venue, compliance, ledger /internal/v1", color="a"),
    dict(col=5.8, span=6.2, icon="outbox", name="Exchange Outbox", tech="[E12 · transactional outbox]",
         desc="After commit: publishes events, starts Workflows, relays Guest and Operator signals, "
              "records due Write-offs", color="a"),
], height=104)
d.via("26 HTTPS · 9, 10 HTTP /internal · 1 Temporal gRPC · 11–14, 23 Kafka")
d.layer(6, "Dependencies", [
    dict(col=0, span=2.9, icon="mail", name="Postmark", tech="[External: email vendor]",
         desc="Delivers email notices", color="n", external=True),
    dict(col=2.9, span=2.9, icon="service", name="Services", tech="[containers]",
         chips=["custody-service", "venue-service"], color="b"),
    dict(col=5.8, span=2.1, icon="workflow", name="Temporal", tech="[platform]",
         desc="Starts, signals", color="d"),
    dict(col=7.9, span=4.1, icon="queue", name="Kafka", tech="[request topics]",
         chips=["custody", "venue", "ledger", "compliance", "Status"], color="d"),
], height=112)
