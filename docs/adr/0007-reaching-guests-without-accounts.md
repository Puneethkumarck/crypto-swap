# Guests are reached by an optional email and the Exchange's status page

A Guest has no account, yet we sometimes need an answer from them: approval of a new Estimate in Awaiting Approval (ADR-0003) or a Refund Address in Refund Pending (ADR-0004). A Guest may give an email when creating an Exchange, and we use it only for notices about that Exchange (approval needed, Refund Address needed, finished). The Exchange's status page, reachable by Exchange ID, always shows the same request, so a Guest who gave no email can still act.

We chose this over requiring an email, which would be sign-up in all but name, and over the status page alone, which a Guest who has closed the tab would never see before the 24-hour approval timeout. Delegates are not notified this way; they give their answers at creation (ADR-0006).

ADR-0009 refines this: the status page reached by Exchange ID alone is read-only, and the Guest acts through a link that carries an action secret.

ADR-0012 refines this: Guests reach the API through named public routes, while every other route requires a token.
