from svgkit import Seq

d = Seq("UC-12 · Notify the Guest · 12.2 Operator reissues an action link", "The operator orders a new link; the Guest gets it by email, the operator never sees it")
d.layer("People", "n", ("G", "person", "Guest"), ("OP", "operator", "Operator"))
d.layer("exchange-service", "a", ("KEY", "gateway", "Operator Key Filter"), ("OAPI", "api", "Ops Console API"),
        ("TOK", "key", "Action Tokens"), ("AUD", "database", "Operator Audit Trail"),
        ("PMA", "api", "Postmark Adapter"))
d.layer("Vendor", "n", ("PM", "cloud", "Postmark"))

d.step("G", "OP", "asks for a new link, proves deposit")
d.step("OP", "KEY", "order reissue: email, reason")
d.step("KEY", "OAPI", "admitted, operator as principal")
d.alt("alt", "approval not open and no Refund Address wanted")
d.reply("OAPI", "OP", "409, no token, nothing sent")
d.otherwise("waits for the Guest")
d.step("OAPI", "AUD", "order and REISSUE_ACTION_LINK")
d.step("OAPI", "TOK", "new token, commit its hash")
d.step("OAPI", "PMA", "email with the link and why")
d.step("PMA", "PM", "send email")
d.reply("PM", "PMA", "message ID")
d.do("OAPI", "record outcome SENT")
d.reply("OAPI", "OP", "200 SENT, no token, no link")
d.end()
d.do("G", "acts with the link while it is valid")
