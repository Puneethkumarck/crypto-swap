from svgkit import Stack

d = Stack("crypto-swap · Concurrency · Level 1 · Pipelines",
          "Read top to bottom: who starts the work, the pipelines it runs through, the vendors they call. "
          "Chips name what each pipeline hands on.")

d.layer(1, "Initiators", [
    dict(col=0, span=3, icon="person", name="Guest", tech="[Persona]", desc="Create, view, act", color="n"),
    dict(col=3, span=3, icon="operator", name="Operator", tech="[Persona]", desc="Ops actions", color="n"),
    dict(col=6, span=3, icon="clock", name="Schedules", tech="[Platform]",
         desc="Spring scheduler and ShedLock; fixed delays per job", color="d"),
    dict(col=9, span=3, icon="key", name="BitGo", tech="[External system]", desc="Transfer webhook hint",
         color="n", external=True),
], height=96)
d.via("start", [("HTTP", "n"), ("fixed-delay and cleanup trigger", "d"), ("HTTPS webhook", "n")])
d.layer(2, "Entry pipelines", [
    dict(col=0, span=6, icon="api", name="P1 Guest and operator requests", tech="[Data pipeline]",
         desc="Concern: overlapping requests on one Exchange",
         chips=["P7: reserve address", "P3: start, signals", "P4: Write-offs", "P5: Status",
                "Didit via compliance"], color="a"),
    dict(col=6, span=3, icon="gear", name="P6 Vendor polling", tech="[Data pipeline]",
         desc="And reconciliation. Concern: jobs on several instances",
         chips=["P3: credits, results", "Binance: history", "BitGo: webhooks"], color="a"),
    dict(col=9, span=3, icon="inbox", name="P2 Deposit intake", tech="[Data pipeline]",
         desc="Concern: repeated and racing webhook hints",
         chips=["P3: deposits", "P7: pool lock", "BitGo: fetch"], color="a"),
], height=182)
d.via("outbox and Kafka", [("Kafka", "d")])
d.layer(3, "Lifecycle", [
    dict(col=0, span=12, icon="workflow", name="P3 Exchange lifecycle", tech="[Data pipeline]",
         desc="Deposit, screen, sweep, convert, payout or refund. Concern: at-least-once requests that move coins",
         chips=["P4: Posting requests", "P5: Status changes", "P6: watch, withdraw", "P7: address release",
                "BitGo: sends", "Binance: Venue Orders, withdrawals", "Didit: screening"], color="a"),
], height=120)
d.via("Kafka", [("requests down, results back to P3", "d")])
d.layer(4, "Supporting pipelines", [
    dict(col=0, span=4, icon="ledger", name="P4 Ledger posting", tech="[Data pipeline]",
         desc="Concern: one Posting per reference", chips=["P3: Posting results"], color="a"),
    dict(col=4, span=4, icon="vault", name="P7 Deposit Address pool", tech="[Data pipeline]",
         desc="Concern: one address, one holder", chips=["P2: shares the pool lock"], color="a"),
    dict(col=8, span=4, icon="mail", name="P5 Notices", tech="[Data pipeline]",
         desc="Concern: one email per notice kind", chips=["Postmark: email"], color="a"),
], height=100)
d.via("vendor APIs", [("HTTPS", "n")])
d.layer(5, "Vendors", [
    dict(col=0, span=3, icon="key", name="BitGo", tech="[External system]", desc="P2, P3, P6", color="n",
         external=True),
    dict(col=3, span=3, icon="exchange", name="Binance", tech="[External system]", desc="P3, P6", color="n",
         external=True),
    dict(col=6, span=3, icon="eye", name="Didit", tech="[External system]", desc="P3; P1 via compliance-service",
         color="n", external=True),
    dict(col=9, span=3, icon="mail", name="Postmark", tech="[External system]", desc="P5", color="n",
         external=True),
], height=84)
