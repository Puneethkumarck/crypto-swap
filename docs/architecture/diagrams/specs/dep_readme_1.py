from svgkit import Stack

d = Stack("Deployment · Level 1 · Provider landscape",
          "Who works with which provider. Chips in a persona box name the providers that persona works with.")

d.layer(1, "People", [
    dict(col=0, span=3, icon="person", name="Guest", tech="[Persona: external]",
         chips=["production hosting"], color="n"),
    dict(col=3, span=3, icon="operator", name="Operator", tech="[Persona: internal]",
         chips=["production hosting"], color="n"),
    dict(col=6, span=6, icon="person", name="Maintainer and coding agents", tech="[Persona: employee, agent]",
         chips=["laptop", "GitHub", "Anthropic"], color="n"),
], height=88)
d.via("today: the laptop and GitHub's runners · later: production hosting")
d.layer(2, "What the system runs on", [
    dict(col=0, span=3, icon="gear", name="Developer laptop", tech="[Provider: own hardware]",
         desc="Docker engine, JDK 25, Node", color="c"),
    dict(col=3, span=3, icon="cloud", name="Tunnel", tech="[ngrok or cloudflared]",
         desc="Local only", color="n", external=True),
    dict(col=6, span=3, icon="cloud", name="Production hosting", tech="[Provider: UNDECIDED]",
         chips=["ingress", "private network", "compute", "MySQL", "Kafka"], color="c"),
    dict(col=9, span=3, icon="workflow", name="Temporal Cloud", tech="[SaaS, ADR-0005]",
         desc="Production target", color="n", external=True),
], height=142)
d.via("laptop: vendor test environments · production: live accounts, later")
d.layer(3, "Vendors", [
    dict(col=0, span=2.4, icon="key", name="BitGo", tech="[Custody]",
         desc="Test environment; production later", color="n", external=True),
    dict(col=2.4, span=2.4, icon="exchange", name="Binance", tech="[The Venue]",
         desc="Production only; stubbed locally", color="n", external=True),
    dict(col=4.8, span=2.4, icon="eye", name="Didit", tech="[Screening]",
         desc="Sandbox; production later", color="n", external=True),
    dict(col=7.2, span=2.4, icon="mail", name="Postmark", tech="[Email]",
         desc="Test token; production later", color="n", external=True),
    dict(col=9.6, span=2.4, icon="api", name="Hoodi RPC", tech="[Testnet node]",
         desc="Ethereum public RPC, read by the Binance stub", color="n", external=True),
], height=106)
d.via("builds on the laptop and on GitHub's runners pull from", [("images", "n"), ("libraries", "n")])
d.layer(4, "What delivers and administers it", [
    dict(col=0, span=3, icon="api", name="GitHub", tech="[Provider]",
         chips=["Repository", "Issues", "Actions", "Actions cache", "Packages, planned"], color="c"),
    dict(col=3, span=2.5, icon="cloud", name="Docker Hub", tech="[Image registry]",
         color="n", external=True),
    dict(col=5.5, span=3.5, icon="cloud", name="Package registries", tech="[External systems]",
         desc="Maven Central, Gradle Plugin Portal, npm registry, JDK and Node downloads",
         color="n", external=True),
    dict(col=9, span=3, icon="gear", name="Anthropic", tech="[Provider]",
         desc="Claude Code agents; engineering standards as artifacts", color="c"),
], height=156)
