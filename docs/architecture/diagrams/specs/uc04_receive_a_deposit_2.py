from svgkit import Seq

d = Seq("UC-04 · Receive a deposit · 2", "Deposit dropped from the chain")
d.layer("exchange-service", "a", ("RC", "inbox", "Result Consumers"), ("ACT", "service", "Workflow Activities"))
d.layer("Platform", "d", ("WF", "workflow", "Exchange Workflow"))
d.layer("custody-service", "b", ("WR", "inbox", "BitGo Webhook Receiver"), ("DT", "eye", "Deposit Tracker"),
        ("COUT", "outbox", "Custody Outbox"))
d.layer("Vendor", "n", ("BG", "key", "BitGo"))

d.step("BG", "WR", "transfer webhook")
d.step("WR", "DT", "receive")
d.step("DT", "BG", "fetch the transfer")
d.reply("BG", "DT", "transfer now dropped")
d.step("DT", "COUT", "mark dropped, notification")
d.reply("COUT", "RC", "DepositDroppedNotification")
d.reply("RC", "WF", "signal depositDropped")
d.alt("alt", "recorded and not yet confirmed")
d.step("WF", "ACT", "dropDeposit")
d.do("ACT", "Stage back to AWAITING_DEPOSIT")
d.do("WF", "deadline again, other transfers reapplied")
d.otherwise("already confirmed")
d.step("WF", "ACT", "dropDeposit")
d.do("ACT", "no change, ERROR for an operator")
d.end()
