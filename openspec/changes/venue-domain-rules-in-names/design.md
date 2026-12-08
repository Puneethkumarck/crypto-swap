## Context

The same approach as exchange-service in #157. The deleted comments are read from `git diff 89b37cf5 dd0dc69c` and matched to today's code by content.

## Decisions

1. New methods are private, and only private members are renamed.
2. Vendor calls, repository writes, publishes and transaction boundaries keep their order, so the WireMock-backed tests run unchanged.
3. A name states exactly the condition it holds. In #157's review, five names that over- or under-stated their condition had to be fixed.

## Risks / Trade-offs

- [A refactor changes a vendor call's order.] → Code is moved, not reordered, and the unit, integration and business tests run unchanged in `make check`.
