from svgkit import Seq

d = Seq("UC-04 · Receive a deposit · 3", "Transfer webhooks kept registered")
d.layer("custody-service", "b", ("JOB", "clock", "Custody Jobs"))
d.layer("Vendor", "n", ("BG", "key", "BitGo"))

d.alt("loop", "every 10 min, one replica at a time")
d.step("JOB", "BG", "list webhooks of each wallet")
d.reply("BG", "JOB", "webhooks, confirmations, condition")
d.alt("opt", "a needed threshold has no usable webhook")
d.step("JOB", "BG", "create webhook")
d.end()
d.alt("opt", "a suspended webhook of ours is replaced")
d.step("JOB", "BG", "delete webhook")
d.end()
d.end()
d.note("A failed run sets the gauge transfer.webhooks.reconciliation.failed to 1 and logs at ERROR")
