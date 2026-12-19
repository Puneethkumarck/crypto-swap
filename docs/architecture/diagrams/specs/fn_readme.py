from svgkit import Board

d = Board("Functional view · process map",
          "Seven processes, numbered P1 to P7. Each has its own diagram; the hand-offs are in the Connection points table.")
d.lane("M", "exchange", "Exchange path", "a", "What every Exchange goes through")
d.lane("X", "service", "Exceptions", "a", "Coins that go back, or were not expected")
d.lane("N", "mail", "Notices", "a")
d.lane("O", "operator", "Operator", "x", "Settles what the system cannot")
d.lane("W", "cloud", "Outside crypto-swap", "n")
d.card("M", 0, "P1 Get an Estimate: Guest learns what they will probably receive", kind="process")
d.card("M", 1, "P2 Create an Exchange: Deposit Address and private link", kind="process")
d.card("M", 2, "P3 Execute an Exchange: deposit to payout", kind="process")
d.card("X", 3, "P4 Refund a deposit: deposit back to the Refund Address", kind="process")
d.card("X", 3, "P5 Handle late, Extra, Cooldown and Unassigned deposits: coins the Exchange did not expect",
       kind="process")
d.card("N", 4, "P6 Notify the Guest: email notices with action tokens", kind="process")
d.card("O", 5, "P7 Operate: Operator settles what the system cannot", kind="process", color="a")
d.card("W", 2, "Guest wallet and blockchain networks: sends and receives coins", kind="external", color="n",
       number=False, span=2)
