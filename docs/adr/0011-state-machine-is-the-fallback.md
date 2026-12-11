# The standard's state machine is the fallback where Temporal is not needed

Temporal is our first choice for a lifecycle that waits, retries or times out, and it drives the Exchange lifecycle (ADR-0005). A lifecycle that needs none of that uses the Architecture Standard's state machine, held in the service's database: every asynchronous step is a triplet (`_TRIGGERED`, then `_COMPLETED` or `_FAILED`), and compensation runs after an irreversible step. Any deadline such a lifecycle has is a scheduled job under ShedLock that finds the records whose deadline has passed. An earlier version of this ADR put the Exchange lifecycle itself on the state machine and superseded ADR-0005; we reversed that, because it left the retries, the durability and the timers for us to build and prove, and Temporal already provides them.

## Consequences

- A state machine has no retries or durability of its own, so every consumer and irreversible request it relies on must be idempotent. The same holds under Temporal, where an Activity can run more than once: every Activity, consumer, irreversible request and the custody webhook has a test proving that processing it twice changes state once.
- Domain code and jobs read time only from an injected `Clock`; an architecture rule forbids reading the system clock there. Workflow code takes its time from Temporal.
- A test proves that every Stage maps to exactly one Status, and that a state machine allows exactly its listed transitions.

An extra deposit (#39) refines this: every Stage still maps to one Status, but the Status shown is Verifying (`verifyingReason` `IRREGULAR_DEPOSIT`) while an extra deposit record counts as open; `ownStatus` keeps the Stage's own Status, which the Workflow, the Notifier and the status page's panels decide from.

A cooldown deposit (#168) refines this again: it is an extra deposit record of the kind `COOLDOWN`, which keeps the Deposit Address but does not count as open, so while it is posted, screened and refunded the Status stays the Stage's own and no Status change is published for it.

A held cooldown deposit (#169) is the exception: once screening holds or refuses it, the record is under review until it settles, and the Status shown is Verifying (`verifyingReason` `DEPOSIT_REVIEW`, after `DEPOSIT_SCREENING` and `IRREGULAR_DEPOSIT`) through an operator's decision, a re-screen and the refund, so the Status changes are published when the hold starts and when it settles. The stored overlay count (`open_extra_deposits`) counts both open records and records under review.

A cooldown deposit with no Refund Address on file (#170) adds a second overlay below Verifying: from the record's first wait for an address until it settles, the Status shown is Refund Pending, with `ownStatus` the Stage's own, and the Status changes are published when the first wait starts and when the last one settles. Verifying wins over Refund Pending. The stored count `refund_pending_extra_deposits` lets the Ops Console search by it.
