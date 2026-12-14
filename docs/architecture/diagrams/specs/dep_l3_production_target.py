from svgkit import Stack

d = Stack("Deployment · Level 3 · Production (target, not built)",
          "Only what the ADRs require. Read top to bottom: each layer opens connections to the one below.")

d.layer(1, "Internet", [
    dict(col=0, span=3, icon="person", name="Guest", tech="[Persona: external]", desc="Browser", color="n"),
    dict(col=3, span=3, icon="key", name="BitGo", tech="[External system]",
         desc="Sends webhooks; the same BitGo as layer 6", color="n", external=True),
    dict(col=6, span=3, icon="operator", name="Operator", tech="[Persona: internal]", color="n"),
], height=92)
d.via("HTTPS 443 · VPN or SSH", [("pages, /v1/guest/**", "t"), ("/webhooks/bitgo/**", "t"),
                                 ("operator joins", "n")])
d.layer(2, "Edge", [
    dict(col=0, span=6, icon="gateway", name="Ingress", tech="[Platform · product UNDECIDED]",
         desc="One origin, HTTPS. Strips and sets X-Client-IP.",
         chips=["/v1/guest/** → exchange", "/webhooks/{vendor}/** → custody", "every other path → website"],
         color="t"),
    dict(col=6, span=3, icon="key", name="VPN or bastion", tech="[UNDECIDED]",
         desc="Operators only", chips=["/ops/v1/** → exchange"], color="t"),
    dict(col=9, span=3, icon="eye", name="Probes, scraper", tech="[UNDECIDED]",
         desc="Inside the private network", chips=["8081, each service"], color="d"),
], height=152)
d.via("HTTP 8080 into the private network", [("Bearer key on /ops/v1/**", "x"),
                                             ("health, prometheus on 8081", "d")])
d.layer(3, "Private network", [
    dict(col=0, span=3, icon="browser", name="website", tech="[Next.js server]", desc="W1 to W5",
         color="a"),
    dict(col=3, span=9, icon="service", name="exchange-service", tech="[Spring Boot]",
         desc="E1 to E19. Calls the four services below, and Temporal Cloud and Postmark outbound.",
         chips=["app 8080", "management 8081\u00a0"], color="a"),
], groups=[("No inbound from the internet", 0, 12)], height=96)
d.via("/internal/v1/** over HTTP 8080, no credential")
d.layer(4, "Private network", [
    dict(col=0, span=3, icon="vault", name="custody", tech="[Spring Boot]", desc="C1 to C8",
         chips=["8080", "8081"], color="b"),
    dict(col=3, span=3, icon="swap", name="venue", tech="[Spring Boot]", desc="V1 to V6",
         chips=["8080", "8081"], color="b"),
    dict(col=6, span=3, icon="ledger", name="ledger", tech="[Spring Boot]", desc="L1 to L4",
         chips=["8080", "8081"], color="c"),
    dict(col=9, span=3, icon="check", name="compliance", tech="[Spring Boot]", desc="O1 to O6",
         chips=["8080", "8081"], color="c"),
], groups=[("No inbound from the internet", 0, 12)], height=96)
d.via("each service: Kafka · JDBC 3306, own database", [("custody → BitGo Express, HTTP", "b")])
d.layer(5, "Private network", [
    dict(col=0, span=3, icon="key", name="BitGo Express", tech="[Vendor proxy]",
         desc="Placement UNDECIDED", color="n"),
    dict(col=3, span=4, icon="queue", name="Kafka", tech="[Platform · UNDECIDED]",
         desc="Produce and consume, every service", color="d"),
    dict(col=7, span=5, icon="database", name="MySQL 8.4", tech="[Store]",
         desc="5 databases, one per service",
         chips=["exchange_service", "custody_service", "venue_service", "ledger_service",
                "compliance_service"], color="b"),
], groups=[("No inbound from the internet", 0, 12)], height=146)
d.via("outbound HTTPS · gRPC over TLS", [("BitGo API", "n"), ("REST", "n"), ("screening", "n"),
                                         ("email", "n"), ("worker, client", "d")])
d.layer(6, "Outbound", [
    dict(col=0, span=2.5, icon="key", name="BitGo", tech="[Wallet API]", desc="From BitGo Express",
         color="n", external=True),
    dict(col=2.5, span=2.25, icon="exchange", name="Binance", tech="[Venue]", desc="From venue",
         color="n", external=True),
    dict(col=4.75, span=2.25, icon="eye", name="Didit", tech="[Screening]", desc="From compliance",
         color="n", external=True),
    dict(col=7, span=2.25, icon="mail", name="Postmark", tech="[Email]", desc="From exchange",
         color="n", external=True),
    dict(col=9.25, span=2.75, icon="workflow", name="Temporal Cloud", tech="[SaaS, ADR-0005]",
         desc="From exchange. Namespace: TEMPORAL_NAMESPACE", color="n", external=True),
], height=104)
