from svgkit import Stack

d = Stack("crypto-swap · Context view · Map",
          "The containers we build, each with its own level 3 file. exchange-service also uses Kafka directly.")

d.layer(1, "Website", [
    dict(col=0, span=12, icon="browser", name="website", tech="[Container: Next.js 16]",
         desc="See l3-website.md", color="a"),
], height=80)
d.via("/v1/guest requests\u00a0\u00a0", [("HTTPS via ingress", "t")])
d.layer(2, "Exchange", [
    dict(col=0, span=12, icon="service", name="exchange-service", tech="[Container: Spring Boot]",
         desc="See l3-exchange-service.md", color="a"),
], height=80)
d.via("reads\u00a0\u00a0", [("HTTP /internal", "a")])
d.layer(3, "Domain services", [
    dict(col=0, span=2.85, icon="vault", name="custody-service", tech="[Spring Boot]",
         desc="See l3-custody-service.md", color="b"),
    dict(col=2.85, span=2.85, icon="swap", name="venue-service", tech="[Spring Boot]",
         desc="See l3-venue-service.md", color="b"),
    dict(col=5.7, span=2.85, icon="ledger", name="ledger-service", tech="[Spring Boot]",
         desc="See l3-ledger-service.md", color="c"),
    dict(col=8.55, span=3.45, icon="check", name="compliance-service", tech="[Spring Boot]",
         desc="See l3-compliance-service.md", color="c"),
], groups=[("Money movers", 0, 5.7), ("Books and checks", 5.7, 6.3)], height=92)
d.via("requests and results, both ways\u00a0\u00a0", [("Kafka", "d")])
d.layer(4, "Platform", [
    dict(col=0, span=12, icon="queue", name="Kafka", tech="[Container: message broker]",
         desc="Request and result topics", color="d"),
], height=80)
