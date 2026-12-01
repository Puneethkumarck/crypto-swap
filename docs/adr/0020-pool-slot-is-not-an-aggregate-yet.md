# A Deposit Address pool slot is not a public aggregate yet

The Architecture standard gives every aggregate a public ID, transitions that return a `ChangeResult`, a static `StateMachine` table with its own exception, a stored `statusHistory` and a map from internal to external status. custody-service's Deposit Address pool slot (ADR-0004) moves between reserved, held and free, but in v1 nothing outside custody-service sees that lifecycle: no event announces it, no API returns its status, and exchange-service knows only the address it was given. Building the full aggregate now would add a public ID, a history and a status map that nothing reads. We would rather keep the slot an internal record until something exposes its lifecycle.

## What this means

- **Internal record**: `DepositAddress` has its internal, time-based ID only. Its transitions (`assignTo`, `claimFor`, `fillIn`) return the record, and their guards live in the methods, each covered by a unit test.
- **Built when read**: the first change that publishes an event about a slot, or returns its status from an API, adds the public ID, the `ChangeResult`, the `StateMachine` table and its exception, and `statusHistory` with the status map. Releasing an address after use (#22) and the cooldown (#33) are the likely first.
- **Nowhere else**: this covers the pool slot only. Exchanges and every other aggregate follow the standard.

## Considered Options

- **Build the full aggregate now**: follows the standard, but adds a history and a status map nobody reads, and another review round before #10 can merge.
- **Build only the state machine now**: guards the transitions in one table, but splits the aggregate pattern across two changes.

## Consequences

- This departs from the Architecture standard's aggregate rules under ADR-0010, for the pool slot only; its crypto-swap departures list is to point here.
- The change that exposes the slot's lifecycle carries the work above and cannot skip it.
