# agent-guardrails Specification

## Purpose

Limits what a coding agent can read and push in this repository, and runs the format and fast-check commands around its work, so that an agent cannot leak a secret, bypass review or end a turn on a broken build.

## Requirements

### Requirement: Agents cannot read secrets
The repository's agent settings SHALL deny an agent reading `.env` files and secret files such as private keys and credential files.

#### Scenario: Agent reads an env file
- **WHEN** an agent tries to read `.env` or a file matching `.env.*`
- **THEN** the read is denied

#### Scenario: Agent reads a key file
- **WHEN** an agent tries to read a private key or credentials file
- **THEN** the read is denied

### Requirement: Agents cannot push to main or force-push
The repository's agent settings SHALL deny an agent pushing to `main` and force-pushing to any branch.

#### Scenario: Push to main
- **WHEN** an agent runs a git push whose target is `main`
- **THEN** the command is denied

#### Scenario: Force push
- **WHEN** an agent runs a git push with a force option
- **THEN** the command is denied

#### Scenario: Push to a feature branch
- **WHEN** an agent pushes a feature branch without a force option
- **THEN** the command is not denied by these rules

### Requirement: Edits are formatted automatically
After an agent edits or writes a file, `make fmt` SHALL run without the agent asking for it.

#### Scenario: Agent edits a Java file
- **WHEN** an agent edits a Java file with wrong formatting
- **THEN** the file is in the project's format before the agent's next step

#### Scenario: Agent edits a website file
- **WHEN** an agent edits a website source file with wrong formatting
- **THEN** the file is in Prettier's format before the agent's next step

### Requirement: A turn cannot end on a failing fast check
Before an agent ends its turn, `make fast` SHALL run, and a failure SHALL be returned to the agent with its output so that the agent continues working.

#### Scenario: Fast check fails at the end of a turn
- **WHEN** an agent tries to end its turn while `make fast` fails
- **THEN** the turn does not end and the agent receives the failure output

#### Scenario: Fast check passes
- **WHEN** an agent ends its turn and `make fast` passes
- **THEN** the turn ends

### Requirement: Guardrails are shared through the repository
The agent settings SHALL be committed, so that every agent working in a clone of the repository gets the same rules.

#### Scenario: Fresh clone
- **WHEN** an agent starts in a fresh clone
- **THEN** the deny rules and hooks are in effect without local setup
