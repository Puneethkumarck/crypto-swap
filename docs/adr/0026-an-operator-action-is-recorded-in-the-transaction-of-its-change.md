# An operator action is recorded in the transaction of its change

The Architecture standard says one transaction writes one aggregate. #35 brings the first operator action, pausing the creation of Exchanges, and with it the audit trail ADR-0025 asks for: every operator action is recorded with the operator, the action, its subject and the time. If the change and its record were written in separate transactions, a crash between them would leave a change nobody can account for, or a record of a change that never happened. Both defeat the trail. The record is append-only: it is never updated, takes no lock and cannot conflict with another write, which is what an outbox row already is beside the aggregate that emits it. We would rather write the record in the transaction of the change than give up that guarantee to keep the rule to the letter.

## What this means

- **Change and record commit together**: a command handler that carries out an operator action saves the aggregate it changes and an `OperatorAction` record in one transaction. Either both are stored or neither is. A test shows that a record that cannot be written rolls the change back.
- **Only the record may share**: the second write is always an `OperatorAction`, which is created once and never updated, read or locked by the handler that writes it. Two aggregates the handler changes still need two transactions, as the standard says.
- **One trail across subjects**: `OperatorAction` is its own table, not part of the aggregate it records, so the trail can be read by subject (creation now, an Exchange from #36 on) in one place.

## Considered Options

- **Record through the outbox**: the change emits a domain event and a handler writes the record in its own transaction. This keeps the rule, but the record lags the change and can fail on its own, so the trail could miss an action.
- **The record as part of the aggregate**: each aggregate keeps its own history, such as the pause history. This also keeps the rule, but there would be no single trail across subjects, which the Ops Console's later issues read.

## Consequences

- This departs from the Architecture standard's "one transaction writes one aggregate" under ADR-0010; its crypto-swap departures list is to point here.
- #35 needs no code change: `CreationPauseCommandHandler` already writes the pause and its record in one transaction. Its design.md calls this a bend; it can now cite this ADR.
- Later Ops Console actions (#38, #42, #43 and others) write their record the same way.
