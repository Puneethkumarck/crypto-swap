# Learnings

What an agent found out while working an issue that the next agent would otherwise have to find out again. `/work-issue` reads this file before proposing a change and adds to it before opening the pull request.

## What belongs here

A fact that is true of this repo and not obvious from the code, the ADRs, `CONTEXT.md`, `docs/agents/harness.md` or the standards. For example: a check that fails for a reason its message does not give, a tool that behaves differently here than its docs say, a step that costs a review round when skipped.

Leave out what happened on one issue (it is in the pull request), and what the code or a doc already says.

## How to add one

- One entry per learning, newest at the bottom, in this form:

  ```markdown
  ### <the learning in one line>

  #<issue>, <YYYY-MM-DD>. <What happens, and what to do about it. Two or three sentences, with file paths or commands.>
  ```

- When a learning is already here, sharpen that entry rather than adding a second one.
- When an entry turns out to be wrong or no longer true, delete it.
- When an entry is really a rule for every change, move it into `docs/agents/harness.md` (or propose it for an ADR or standard) and delete it here.

## Entries

### A line-matching check costs review rounds unless its samples come first

#51, 2026-11-30. Reviewers probe a regex check in `build.gradle` (such as `verifyNoFixedTestPorts`) with names instead of numbers (`DYNAMIC_PORT`, `WIRE_MOCK.port()`), words that contain the keyword (`support`), comments, string literals and non-HTTP URLs; #51 took two rounds of these. Write the violating and allowed samples (`config/fixed-test-ports/` shows the shape: `<rule> | <line>`) before the patterns, decide what the check does not promise, and state that in the ADR and `harness.md`. In Groovy, `~/a/ + x` applies `~` to the first literal only: build the regex as a string and `Pattern.compile` it, and scope `(?i:...)` so it does not leak into the rest of the pattern.

### The agent shell is zsh: a variable holding several arguments is not split

#51, 2026-11-30. `T="a b"; ./gradlew $T` passes one argument in zsh, so Gradle reports a task named `a b`. Write a small `bash` script in the scratchpad for commands that build argument lists, such as running two checkouts' suites at once.
