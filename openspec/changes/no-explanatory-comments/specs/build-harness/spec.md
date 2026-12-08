## ADDED Requirements

### Requirement: Java sources carry no explanatory comments
`make fast` SHALL fail on any comment in a Java source file of any build and any source set, except these:
- `// given`, `// when`, `// then` and `// when / then`, alone on their line;
- `// @formatter:off` and `// @formatter:on`;
- `// TODO(#<issue>): ...`;
- one comment on the line of a `@SuppressWarnings` or on the line directly above it;
- a comment that starts with `fixed-port-ok`.

The rule SHALL be checked against a kept allowed sample and a kept violating sample, and `make fast` SHALL fail when the rule no longer reports a line of the violating sample or reports a line of the allowed sample.

#### Scenario: An explanatory comment
- **WHEN** a Java file in any source set has a line comment such as `// The fixtures' Exchange in Refund Pending`
- **THEN** `make fast` fails and names the file and line

#### Scenario: A comment after code
- **WHEN** a Java line holds code followed by an explanatory comment
- **THEN** `make fast` fails and names the file and line

#### Scenario: A block comment
- **WHEN** a Java file has a `/* ... */` comment
- **THEN** `make fast` fails and names the file and line

#### Scenario: Slashes inside a string
- **WHEN** a Java string or text block contains `//`, such as `"http://localhost"` or `"/internal/v1/**"`
- **THEN** the check passes over it

#### Scenario: Test markers
- **WHEN** a test has `// given`, `// when`, `// then` or `// when / then` on a line of its own
- **THEN** the check passes over it

#### Scenario: Formatter switches and tracked to-dos
- **WHEN** a file has `// @formatter:off`, `// @formatter:on` or `// TODO(#149): ...`
- **THEN** the check passes over it

#### Scenario: Reason for a suppression
- **WHEN** a comment stands on the line of a `@SuppressWarnings` or on the line directly above it
- **THEN** the check passes over it

#### Scenario: Comment two lines above a suppression
- **WHEN** a comment stands two lines above a `@SuppressWarnings`
- **THEN** `make fast` fails and names the file and line

#### Scenario: A fixed port that nothing binds
- **WHEN** a test line carries `// fixed-port-ok: <reason>`
- **THEN** the check passes over it

#### Scenario: The rule stops detecting
- **WHEN** a change to the rule means a line of its violating sample is no longer reported, or a line of its allowed sample is reported
- **THEN** `make fast` fails and names the sample line

#### Scenario: Today's sources
- **WHEN** `make fast` runs on the tree this change leaves
- **THEN** the check passes, and no test marker was removed
