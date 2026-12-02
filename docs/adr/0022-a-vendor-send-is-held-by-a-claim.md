# A send through a custody vendor is held by a claim, not a lock

The Architecture standard's Locking section asks for a pessimistic `getAndLock` before an irreversible operation. Its Transaction boundaries section forbids holding a database lock or transaction across a call to a vendor. A custody-service transfer (#22) is both: a BitGo send is irreversible, and it is a vendor call that can take up to the client's 5 s read timeout. A lock taken before the send would have to be held through it, or released before it, which then guards nothing. We would rather hold the transfer with a committed claim, and let the vendor's own idempotency stop a second send.

## What this means

- **A claim, committed before the call**: the delivery that records or resumes a transfer sets `claimed_until` to now plus `application.transfer.claim` in a short transaction with optimistic locking, and commits before it asks BitGo. The claim outlasts every vendor call one delivery can make, each bounded by the client's connect and read timeouts, and the consumer's retries span longer than the claim, so a redelivery after a delivery died reaches the vendor look-up instead of the dead-letter topic. A test pins both limits. Another delivery that finds the claim live throws a retryable `TransferRaceException` and sends nothing.
- **Settled in a second short transaction**: the result of the send (completed or failed) is written and published through the outbox in a transaction of its own. A call that settles nothing clears the claim, so the next delivery may take the transfer at once.
- **The vendor is the last guard**: every send carries the transfer's public ID as BitGo's `sequenceId`, of which BitGo accepts one send only. A delivery that resumes a transfer whose send was attempted (`send_attempted_at`, committed just before the call) first looks it up by `sequenceId` and sends only when BitGo has not seen it. A claim that expires during a slow call therefore cannot cause a second send.
- **The same pattern everywhere a vendor call changes the world**: the Deposit Address pool's reservation (ADR-0004, ADR-0020) already holds its slot with a `claimed_until` claim. The next change that sends through a vendor (venue-service withdrawals, #27) follows this ADR. Its last guard is a look-up, not the vendor's key (below).

## Considered Options

- **`getAndLock` held across the call**: the standard's Locking rule, but it breaks its Transaction boundaries rule, holds a row lock and a connection for up to the read timeout, and a dead connection leaves the send's outcome unknown either way.
- **`getAndLock` in short transactions before and after the call, with no lock during it**: follows both rules on paper, but two deliveries can still both reach the send, so it guards nothing the claim does not.
- **No guard but the vendor's `sequenceId`**: BitGo would refuse the second send, but both deliveries would race to publish a result, and the refusal would have to be told apart from a real one.

## Consequences

- This departs from the Architecture standard's Locking rule under ADR-0010, for operations whose irreversible step is a vendor call. The standard's crypto-swap departures list is to point here.
- The guarantee rests on the vendor honouring its idempotency key. That BitGo answers 404 for a `sequenceId` it has not seen is to be checked in its test environment before go-live (#47).
- A transfer stays in flight while its outcome is unknown. Bounded retries end in a dead-letter topic for an operator, never in a guessed result.

## Binance withdrawals (#27)

Binance's documentation describes `withdrawOrderId` on `POST /sapi/v1/capital/withdraw/apply` only as a client-side ID that the withdrawal history can be queried by. It does not say that a repeated one is refused, so for a Binance withdrawal the last guard is our own look-up:

- Every withdrawal carries its public ID as `withdrawOrderId`.
- A delivery that resumes a withdrawal whose send was attempted first queries `GET /sapi/v1/capital/withdraw/history` by that `withdrawOrderId`, from the attempt time and within Binance's 7-day query window. It sends only when Binance has no record of it.
- When the look-up fails or its answer is unclear, the withdrawal stays in flight. Bounded retries end in the dead-letter topic for an operator, never in a second send.

The residual risk is a lag between Binance accepting a withdrawal and the withdrawal appearing in its history: a resend inside that window would not be stopped by the look-up. The claim keeps a second delivery out while the first is live, so the window opens only when a delivery dies after the send and its claim expires before the history shows the withdrawal. Before go-live, Binance's test environment must show whether a repeated `withdrawOrderId` is refused, and how soon a new withdrawal appears in the history. If the lag can outlast the claim, the claim is lengthened to cover it.
