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

1. **Match comments, not lines.** A second `TodoComment` module with `format` set to a negative-lookahead pattern over the comment's text. Checkstyle hands `TodoComment` only real comment content, single-line and block, so `//` inside a string or text block (`"http://..."`, `"/internal/v1/**"`) is never seen. Alternative: `RegexpSingleline` over raw lines; rejected, because it cannot tell a string from a comment, and trailing comments would need a string-aware regex.
   - Allowed content: `^\s*(given|when|then|when / then)\s*$`, `^\s*@formatter:(on|off)\s*$`, `^\s*TODO\(#\d+\): `, `^\s*fixed-port-ok\b`.
   - Each module gets an `id` and its own message, so the filter below scopes to it.
2. **Suppression reasons by position.** `SuppressWithNearbyTextFilter` with `nearbyTextPattern` `@SuppressWarnings\(`, `idPattern` the comment rule's id, and `lineRange` `-1`, so the reason may sit on the annotation's line or the line above. A multi-line reason is joined into one line.
3. **The existing rules stay.** The commented-out-code and Javadoc rules stay as they are: they give a more pointed message, and the new rule reports the same lines anyway.
4. **Samples.** Add `config/checkstyle/comment-samples/AllowedComments.java` and `ViolatingComments.java`. They are Java files, so Checkstyle parses them as it parses sources. A root task, `verifyCommentRule` in `build.gradle`, runs Checkstyle's `Main` with the shared config on both files (a detached `checkstyle` configuration). It fails when any allowed line is reported, or when any line of the violating file that holds a comment is not. It joins `verifyNoFixedTestPorts` among the root checks `fast` depends on. The samples sit outside every source set, so no build compiles or checks them as code.
5. **The removal is mechanical.** A throwaway Python script (not committed) lexes each tracked `.java` file:
   - It skips strings, char literals and text blocks.
   - It deletes each comment outside the allow-list. A full-line comment loses its line; a trailing comment loses itself and the whitespace before it.
   - It joins a multi-line `@SuppressWarnings` reason into one line.
   - It collapses runs of blank lines it creates.
   
   `make fmt` then normalises. The script's report (lines removed per service, markers before and after) goes in the pull request; the marker count must not change.

## Risks / Trade-offs

- [Lost context, such as why a branch exists] → the owner decided names carry meaning. ADR and issue links remain in git history and the specs.
- [A deleted comment hid a `{` or `;` that a parser saw] → comments never affect parsing, and `make fast` compiles every source set.
- [A large diff] → it is comment-only, which `git diff -w` and the marker count make checkable. One pull request, as decided.

## Migration Plan

One commit for the rule and samples, one for the removal, one for the docs. Roll back by reverting.
