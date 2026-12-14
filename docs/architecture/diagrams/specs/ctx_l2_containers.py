from svgkit import Stack

d = Stack("crypto-swap · Level 2 · Containers",
          "Read top to bottom: each layer uses the one below it. Each domain service sits above the vendor it wraps.")

d.layer(1, "People", [
    dict(col=3, span=3, icon="person", name="Guest", tech="[Persona]", desc="Swaps crypto, no sign-up", color="n"),
    dict(col=6, span=3, icon="operator", name="Operator", tech="[Persona]", desc="Watches and steers Exchanges",
         color="n"),
], height=92)
d.via("HTTPS", [("one origin", "t")])
d.layer(2, "Front door", [
    dict(col=0, span=12, icon="gateway", name="Ingress", tech="[nginx]",
         desc="Forwards public routes only. Operators reach the Ops API on the internal network.",
         chips=["/  →  website", "/v1/guest  →  exchange-service", "/webhooks/bitgo  →  custody"], color="t"),
], height=96)
d.via("HTTP", [("pages", "a"), ("Guest API", "a"), ("Ops API", "a")])
d.layer(3, "Applications", [
    dict(col=0, span=3, icon="browser", name="website", tech="[Next.js]",
         desc="Estimate, start and track an Exchange", color="a"),
    dict(col=3, span=9, icon="service", name="exchange-service", tech="[Spring Boot · MySQL]",
         desc="Owns the Exchange from Estimate to payout.",
         chips=["Guest API", "Ops API", "Estimator", "Exchange Workflow", "Notifier", "Outbox"], color="a"),
], height=108)
d.via("start, signal · publish", [("Temporal SDK", "d"), ("Kafka via outbox", "d")])
d.layer(4, "Platform", [
    dict(col=0, span=3, icon="workflow", name="Temporal", tech="[Workflow engine]",
         desc="Durable timers, retries", color="d"),
    dict(col=3, span=9, icon="queue", name="Kafka", tech="[Event bus]",
         desc="Requests down, results up. Sent only from each service's outbox, keyed by Exchange ID.",
         chips=["custody.*", "venue-*", "ledger-*", "compliance-*", "+ dead-letter topics"], color="d"),
], height=96)
d.via("commands and results", [("Kafka", "d"), ("+ HTTP reads", "n")])
d.layer(5, "Domain services", [
    dict(col=0, span=3, icon="vault", name="custody", tech="[Spring Boot · MySQL]",
         desc="Deposit Addresses, transfers", color="b"),
    dict(col=3, span=3, icon="swap", name="venue", tech="[Spring Boot · MySQL]",
         desc="Quotes, Venue Orders, withdrawals", color="b"),
    dict(col=6, span=3, icon="ledger", name="ledger", tech="[Spring Boot · MySQL]",
         desc="Double-entry Postings", color="c"),
    dict(col=9, span=3, icon="check", name="compliance", tech="[Spring Boot · MySQL]",
         desc="Proceed, hold or refuse", color="c"),
], groups=[("Money movers", 0, 6), ("Books and checks", 6, 6)])
d.via("vendor APIs · each vendor sits behind one service")
d.layer(6, "Outside world", [
    dict(col=0, span=3, icon="key", name="BitGo", tech="[Custody vendor]", desc="Wallets on Bitcoin and Ethereum",
         color="n", external=True),
    dict(col=3, span=3, icon="exchange", name="Binance", tech="[The Venue]", desc="Trades and withdrawals",
         color="n", external=True),
    dict(col=6, span=3, icon="mail", name="Postmark", tech="[Email]", desc="Status emails, from the Notifier",
         color="n", external=True),
    dict(col=9, span=3, icon="eye", name="Didit", tech="[Screening]", desc="Address screening", color="n",
         external=True),
], height=92)
