from svgkit import Stack

# One column per service build: exchange 0-3, custody 3-5, venue 5-7, ledger 7-9, compliance 9-12.
COLS = [("exchange", 0, 3, "a"), ("custody", 3, 2, "b"), ("venue", 5, 2, "b"), ("ledger", 7, 2, "c"),
        ("compliance", 9, 3, "c")]

d = Stack("Development · Module dependencies",
          "Each column is one service's Gradle build. A module sits above what it may depend on; strips and chips say which.")

d.layer(1, "Website build", [
    dict(col=0, span=3, icon="browser", name="website", tech="[Next.js, npm]",
         desc="Generates its TypeScript client from guest-api.json", color="a"),
], height=96)
d.via("depends on no module: reads guest-api.json, layer 5, as a file")

apps = []
for name, c, s, col in COLS:
    chips = ["→ own -api"]
    if name == "exchange":
        chips = ["→ own -api", "→ 4 clients", "→ ledger-api"]
    apps.append(dict(col=c, span=s, icon="service", name=name, tech="[application]", chips=chips, color=col))
d.layer(2, "Application modules", apps, height=104)
d.via("application → client", [("production: exchange → 4 other clients", "a"), ("test only: businessTest → own client", "n")])
d.layer(3, "Clients (Feign)", [
    dict(col=c, span=s, icon="api", name=name, tech="[-client]", color=col) for name, c, s, col in COLS
], height=60)
d.via("each client: api project(':<service>-api')", [("request and response models", "n"), ("Kafka events", "n")])

d.layer(4, "Contracts", [
    dict(col=c, span=s, icon="ledger", name=name, tech="[-api]", color=col) for name, c, s, col in COLS
], height=60)
d.via("test only", [("exchange integrationTest generates guest-api.json", "a"),
                    ("every integrationTest uses architecture-rules", "d")])

d.layer(5, "Files and test builds", [
    dict(col=0, span=3, icon="outbox", name="guest-api.json", tech="[Committed file]",
         desc="OpenAPI document in exchange-service/openapi", color="b"),
    dict(col=3, span=9, icon="check", name="architecture-rules", tech="[Platform build · test fixture]",
         desc="Shared ArchUnit rules, used by the integration-test source set of all five services", color="d"),
], height=96)
