# Proposal

## Why

Javadoc is banned and the ban holds, but prose simply moved into `//` line comments. About 6,700 such lines in about 1,200 of 1,795 Java files now say what names should say. Comments drift from the code they describe, and no check stops new ones (#149). The owner decided on 2026-12-08 that no explanatory comment stays and that the work lands in one pull request.

## What Changes

- Checkstyle refuses every Java comment except an allow-list:
  - the test markers `// given`, `// when`, `// then` and `// when / then`;
  - `// @formatter:off` and `// @formatter:on`;
  - `// TODO(#n): ...`;
  - the reason for a `@SuppressWarnings`, on its line or the line above;
  - the `fixed-port-ok` reason the fixed-port check reads.
- Every other `//` comment is deleted from every Java source set of every build, including `platform/architecture-rules`.
- The rule tests itself on kept samples (an allowed and a violating file under `config/checkstyle/`), as the fixed-port check does.
- The Coding Standards' local copy, `docs/agents/harness.md` and `docs/agents/learnings.md` describe the new rule. Entries that advise on wording or wrapping comments are removed or rewritten.

## Capabilities

### New Capabilities

### Modified Capabilities

- `build-harness`: `make fast` fails on a Java comment outside the allow-list, and the rule's kept samples are checked.

## Impact

- `config/checkstyle/checkstyle.xml`, a new `config/checkstyle/comment-samples/` and a sample check in the root `build.gradle`.
- Comment lines in all five services. Test markers stay, and a marker with text after it keeps the bare marker. The only code edit is one `@SuppressWarnings("EmptyCatch")` that a deleted comment had made unnecessary, and seven suppressions gain a reason. No behaviour changes.
- `docs/agents/harness.md`, `docs/agents/standards/coding-standards.md`, `docs/agents/learnings.md`.
- Non-Java files (Gradle, YAML, SQL, TypeScript) are out of scope.
- No `make check` gate: the owner waived it in the session of 2026-12-08, and the waiver is recorded on #149. `make fast` covers compilation and Checkstyle.
