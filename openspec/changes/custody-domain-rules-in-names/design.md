## Context

The approach is the same as #157 and #158. The deleted comments are read from `git diff 89b37cf5 dd0dc69c` and matched to today's code by content.

## Decisions

1. New methods are private, and only private members are renamed.
2. Vendor calls, claims (ADR-0022), repository writes, publishes and transaction boundaries keep their order, so the WireMock-backed tests run unchanged.
3. A name states exactly the condition it holds, reads the right way round with its arguments, and uses CONTEXT.md's terms. Those were the findings of #157's and #158's reviews.

## Risks / Trade-offs

- [A refactor changes when a send's claim is given up.] → Code is moved, not reordered, and the unit, integration and business tests run unchanged in `make check`.
