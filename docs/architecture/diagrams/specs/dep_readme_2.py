from svgkit import Stack

ENVS = [("Local sandbox", 0, 4), ("Workstation build and CI · same shape", 4, 4),
        ("Production · TARGET, NOT BUILT", 8, 4)]

d = Stack("Deployment · Level 2 · Environment allocation",
          "Each column is one environment; each layer, one kind of resource. Layers 4 and 5 are shared by every environment.")

d.layer(1, "Where our code runs", [
    dict(col=0, span=4, icon="service", name="Host processes", tech="[Resource: laptop OS]",
         desc="5 service JVMs, next dev", color="a"),
    dict(col=4, span=4, icon="gear", name="Runner or laptop", tech="[GitHub Actions, own hardware]",
         desc="ubuntu-latest runner, or the laptop. Gradle, test JVMs", color="a"),
    dict(col=8, span=4, icon="service", name="Private network", tech="[Resource: UNDECIDED]",
         desc="Services, MySQL, Kafka", color="a"),
], groups=ENVS, height=96)
d.via("each environment's own resources")
d.layer(2, "Platform", [
    dict(col=0, span=4, icon="queue", name="crypto-swap-local", tech="[Resource: Docker compose]",
         chips=["MySQL", "Kafka", "Temporal dev server", "bitgo-express", "binance-stub", "nginx"],
         color="d"),
    dict(col=4, span=4, icon="queue", name="Testcontainers", tech="[Resource: Docker, per suite]",
         chips=["MySQL", "Kafka", "Temporal dev server"], color="d"),
    dict(col=8, span=2, icon="gateway", name="Ingress", desc="Resource: UNDECIDED", color="d"),
    dict(col=10, span=2, icon="workflow", name="Temporal",
         desc="Temporal Cloud namespace, SaaS", color="n", external=True),
], height=132)
d.via("vendors, or what stands in for them")
d.layer(3, "Vendors", [
    dict(col=0, span=4, icon="key", name="Vendor test accounts", tech="[Resource]",
         desc="BitGo test, Didit sandbox, Postmark test token", color="n", external=True),
    dict(col=4, span=4, icon="api", name="WireMock", tech="[In the test JVM]",
         desc="BitGo, Binance, Didit, Postmark stubs", color="n", external=True),
    dict(col=8, span=4, icon="key", name="Production accounts", tech="[Resource]",
         desc="BitGo, Binance, Didit, Postmark", color="n", external=True),
], height=96)
d.via("shared, observed", [("same tags in local and in tests", "d")])
d.layer(4, "Shared images", [
    dict(col=0, span=8, icon="database", name="Pinned image tags", tech="[Resource: Docker Hub]",
         desc="Used by the compose project and by Testcontainers",
         chips=["mysql 8.4", "apache/kafka 4.4.0", "temporalio/temporal 1.10.1"], color="d"),
], height=104)
d.layer(5, "Shared source", [
    dict(col=0, span=12, icon="api", name="crypto-swap repository", tech="[GitHub · source of every build]",
         chips=["local sandbox: observed", "workstation build and CI: observed", "production: target only"],
         color="d"),
], height=80)
