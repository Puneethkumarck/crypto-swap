from svgkit import Seq

d = Seq("UC-14 · Refund a cooldown deposit · 14.2 Review of a held deposit", "An operator decides REFUND or KEEP; the decision is recorded in compliance-service first")
d.layer("People", "n", ("OP", "operator", "Operator"))
d.layer("exchange-service", "a", ("OAPI", "api", "Ops Console API"), ("AUD", "database", "Operator Audit Trail"),
        ("ACT", "gear", "Workflow Activities"))
d.layer("Platform", "d", ("XWF", "workflow", "Extra Deposit Workflow"))
d.layer("compliance-service", "c", ("CMP", "api", "Compliance API"), ("CR", "eye", "Compliance Review"),
        ("SCR", "check", "Screening Consumers"))

d.note("HOLD or REFUSE moved the record to SCREENING_HELD, Exchange reads Verifying DEPOSIT_REVIEW")
d.step("OP", "OAPI", "review decision, REFUND or KEEP")
d.alt("opt", "outcome REFUND")
d.step("OAPI", "CMP", "read latest screening result")
d.end()
d.step("OAPI", "CMP", "record review decision")
d.step("CMP", "CR", "outcome, reference, operator, key")
d.step("OAPI", "AUD", "change and its operator action")
d.step("OAPI", "XWF", "changed, via outbox")
d.alt("alt", "REFUND, screening was UNAVAILABLE")
d.step("XWF", "ACT", "screen the deposit again")
d.step("ACT", "SCR", "DepositScreeningRequest")
d.otherwise("REFUND, vendor answered")
d.step("XWF", "ACT", "screen address, refund as in 14.1")
d.otherwise("KEEP")
d.note("KEPT, blocked, report due, address kept")
d.step("OP", "OAPI", "record report, time made")
d.end()
