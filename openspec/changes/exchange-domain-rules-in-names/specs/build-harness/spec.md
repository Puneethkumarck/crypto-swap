## MODIFIED Requirements

### Requirement: Java sources carry no explanatory comments
`make fast` SHALL fail on any comment in a Java source file of any build and any source set, outside an allow-list:
- Alone on its line: `// given`, `// when`, `// then`, `// when / then` (or `// when/then`), `// @formatter:off`, `// @formatter:on`, `// TODO(#<issue>): <text>`.
- Also after code: a `@SuppressWarnings` reason on the annotation's line (or alone on the line above it), and `// fixed-port-ok: <reason>`.

The rule SHALL check itself against kept allowed and violating samples on every run. A business rule that a comment would have explained SHALL instead read from the name of a method, variable or constant, as in `Exchange.refundAddressSettable()`.

#### Scenario: An explanatory comment
- **WHEN** a Java file in any source set has a line comment such as `// The fixtures' Exchange in Refund Pending`
- **THEN** `make fast` fails and names the file and line

#### Scenario: A comment after code
- **WHEN** a Java line holds code followed by a comment that is neither a suppression's reason nor a `fixed-port-ok`, including an allowed marker such as `int a = 0; // given`
- **THEN** `make fast` fails and names the file and line

#### Scenario: A block comment or Javadoc
- **WHEN** a Java file has a `/* ... */` or `/** ... */` comment, empty or not
- **THEN** `make fast` fails and names the file and line

#### Scenario: Slashes inside a string
- **WHEN** a Java string or text block contains `//` or `/*`, such as `"http://localhost"` or `"/internal/v1/**"`
- **THEN** the check passes over it

#### Scenario: Test markers
- **WHEN** a test has `// given`, `// when`, `// then`, `// when / then` or `// when/then` alone on a line
- **THEN** the check passes over it

#### Scenario: A marker with text after it
- **WHEN** a test has `// then: the client keeps the 409` or `// given a network fee`
- **THEN** `make fast` fails and names the file and line

#### Scenario: Formatter switches and tracked to-dos
- **WHEN** a file has `// @formatter:off`, `// @formatter:on` or `// TODO(#149): remove the copy`
- **THEN** the check passes over it, but not over `// TODO(#149): ` with no text after it

#### Scenario: Reason for a suppression
- **WHEN** a comment stands after a `@SuppressWarnings` on its line, or alone on the line directly above it, including `@java.lang.SuppressWarnings`
- **THEN** the check passes over it

#### Scenario: Not a suppression
- **WHEN** a comment stands two lines above a `@SuppressWarnings`, follows code on the line above it, merely mentions `@SuppressWarnings(` in its text, or follows a string holding that text
- **THEN** `make fast` fails and names the file and line

#### Scenario: A fixed port that nothing binds
- **WHEN** a test line carries `// fixed-port-ok: <reason>`
- **THEN** the check passes over it, but not over `// fixed-port-ok` without a colon and a reason

#### Scenario: The rule stops detecting
- **WHEN** a change to the rule means a line of its violating sample is no longer reported, or a line of its allowed sample is reported, or Checkstyle cannot audit the samples
- **THEN** `make fast` fails and names the sample line or the failed audit

#### Scenario: Today's sources
- **WHEN** `make fast` runs on the tree this change leaves

#### Scenario: A rule said by names
- **WHEN** exchange-service's `Exchange`, `ExchangeCommandHandler`, `ExchangeWorkflowImpl`, `ExchangeWorkflowSignals` and `UnassignedDeposit` are read beside the comments #149 deleted from them
- **THEN** every business rule one of those comments stated reads from a method, variable or constant name, and the unit tests and Workflow tests pass unchanged
