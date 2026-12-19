from svgkit import Board

d = Board("Swimlane · Execute an Exchange, main route",
          "Screened clear, fresh Estimate within 2%, conversion and payout succeed. Read the numbers in order.",
          col_headers=["Estimate", "Create", "Deposit", "Post and screen", "Decide", "Sweep", "Convert, pay out",
                       "Finish"])
d.lane("G", "person", "Guest", "x", "Persona")
d.lane("W", "browser", "website", "a", "Container: Next.js")
d.lane("X", "service", "exchange-service", "a", "Container: Spring Boot")
d.lane("C", "vault", "custody-service", "b", "Container: Spring Boot")
d.lane("V", "swap", "venue-service", "b", "Container: Spring Boot")
d.lane("L", "ledger", "ledger-service", "c", "Container: Spring Boot")
d.lane("O", "check", "compliance-service", "c", "Container: Spring Boot")

d.card("G", 0, "Pick pair and amount", kind="start")
d.card("W", 0, "Exchange Form: Estimate, review, create with action secret")
d.card("X", 0, "Build Estimate")
d.card("V", 0, "Quote venue terms", number=False)
d.card("G", 1, "Give Recipient Address, optional Refund Address and email")
d.card("X", 1, "Create Exchange, start Exchange Workflow")
d.card("X", 1, "Exchange, Stage, outbox in its own database", kind="data", number=False)
d.card("C", 1, "Reserve Deposit Address")
d.card("W", 2, "Status Page: Deposit Address, Status")
d.card("G", 2, "Send coins to the Deposit Address")
d.card("C", 2, "Report confirmed deposit")
d.card("X", 3, "Record deposit, request Posting, then screening")
d.card("L", 3, "Postings: deposit, sweep, fills, payout", kind="data", span=4)
d.card("O", 3, "Screen the deposit")
d.card("X", 4, "Screening proceeds?", kind="decision")
d.card("X", 4, "Fresh Estimate within 2%?", kind="decision")
d.card("C", 5, "Sweep to the Venue funding address")
d.card("X", 6, "Request sweep, Venue Orders, payout")
d.card("V", 6, "Watch credit, fill Venue Orders, withdraw")
d.card("G", 7, "Receive coins: Finished", kind="finish")
