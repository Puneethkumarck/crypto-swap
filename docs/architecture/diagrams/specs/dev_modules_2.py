from svgkit import Stack

d = Stack("Development · The hexagonal layer rule",
          "Layers 1 and 2 are packages under com.cryptoswap.<name>: an adapter may use only the core. Layer 3 checks it.")

d.layer(1, "Adapters", [
    dict(col=0, span=6, icon="inbox", name="APPLICATION", tech="[Layer: inbound adapters]",
         chips=["application.controller", ".stream", ".job", ".security"], color="t"),
    dict(col=6, span=6, icon="outbox", name="INFRASTRUCTURE", tech="[Layer: outbound adapters]",
         chips=["infrastructure.db", ".client", ".stream", ".workflow"], color="t"),
], height=96)
d.via("may use only these three; never each other", [("DOMAIN", "a"), ("CONTRACTS", "b"), ("CONFIG", "n")])
d.layer(2, "Core", [
    dict(col=0, span=5, icon="service", name="DOMAIN", tech="[Layer: model, services, ports]",
         chips=["domain", "uses no other layer"], color="a"),
    dict(col=5, span=4, icon="ledger", name="CONTRACTS", tech="[Layer]",
         chips=["api.model", "uses no other layer"], color="b"),
    dict(col=9, span=3, icon="gear", name="CONFIG", tech="[Layer]",
         chips=["application.config", "may use any layer"], color="n"),
], height=110)
d.via("checked by", [("architectureTest, in make fast", "e")])
d.layer(3, "Rules", [
    dict(col=0, span=12, icon="check", name="ArchitectureTest", tech="[ArchUnit · each service's integration-test source set]",
         chips=["layersRespectDependencyDirection", "domainIsFrameworkFree",
                "domainUsesSpringOnlyForWiringAndTransactions", "entitiesStayInPersistenceAdapters",
                "controllersStayInApplication", "adaptersImplementDomainPorts", "generalCodingRules"],
         color="e"),
], height=104)
