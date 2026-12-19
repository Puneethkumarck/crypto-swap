from svgkit import Board

d = Board("P6 · Vendor polling and reconciliation",
          "One lane per job. Every instance schedules every job; ShedLock lets one run at a time, "
          "for at most 10 minutes.", columns=12)
d.lane("S", "clock", "Schedules", "d", "Spring scheduler")
d.lane("DC", "swap", "Deposit credit poll", "b", "venue-service")
d.lane("WC", "swap", "Withdrawal confirmation poll", "b", "venue-service")
d.lane("R", "outbox", "Venue Outbox relay", "b", "venue-service")
d.lane("WH", "vault", "Webhook reconciliation", "b", "custody-service")
d.lane("OV", "vault", "Confirmation overdue alert", "b", "custody-service")

d.card("S", 0, "Fixed delay per job, on every instance", kind="Trigger", span=4, number=False)

d.card("DC", 0, "Deposit Watch, every 30 s: ShedLock depositCreditPollTask", kind="Lock · shedlock", span=4)
d.card("DC", 4, "Next page of open watches in deposit_watch", kind="Table · @Version", span=3)
d.card("DC", 7, "Deposit history", kind="Binance · HTTPS", span=2, color="n")
d.card("DC", 9, "Credit or failed check, with event in venue_outbox_record", kind="Tables", span=3)

d.card("WC", 0, "Withdrawal Executor, every 30 s: ShedLock withdrawalConfirmationPollTask", kind="Lock · shedlock", span=4)
d.card("WC", 4, "Next page of accepted withdrawals in venue_withdrawal", kind="Table · @Version", span=3)
d.card("WC", 7, "Withdrawal history", kind="Binance · HTTPS", span=2, color="n")
d.card("WC", 9, "Completed, failed or parked, with event in venue_outbox_record", kind="Tables", span=3)

d.card("R", 0, "Polls venue_outbox_record every 2 s", kind="Poller", span=4)
d.card("R", 4, "venue-deposit-watch-status-notifications: DepositCreditedEvent", kind="Topic", span=4, color="d")
d.card("R", 8, "venue-withdrawal-status-notifications: WithdrawalSettledEvent", kind="Topic", span=4, color="d")
d.card("R", 4, "venueCredited signal to P3 Exchange lifecycle", kind="Next", span=4, color="d")
d.card("R", 8, "payoutSettled signal to P3 Exchange lifecycle", kind="Next", span=4, color="d")

d.card("WH", 0, "Custody Jobs, every 10 min: ShedLock transferWebhookReconciliationTask", kind="Lock · shedlock", span=4)
d.card("WH", 7, "List and add transfer webhooks", kind="BitGo · HTTPS", span=2, color="n")

d.card("OV", 0, "Custody Jobs, every 5 min: ShedLock transferConfirmationOverdueTask", kind="Lock · shedlock", span=4)
d.card("OV", 4, "Accepted sends past deadline in transfer", kind="Table", span=3)
d.card("OV", 9, "ERROR log once per transfer, for the Operator", kind="Alert", span=3, color="x")
