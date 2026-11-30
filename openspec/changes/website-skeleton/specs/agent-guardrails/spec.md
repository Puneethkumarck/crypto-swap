# Spec Delta

## MODIFIED Requirements

### Requirement: Edits are formatted automatically
After an agent edits or writes a file, `make fmt` SHALL run without the agent asking for it.

#### Scenario: Agent edits a Java file
- **WHEN** an agent edits a Java file with wrong formatting
- **THEN** the file is in the project's format before the agent's next step

#### Scenario: Agent edits a website file
- **WHEN** an agent edits a website source file with wrong formatting
- **THEN** the file is in Prettier's format before the agent's next step
