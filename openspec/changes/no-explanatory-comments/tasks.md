# Tasks

## 1. The rule and its samples

- [x] 1.1 Write `config/checkstyle/comment-samples/AllowedComments.java` (every allowed kind, `//` in strings and a text block, a reason on and above `@SuppressWarnings`) and `ViolatingComments.java` (a full-line comment, a trailing comment, a block comment, a comment two lines above `@SuppressWarnings`, a near-miss marker such as `// when then`, an untracked `TODO`); verify by reading both against the spec's scenarios
- [x] 1.2 Add the comment `TodoComment` rule with its id and message, and the `SuppressWithNearbyTextFilter`, to `config/checkstyle/checkstyle.xml`
- [x] 1.3 Add `verifyCommentRule` to the root `build.gradle` (Checkstyle `Main` on both samples, failing on a reported allowed line or an unreported violating line) and make `fast` depend on it; verify it passes, and fails when a violating line is moved into the allowed sample

## 2. The removal

- [ ] 2.1 Run the throwaway lexer over every tracked `.java` file: delete comments outside the allow-list, join multi-line suppression reasons, collapse blank lines; record lines removed per service and the marker count before and after (equal)
- [ ] 2.2 Run `make fmt`, then check `git diff` holds only comment and blank-line removals (`git diff -w --stat` and a scan of non-comment deletions)

## 3. Docs

- [ ] 3.1 Update `docs/agents/harness.md` (rules list), `docs/agents/standards/coding-standards.md` (Enforcement line, the TODO and comment rules) and `docs/agents/learnings.md` (remove or rewrite entries about wording or wrapping comments, including #34's)
- [ ] 3.2 Run `make fast` and verify it exits 0
