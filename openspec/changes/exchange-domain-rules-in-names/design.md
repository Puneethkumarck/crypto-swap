## Context

The comments are read from the commit before #150 (`89b37cf5`), with `git diff 89b37cf5 dd0dc69c -- <path>`. Code has moved since (#120, #45, #38), so each comment is matched to the code it stood over by the code's content, not by its line.

## Goals / Non-Goals

**Goals:** every business rule that a deleted comment on these five classes stated reads from a name.

**Non-Goals:**
- Comments that repeated the code.
- Tests, fixtures and adapters.
- The other services. They get their own pull requests under #151.

## Decisions

1. **Private by default.** An extracted predicate or step is a `private` method of the class that holds the rule. A rule a caller already reads through a public method is said by that method's body, which is not renamed.
2. **The Workflow keeps its command order.** In `ExchangeWorkflowImpl`, an extraction only moves code into a private method of the same class. The order and number of Activity calls, timers, `Async` procedures and awaits are unchanged, so running Workflows replay as before, and no `Workflow.getVersion` is needed.
3. **Names over constants for single uses.** A rule used once is said by a method or a local variable. A threshold or text used twice becomes a constant.
4. **The tests prove it.** The unit tests, the Workflow replay tests and the mutation gate run unchanged. A test that would need to change shows a behaviour change and is a bug in the refactor.

5. **`ExchangeWorkflowSignals` needs nothing.** The rules its deleted comments stated (a closed Workflow takes nothing, a Workflow not yet started is retried, a Refund Address a closed Workflow cannot take is reported to an operator) are about its public contract, and its adapter `TemporalExchangeWorkflowSignals` carries them. Saying them on the interface would rename public methods.

## Risks / Trade-offs

- [An extraction changes evaluation order or short-circuiting.] → Predicates are extracted whole, in the order they were written, and the tests run unchanged.
- [A new private method is not covered and lowers the mutation score.] → The code is moved, not added, so the same tests reach it. `make check`'s gate confirms it.
