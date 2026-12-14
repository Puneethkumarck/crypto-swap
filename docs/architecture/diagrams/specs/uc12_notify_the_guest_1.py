from svgkit import Seq

d = Seq("UC-12 · Notify the Guest · 12.1 Email notice on a Status change", "A Status change becomes at most one email notice of each kind")
d.layer("People", "n", ("G", "person", "Guest"))
d.layer("website", "a", ("WEB", "browser", "Status Page"))
d.layer("exchange-service", "a", ("ACT", "gear", "Workflow Activities"), ("OBX", "outbox", "Exchange Outbox"),
        ("NTF", "mail", "Notifier"), ("AGG", "service", "Exchange Aggregate"), ("TOK", "key", "Action Tokens"),
        ("PMA", "api", "Postmark Adapter"))
d.layer("Vendor", "n", ("PM", "cloud", "Postmark"))

d.step("ACT", "OBX", "Stage change and Status event")
d.step("OBX", "NTF", "ExchangeStatusChangedEvent")
d.step("NTF", "AGG", "read Exchange, email, own Status")
d.alt("alt", "no email, or no notice due, or already recorded")
d.do("NTF", "send nothing, make no token")
d.otherwise("approval needed or Refund Address needed")
d.step("NTF", "TOK", "new action token, store its hash")
d.step("NTF", "PMA", "notice, token in the link fragment")
d.step("PMA", "PM", "send email, tracking off")
d.reply("PM", "PMA", "message ID, or a recipient refusal")
d.do("NTF", "record SENT or UNDELIVERABLE")
d.otherwise("finished")
d.step("NTF", "PMA", "notice with status page link, no token")
d.step("PMA", "PM", "send email")
d.do("NTF", "record the notice")
d.end()
d.step("G", "WEB", "open link, token stands in for secret")
