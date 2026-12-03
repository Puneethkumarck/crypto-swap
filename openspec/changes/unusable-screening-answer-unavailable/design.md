# Design

## Context

`ComplianceServiceScreeningAdapter` (exchange-service, `infrastructure.client.compliance`) classifies a failed screening call itself: no answer, a body that broke off or a 5xx is `DependencyUnavailableException` (503); everything else, a 2xx or 3xx whose body cannot be read included, is `DependencyRefusedException` (sanitised 500). An answer with no decision, or about another Exchange, is also `DependencyRefusedException`. A `null` answer (a body of `null`) is a `NullPointerException`, which the handler answers 500 too. It is called once.

`ComplianceServiceRecordAdapter` (#36), in the same package, already follows ADR-0019: its private `translate` makes a 2xx or 3xx with an unreadable body unavailable, refuses only 400 to 499, and its method is `@Retryable(includes = DependencyUnavailableException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)`, enabled by `@EnableResilientMethods` on `ExchangeConfiguration`.

The screening runs inside creation's `WebAsyncTask`, bounded by the 15 s creation budget (`application.exchange.creation-timeout`).

## Goals / Non-Goals

**Goals:**
- Classify a failed screening call exactly as the compliance-record read does, from one place.
- Retry the screening while compliance-service is unavailable, as for a read.

**Non-Goals:**
- No change to compliance-service, its contract or `compliance-service-client`.
- No change to the creation budget or the other creation-time adapters (custody-service, venue-service).

## Decisions

### The screening is idempotent per Exchange ID, so it is retried (finding recorded for #115)

The issue asks for retries only if compliance-service's Recipient Address screening is idempotent per Exchange ID. It is:

- `RecipientAddressScreeningService.screen(exchangeId, asset, address)` (compliance-service) first looks up the first settled (clear or flagged) screening on record for that Exchange ID, Asset and address (`AddressScreeningQueryHandler.findFirstSettled`) and, when there is one, returns its decision without calling the vendor again.
- The compliance-screening spec states it: "A screening for an Exchange ID, Asset and address already screened with a clear or flagged result SHALL return the decision recorded with the first such result, without calling the vendor again, whatever unavailable results were recorded before or after it. A screening with no clear or flagged result on record SHALL be made again."
- exchange-service repeats the same request: the Exchange ID is bound to the Guest's Idempotency-Key before any call, and the Asset and address come from the same request. So the Exchange ID is the screening's idempotency key, which is what the Architecture standard's "Retries on writes ... only when the downstream accepts an idempotency key" asks for. The screening changes nothing irreversible: it records a check and answers a decision.

A screening repeated after an unavailable vendor result (no settled result on record) asks the vendor again. That is what compliance-service does for a Guest's own retry today, and a repeated vendor call is the only cost.

Alternative considered: no retry, answer 503 at once. Rejected because the issue asks for the read retry when the call is idempotent, and the Guest would otherwise see a 503 for a blip the retry absorbs.

### One classification for both compliance-service adapters

Move `ComplianceServiceRecordAdapter.translate` into a package-private final class `ComplianceServiceFailures` (`translate(ComplianceServiceException)`) in the same package, and call it from both adapters. Its rules are unchanged from #36: a broken-off body or status `<= 0` or `>= 500` is unavailable; a status below 400 (an unreadable 2xx or 3xx) is an unusable answer, unavailable; 400 to 499 is `DependencyRefusedException.refused`. `SERVICE` moves with it.

Alternative considered: copy `translate` into the screening adapter. Rejected: the copy is how the two drifted in the first place.

### Answer checks in the screening adapter

In this order, as the compliance-record adapter checks its answer:

- `null` answer or `exchangeId` missing: `DependencyUnavailableException.unusableAnswer(SERVICE, "no answer, or one without its Exchange", null)`, retried.
- `exchangeId` present and not the asked Exchange, whatever else the answer lacks: `DependencyRefusedException.unusableAnswer(SERVICE, "a decision about another Exchange", null)`, not retried (ADR-0019: our bug), logged at ERROR by the handler as every `InternalException` is.
- `decision` missing: `DependencyUnavailableException.unusableAnswer(SERVICE, "an answer without a decision", null)`, retried.
- A decision that names no known value fails Jackson's decoding, so it is a 200 that cannot be read: unavailable.

### Retry annotation

`screen` gets the same `@Retryable(includes = DependencyUnavailableException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)` as the record adapter. `@EnableResilientMethods` is already on; its comment is widened to name the creation screening.

## Risks / Trade-offs

- [Three timed-out screening calls (3 × (2 s connect + 5 s read) plus back-off) take longer than the 15 s creation budget] → The budget already answers the Guest 503 `CSW-EXC-0020` on time (`WebAsyncTask` timeout); the retries left in flight finish in the background, and a Guest's retry with the same key reuses the Exchange ID, so compliance-service answers it from its record. No new test: `ExchangeCreationBusinessTest.shouldAnswerWithinTheCreationBudgetWhenEveryCallIsSlow` already pins the budget.
- [A retry after a timeout can reach compliance-service while the first call is still asking the vendor, so the vendor is asked twice] → Accepted: compliance-service records both and answers later screenings with the first settled one (compliance-screening spec); the decision creation acts on is one compliance-service recorded.
