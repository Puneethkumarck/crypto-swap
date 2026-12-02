# A Venue poll counts only its own failures and has no deadline

The Architecture standard's scheduled-jobs rule says a job counts attempts on each item and moves the item to a failed state at `application.schedule.{job}.max-attempts` (default 5), so a poison item cannot loop for ever. venue-service's deposit-credit poll (#23) asks Binance's deposit history, every 30 s, about each swept deposit exchange-service asked it to watch, and reports the credit when it comes. Issue #23 requires that "a late credit is reported when it happens". A Binance credit can take hours, and Binance can be unavailable or rate-limit us for longer than five polls. If a poll that finds the deposit not yet credited, or finds Binance down, counted as an attempt, a slow or briefly unreachable Venue would fail watches whose credit then arrives unreported.

## What this means

- **A pending answer is not a failed attempt**: a poll that learns the deposit is not yet credited counts nothing. A watch has no deadline.
- **A Venue-wide failure counts against no watch**: when Binance is unavailable, rate-limits us or refuses our credentials, every watch would fail alike. The poll stops at the first such answer and tries again at its next run, so an outage costs one call per poll.
- **Failures specific to a watch are counted**: a credit Binance reports that is not a positive amount of the watch's Asset counts against that watch, and at `max-attempts` the watch is FAILED and logged at ERROR.
- **No watch holds the head of the queue**: each poll takes the next page of open watches after the last one it asked about, so watches that never credit (a rejected deposit, a wrong hash) cost one call each per round and never starve newer ones.

## Considered Options

- **Follow the rule as written, counting every poll**: a watch would fail after five polls, 2.5 minutes, long before most credits. This contradicts #23.
- **Count every failed poll, Venue outages included, with a long max-attempts**: a long enough outage fails every open watch at once, and each failed watch needs an operator.
- **A deadline per watch (for example 7 days), then FAILED**: bounds the work and gives operators a list. But it reports nothing for a credit after the deadline, which #23 rules out, unless a later event is added for it.

## Consequences

- This departs from the Architecture standard's scheduled-jobs rule under ADR-0010, for the deposit-credit poll and the withdrawal confirmation poll only.
- A deposit the Venue rejects keeps its watch open, and exchange-service learns nothing until an operator acts (#35). Whether a rejected deposit or a FAILED watch should publish an event of its own is left to the ticket that consumes the result.
- The watch's lifecycle is WATCHING to CREDITED or FAILED. It is the standard aggregate (public ID, `ChangeResult`, `StateMachine` table, `statusHistory`, status map), as ADR-0020 requires of anything that publishes an event. WATCHING to CREDITED publishes the credit; WATCHING to FAILED publishes nothing. A failure counted below `max-attempts` changes the watch's count, not its status.

## The withdrawal confirmation poll (#27)

Binance sends no webhook for withdrawals either, so venue-service polls its withdrawal history until each withdrawal it sent is confirmed. Here the rule as written is worse than late: a withdrawal failed at `max-attempts` while Binance is still processing it would publish "failed" for coins that may already have left the Venue, and exchange-service could then retry or refund and pay twice. The same counting applies, with one difference at the limit:

- **A pending answer is not a failed attempt**: Binance's statuses 0 (email sent), 2 (awaiting approval) and 4 (processing) count nothing. A withdrawal has no deadline.
- **A Venue-wide failure counts against no withdrawal**, as for a watch.
- **Failures specific to a withdrawal are counted**: for example status 6 (completed) with no transaction hash or no fee.
- **At `max-attempts` the withdrawal is parked, not failed**: it moves to a PARKED status for an operator, is logged at ERROR, and publishes nothing. PARKED is distinct from FAILED because, unlike a watch, a FAILED withdrawal publishes a result.
- **"Failed" is published only when Binance says so**: status 1 (cancelled), 3 (rejected) or 5 (failure) publishes a failed result with the reason; status 6 with its hash and fee publishes a completed result.
- **No withdrawal holds the head of the queue**: the poll pages through open withdrawals as it does through watches.
