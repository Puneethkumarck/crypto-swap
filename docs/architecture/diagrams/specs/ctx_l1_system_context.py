from svgkit import Stack

d = Stack("crypto-swap · Level 1 · System context",
          "Read top to bottom: who uses crypto-swap, the system, the vendors it depends on, and the blockchains. "
          "The Guest's wallet sits under the Guest, beside the system.")

d.layer(1, "People", [
    dict(col=0, span=4, icon="person", name="Guest", tech="[Persona: external]",
         desc="Swaps one coin for another, no account", color="n"),
    dict(col=4, span=4, icon="gear", name="Delegate", tech="[Persona: external · planned]",
         desc="AI agent acting for a Guest. Same Guest API, with Minimum Receive (ADR-0006)", color="n"),
    dict(col=8, span=4, icon="operator", name="Operator", tech="[Persona: internal]",
         desc="Reviews, recovers and approves", color="n"),
], height=104)
d.via("pages and APIs", [("Guest API", "a"), ("Ops API", "a")])
d.layer(2, "The system", [
    dict(col=2.45, span=9.55, icon="service", name="crypto-swap", tech="[Software system]",
         desc="Estimates, holds the deposit, trades on a Venue, records the Ledger, pays out", color="a"),
], height=80)
d.via("vendor APIs and webhooks\u00a0\u00a0", [("HTTPS", "n")])
d.layer(3, "Vendors and wallets", [
    dict(col=0, span=2.45, icon="vault", name="Guest wallet", tech="[External system]",
         desc="Guest's own wallet", color="n", external=True),
    dict(col=2.45, span=2.45, icon="key", name="BitGo", tech="[Custody vendor]",
         desc="Holds keys, Deposit Addresses, sends", color="n", external=True),
    dict(col=4.9, span=2.25, icon="exchange", name="Binance", tech="[The Venue]",
         desc="Prices, Venue Orders, withdrawals", color="n", external=True),
    dict(col=7.15, span=2.6, icon="eye", name="Didit", tech="[Screening vendor]",
         desc="Address and transfer risk", color="n", external=True),
    dict(col=9.75, span=2.25, icon="mail", name="Postmark", tech="[Email vendor]",
         desc="Delivers email notices to the Guest", color="n", external=True),
], height=108)
d.via("on-chain transfers")
d.layer(4, "Blockchains", [
    dict(col=0, span=7.15, icon="cloud", name="Blockchain networks", tech="[External system]",
         desc="Bitcoin and Ethereum (USDT, USDC as ERC-20)", color="n", external=True),
], height=80)
