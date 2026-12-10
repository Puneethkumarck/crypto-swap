## ADDED Requirements

### Requirement: A running Exchange Workflow replays on the current code
exchange-service SHALL keep recorded histories of the Exchange Workflow with its tests, and the fast and full checks SHALL replay every one of them against the current Workflow code. A history that no longer replays SHALL fail the check and name the history. The histories SHALL include at least one finished and one still-running Exchange, Signals, and the amount check with the wait after it.

#### Scenario: Committed histories replay
- **WHEN** the fast check runs on the current Workflow code
- **THEN** every committed history replays without a non-determinism or deserialization failure

#### Scenario: An Activity result of a changed type
- **WHEN** an Activity's result type changes so that a recorded result no longer deserializes, as `checkAmountReceived`'s did in #32
- **THEN** the replay check fails and names the history that holds the old result

#### Scenario: An Activity added before a recorded step
- **WHEN** the Workflow calls a new Activity before a step that a history already recorded
- **THEN** the replay check fails and names that history

#### Scenario: A running Exchange in the histories
- **WHEN** the committed histories are listed
- **THEN** at least one ends with the Workflow still running, waiting on a Signal or a timer

### Requirement: A change that breaks replay is branched once Exchanges outlive a deploy
Once an environment keeps Exchanges in flight across a deploy, a Workflow change that breaks the replay of a committed history SHALL keep that history and branch with `Workflow.getVersion`. A new Workflow type is used only for a rewrite that a branch cannot express. Until then, such a change MAY record the histories again in its own pull request and SHALL say so there. The rule SHALL be written in an ADR.

#### Scenario: Before the first kept environment
- **WHEN** a Workflow change breaks replay and no environment keeps Exchanges across a deploy
- **THEN** its pull request records the histories again and says that it did

#### Scenario: After the first kept environment
- **WHEN** a Workflow change breaks replay after an environment keeps Exchanges across a deploy
- **THEN** the committed history is kept unchanged, the change branches with `Workflow.getVersion`, and the replay check passes on both the old history and a newly recorded one
