from svgkit import Stack

d = Stack("crypto-swap · Security · Trust boundaries",
          "Production target, grouped by how far each part is trusted. A strip is a trust boundary; chips name what crosses it and how it is checked.")

d.layer(1, "Internet · untrusted", [
    dict(col=0, span=4, icon="person", name="Guest", tech="[Persona]",
         desc="Browser keeps the action secret", color="n", chips=["action secret"]),
    dict(col=4, span=4, icon="key", name="BitGo webhook sender", tech="[External system]",
         desc="HMAC signed, used only as a hint", color="n", external=True, chips=["webhook signature"]),
], height=104)
d.via("HTTPS", [("pages, /v1/guest/**", "n"), ("/webhooks/bitgo/**", "n")])
d.layer(2, "Edge and operator access", [
    dict(col=0, span=8, icon="gateway", name="Ingress", tech="[Container: platform]",
         desc="TLS, one origin, strips and sets X-Client-IP",
         chips=["pages → website", "/v1/guest/** → exchange", "/webhooks/{vendor}/** → custody"], color="t"),
    dict(col=8, span=4, icon="operator", name="Operator", tech="[Persona]",
         desc="Bearer key; only its SHA-256 is stored", color="n", chips=["operator key"]),
], groups=[("Edge · ingress, product UNDECIDED", 0, 8), ("VPN or bastion, UNDECIDED", 8, 4)], height=122)
d.via("ingress [HTTP]", [("X-Client-IP on /v1/guest/**", "t"), ("webhooks + HMAC signature", "t")])
d.via("operator [HTTP]", [("/ops/v1/**  +  Bearer key", "x")])
d.layer(3, "Private network · applications", [
    dict(col=0, span=2, icon="browser", name="website", tech="[Next.js]", desc="Pages", color="a"),
    dict(col=2, span=3, icon="service", name="exchange-service", tech="[Spring Boot]",
         desc="Guest, ops and internal routes", color="a", chips=["calls /internal/v1/**"]),
    dict(col=5, span=3, icon="vault", name="custody-service", tech="[Spring Boot]",
         desc="Webhook and internal routes", color="a"),
    dict(col=8, span=4, icon="service", name="Other services", tech="[venue, ledger, compliance]",
         desc="Internal routes only", color="a"),
], groups=[("Admitted by the network alone · ADR-0017 · /internal/v1/** with no credential", 0, 12)], height=114)
d.via("JDBC, Kafka · HTTP", [("own database and topics", "b"), ("wallet calls", "d")])
d.layer(4, "Private network · data and vendor proxy", [
    dict(col=2, span=3, icon="database", name="MySQL and Kafka", tech="[Store]",
         desc="One database per service", color="b"),
    dict(col=5, span=3, icon="key", name="BitGo Express", tech="[Vendor proxy]",
         desc="Holds wallet passphrases. Placement UNDECIDED", color="d"),
], height=92)
d.via("outbound HTTPS only · gRPC to Temporal", [("API keys and tokens", "n"), ("no Temporal credential", "e")])
d.layer(5, "Vendors, SaaS", [
    dict(col=0, span=2, icon="mail", name="Postmark", tech="[External]", desc="Gets the Guest email",
         color="n", external=True),
    dict(col=2, span=3, icon="workflow", name="Temporal Cloud", tech="[External system]",
         desc="No client credential configured", color="n", external=True),
    dict(col=5, span=3, icon="key", name="BitGo", tech="[External system]", desc="Holds the keys, ADR-0004",
         color="n", external=True),
    dict(col=8, span=2, icon="exchange", name="Binance", tech="[External]", desc="Orders, withdrawals",
         color="n", external=True),
    dict(col=10, span=2, icon="eye", name="Didit", tech="[External]", desc="Screening", color="n",
         external=True),
], height=92)
