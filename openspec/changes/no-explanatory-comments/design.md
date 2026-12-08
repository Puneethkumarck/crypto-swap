# Design

## Context

`config/checkstyle/checkstyle.xml` holds two `RegexpSingleline` rules: commented-out code (`^\s*//.*[;{}]\s*$`) and Javadoc (`^\s*/\*\*`). It also holds a `TodoComment` in a `TreeWalker`. Every service build applies it to every source set (`tasks.withType(Checkstyle)`, which `fast` depends on), except `ArchitectureTest.java`. `platform/architecture-rules` applies Checkstyle on its own. Checkstyle is 14.5.0. The fixed-port check proves itself on `config/fixed-test-ports/{allowed,violating}.txt` (learnings, #51).

## Goals / Non-Goals

**Goals:** one rule that refuses every comment but the allow-list, in every Java source set; a self-test on samples; the tree cleaned in one pass; docs that match.

**Non-Goals:**
- Renaming code to absorb what deleted comments said. The comments are deleted; no code, test or behaviour changes.
- Comments in Gradle, YAML, SQL or TypeScript files.
- `ArchitectureTest.java`, which Checkstyle already excludes.

## Decisions

1. **Read comment tokens, never raw lines.** Four checks, each reading Checkstyle's comment tokens, so `//` or `/*` inside a string or text block is never seen:
   - A second `TodoComment` (id `noComment`) whose `format` refuses any line comment text outside the allow-list: markers (`when\s*/\s*then` covers both spellings the standards use), formatter switches, `TODO\(#\d+\): \S`, `fixed-port-ok:\s*\S`. Checkstyle splits a comment's text on line breaks and hands over the empty piece after each, so empty text is let through; an empty `//` alone on its line therefore passes, the one known gap, and it explains nothing.
   - `TrailingComment` (id `trailingComment`, `format` `^\s*$`, `legalComment` `fixed-port-ok:\s*\S`) refuses a comment after code, so an allowed marker after code fails too.
   - `IllegalToken` on `BLOCK_COMMENT_BEGIN` refuses every block comment and Javadoc, empty or not. It replaces the raw-line Javadoc and commented-out-code rules, which misread text blocks and refused allowed comments such as `// TODO(#40): call retry();`.
   - The existing `TodoComment` keeps its pointed message for a to-do without an issue.
2. **Suppression reasons by position.** Two `SuppressWithNearbyTextFilter`s match a line that starts with the annotation (`^\s*@(java\.lang\.)?SuppressWarnings\s*\(`), so a comment or string that merely holds that text suppresses nothing. One clears `noComment` on that line and the line above (`lineRange` `-1`); the other clears `trailingComment` on that line only (`0`), so a comment after code on the line above still fails. A multi-line reason is joined into one line, and a `@SuppressWarnings` with no reason gets one (`harness.md` asks for it).
3. **Error Prone reads comments.** `EmptyCatch` accepts a catch block that holds only a comment. `StalledBodyServer.answer` had one, so it gets `@SuppressWarnings("EmptyCatch")` with its reason: the change's only code edit.
4. **Samples.** Add `config/checkstyle/comment-samples/AllowedComments.java` and `ViolatingComments.java`. They are Java files, so Checkstyle parses them as it parses sources. A root task, `verifyCommentRule` in `build.gradle`, runs Checkstyle's `Main` with the shared config on both files (a detached `checkstyle` configuration). It deletes the old report first and fails when Checkstyle did not complete an audit, when any allowed line is reported, or when any line of the violating file that holds a comment is not. It joins `verifyNoFixedTestPorts` among the root checks `fast` depends on. The samples sit outside every source set, so no build compiles or checks them as code.
5. **The removal is mechanical.** A throwaway Python script (not committed) lexes each tracked `.java` file:
   - It skips strings, char literals and text blocks.
   - In test sources, a comment line that starts a comment and begins with a marker word (`// then: the client …`) is cut back to the bare marker; a prose line that wraps onto such a word is not a marker.
   - It deletes each other comment outside the allow-list. A full-line comment loses its line; a trailing comment loses itself and the whitespace before it.
   - It joins a multi-line `@SuppressWarnings` reason into one line.
   - It collapses runs of blank lines it creates.
   
   `make fmt` then normalises. The script's report goes in the pull request: lines removed per service, and markers before and after, counted per test file as the comment-starting marker lines on `main` against the bare markers left. Every file's two counts must match.

## Risks / Trade-offs

- [Lost context, such as why a branch exists] → the owner decided names carry meaning. ADR and issue links remain in git history and the specs.
- [A deleted comment hid a `{` or `;` that a parser saw] → comments never affect parsing, and `make fast` compiles every source set.
- [A large diff] → it is comment-only, which `git diff -w` and the marker count make checkable. One pull request, as decided.

## Migration Plan

One commit for the rule and samples, one for the removal, one for the docs. Roll back by reverting.
