from svgkit import Stack

d = Stack("Deployment · Level 3 · Local sandbox",
          "One laptop. Read top to bottom: each layer opens connections to the one below. Ports are on localhost.")

d.layer(1, "Developer", [
    dict(col=0, span=4, icon="person", name="Developer as Guest", tech="[Persona: Guest]", desc="Browser",
         color="n"),
    dict(col=4, span=4, icon="operator", name="Developer as Operator", tech="[Persona: Operator]",
         desc="curl with the ops-local key", color="n"),
    dict(col=8, span=4, icon="person", name="Developer", tech="[Persona: employee]",
         desc="Runs and inspects the sandbox", color="n"),
], height=80)
d.via("HTTP on localhost", [("3100 pages, /v1/guest", "t"), ("8070 /ops/v1, Bearer key", "a"),
                            ("8233 Temporal UI", "d"), ("8090 stub switches", "n")])
d.layer(2, "Entry points", [
    dict(col=0, span=5, icon="gateway", name="proxy", tech="[nginx 1.29 · compose]",
         desc="Ingress on port 3100. Sets X-Client-IP.",
         chips=["/  →  :3000 website", "/v1/  →  :8070 exchange"], color="t"),
    dict(col=5, span=3, icon="cloud", name="Tunnel", tech="[ngrok or cloudflared]",
         desc="Optional. BitGo webhooks in, straight to custody 8071", color="n", external=True),
    dict(col=8, span=4, icon="gear", name="local/sandbox.sh", tech="[Script on the host]",
         desc="Builds the jars, starts and checks each one",
         chips=["up · status · down", "health 9070–9074"], color="a"),
], height=136)
d.via("HTTP to host.docker.internal", [("3000", "a"), ("8070", "a"), ("tunnel → 8071", "n")])
d.layer(3, "Host processes", [
    dict(col=0, span=3, icon="browser", name="website", tech="[Next.js dev server]",
         desc="W1 to W5", chips=["3000"], color="a"),
    dict(col=3, span=9, icon="service", name="exchange-service", tech="[Spring Boot jar]",
         desc="E1 to E19. Calls the four services below, Temporal, and Postmark.",
         chips=["8070 : 9070", "gRPC 7233 → temporal", "HTTPS → Postmark"], color="a"),
], groups=[("Host OS: macOS or Linux", 0, 12)], height=112)
d.via("/internal/v1 over HTTP", [("8071", "b"), ("8072", "b"), ("8073", "c"), ("8074", "c")])
d.layer(4, "Host processes", [
    dict(col=0, span=3, icon="vault", name="custody", tech="[Spring Boot jar]", desc="C1 to C8",
         chips=["8071 : 9071"], color="b"),
    dict(col=3, span=3, icon="swap", name="venue", tech="[Spring Boot jar]", desc="V1 to V6",
         chips=["8072 : 9072"], color="b"),
    dict(col=6, span=3, icon="ledger", name="ledger", tech="[Spring Boot jar]", desc="L1 to L4",
         chips=["8073 : 9073"], color="c"),
    dict(col=9, span=3, icon="check", name="compliance", tech="[Spring Boot jar]", desc="O1 to O6",
         chips=["8074 : 9074"], color="c"),
], groups=[("Host OS: macOS or Linux", 0, 12)], height=112)
d.via("each service: JDBC 3307 · Kafka 9092", [("custody → 3080", "b"), ("venue → 8090", "b")])
d.layer(5, "Docker compose", [
    dict(col=0, span=2.75, icon="key", name="bitgo-express", tech="[Vendor proxy]",
         chips=["3080", "amd64"], color="n"),
    dict(col=2.75, span=2.5, icon="exchange", name="binance-stub", tech="[Python stub]",
         chips=["8090"], color="n"),
    dict(col=5.25, span=2.25, icon="database", name="mysql", tech="[MySQL 8.4]",
         chips=["3307", "5 databases"], color="b"),
    dict(col=7.5, span=2.25, icon="queue", name="kafka", tech="[Kafka 4.4.0]", chips=["9092"], color="d"),
    dict(col=9.75, span=2.25, icon="workflow", name="temporal", tech="[Dev server]",
         chips=["7233", "UI 8233"], color="d"),
], groups=[("Compose project crypto-swap-local; proxy, in layer 2, is part of it too", 0, 12)], height=104)
d.via("HTTPS over the internet", [("compliance → Didit", "c"), ("exchange → Postmark", "a")])
d.layer(6, "Vendor test environments", [
    dict(col=0, span=3, icon="key", name="BitGo test", tech="[External system]",
         desc="Wallet API; sends webhooks through the tunnel", color="n", external=True),
    dict(col=3, span=3, icon="eye", name="Hoodi RPC", tech="[Ethereum public RPC]",
         desc="Deposit amounts by tx hash, JSON-RPC", color="n", external=True),
    dict(col=6, span=3, icon="check", name="Didit sandbox", tech="[External system]",
         desc="Screening, from compliance", color="n", external=True),
    dict(col=9, span=3, icon="mail", name="Postmark", tech="[External, test token]",
         desc="Email notice from exchange; delivers none", color="n", external=True),
], height=106)
